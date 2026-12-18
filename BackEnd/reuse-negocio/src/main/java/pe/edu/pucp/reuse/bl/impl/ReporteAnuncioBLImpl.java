package pe.edu.pucp.reuse.bl.impl;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Set;

import pe.edu.pucp.reuse.bl.BLException;
import pe.edu.pucp.reuse.bl.ReporteAnuncioBL;
import pe.edu.pucp.reuse.dao.AdministradorDAO;
import pe.edu.pucp.reuse.dao.ReporteAnuncioDAO;
import pe.edu.pucp.reuse.dao.impl.AdministradorDAOImpl;
import pe.edu.pucp.reuse.dao.impl.ReporteAnuncioDAOImpl;
import pe.edu.pucp.reuse.dao.transacciones.TransactionsManager;
import pe.edu.pucp.reuse.modelo.catalogo.Anuncio;
import pe.edu.pucp.reuse.modelo.enums.EstadoAnuncio;
import pe.edu.pucp.reuse.modelo.enums.EstadoRevisionReporte;
import pe.edu.pucp.reuse.modelo.enums.MotivoReporteAnuncio;
import pe.edu.pucp.reuse.modelo.enums.TipoNotificacion;
import pe.edu.pucp.reuse.modelo.mensajeria.CanalChat;
import pe.edu.pucp.reuse.modelo.moderacion.ReporteAnuncio;
import pe.edu.pucp.reuse.modelo.usuarios.AdministradorPUCP;
import pe.edu.pucp.reuse.modelo.usuarios.UsuarioPUCP;

public class ReporteAnuncioBLImpl extends BaseBLImpl implements ReporteAnuncioBL {

    /**
     * L12-06: unica regla de que motivos ocultan el anuncio de inmediato (pasa a OBSERVADO). Con los
     * demas (INFORMACION_FALSA, SPAM, OTRO) el anuncio sigue visible y funcionando, con la etiqueta
     * "Reportado · en revision", hasta que un administrador sancione (se archiva) o desestime el reporte.
     */
    private static final Set<MotivoReporteAnuncio> MOTIVOS_QUE_OCULTAN = Set.of(MotivoReporteAnuncio.CONTENIDO_PROHIBIDO);

    public static boolean ocultaDeInmediato(MotivoReporteAnuncio motivo) {
        return motivo != null && MOTIVOS_QUE_OCULTAN.contains(motivo);
    }

    private final ReporteAnuncioDAO reporteDAO = new ReporteAnuncioDAOImpl();
    private final AdministradorDAO administradorDAO = new AdministradorDAOImpl();

    /**
     * Registra la denuncia (reporte + reporte_anuncio) en una transaccion. L12-06: solo si el motivo
     * oculta de inmediato (ocultaDeInmediato) el anuncio DISPONIBLE pasa a OBSERVADO; si no, sigue
     * visible con la etiqueta "Reportado · en revision".
     */
    @Override
    public int insert(ReporteAnuncio reporte) throws BLException {
        validarDatos(reporte);
        reporte.setEstadoRevision(EstadoRevisionReporte.PENDIENTE);

        TransactionsManager.iniciar();
        try {
            int idReporte = reporteDAO.insert(reporte);
            if (ocultaDeInmediato(reporte.getMotivo())) {
                anuncioDAO.cambiarEstado(reporte.getAnuncio().getIdAnuncio(),
                        EstadoAnuncio.DISPONIBLE, EstadoAnuncio.OBSERVADO);
            }
            TransactionsManager.commit();
            return idReporte;
        } catch (SQLException | RuntimeException e) {
            if (TransactionsManager.activa()) {
                TransactionsManager.rollback();
            }
            throw new BLException("No se pudo registrar el reporte del anuncio. Inténtalo de nuevo.", e);
        }
    }

    @Override
    public int update(ReporteAnuncio reporte) throws BLException {
        validarDatos(reporte);
        ReporteAnuncio actual = buscarReporte(reporte.getIdReporte());
        if (actual.getEstadoRevision() != EstadoRevisionReporte.PENDIENTE) {
            throw new BLException("Solo se puede actualizar un reporte pendiente");
        }
        if (actual.getAnuncio().getIdAnuncio() != reporte.getAnuncio().getIdAnuncio()) {
            throw new BLException("No se puede cambiar el anuncio reportado");
        }

        TransactionsManager.iniciar();
        try {
            int filas = reporteDAO.update(reporte);
            TransactionsManager.commit();
            return filas;
        } catch (SQLException | RuntimeException e) {
            if (TransactionsManager.activa()) {
                TransactionsManager.rollback();
            }
            throw new BLException("No se pudo actualizar el reporte. Inténtalo de nuevo.", e);
        }
    }

    @Override
    public int delete(int idReporte) throws BLException {
        buscarReporte(idReporte);

        TransactionsManager.iniciar();
        try {
            int filas = reporteDAO.delete(idReporte);
            TransactionsManager.commit();
            return filas;
        } catch (SQLException | RuntimeException e) {
            if (TransactionsManager.activa()) {
                TransactionsManager.rollback();
            }
            throw new BLException("No se pudo eliminar el reporte. Inténtalo de nuevo.", e);
        }
    }

    @Override
    public ReporteAnuncio findById(int idReporte) throws BLException {
        try {
            return reporteDAO.findById(idReporte);
        } catch (SQLException e) {
            throw new BLException("No se pudo recuperar el reporte", e);
        }
    }

    @Override
    public ArrayList<ReporteAnuncio> findAll() throws BLException {
        try {
            return reporteDAO.findAll();
        } catch (SQLException e) {
            throw new BLException("No se pudieron listar los reportes de anuncios", e);
        }
    }

    // El anuncio sancionado se archiva (sale del catalogo sin borrarse fisicamente).
    @Override
    public void sancionar(int idReporte, int idAdministrador) throws BLException {
        ReporteAnuncio reporte = buscarReportePendiente(idReporte);
        validarAdministrador(idAdministrador);
        Anuncio anuncio = buscarAnuncio(reporte.getAnuncio().getIdAnuncio());
        boolean archivado = anuncio.getEstado() == EstadoAnuncio.OBSERVADO
                || anuncio.getEstado() == EstadoAnuncio.DISPONIBLE;
        // Igual que al archivar desde moderación: no con una negociación en curso; se rechazan las
        // ofertas pendientes y se cierran los chats en la misma transacción.
        AnuncioBLImpl anuncios = new AnuncioBLImpl();
        if (archivado) {
            anuncios.validarSinNegociacion(anuncio.getIdAnuncio());
        }

        TransactionsManager.iniciar();
        try {
            if (reporteDAO.resolver(idReporte, EstadoRevisionReporte.SANCIONADO, idAdministrador) == 0) {
                throw new BLException("El reporte ya fue resuelto por otro administrador");
            }
            AnuncioBLImpl.Limpieza limpieza = null;
            if (archivado) {
                anuncioDAO.cambiarEstado(anuncio.getIdAnuncio(), anuncio.getEstado(), EstadoAnuncio.ARCHIVADO);
                limpieza = anuncios.limpiarAlArchivar(anuncio.getIdAnuncio());
            }
            TransactionsManager.commit();
            if (limpieza != null) {
                limpieza.avisar(anuncio.getTitulo());
            }

            Notificador notificador = new Notificador();
            notificador.avisar(reporte.getDenunciante().getIdUsuario(), TipoNotificacion.MODERACION,
                    "Tu reporte #" + idReporte + " sobre '" + anuncio.getTitulo()
                            + "' fue revisado: el anuncio fue sancionado.");
            if (archivado) {
                notificador.avisar(anuncio.getVendedor().getIdUsuario(), TipoNotificacion.MODERACION,
                        "Tu anuncio '" + anuncio.getTitulo() + "' fue archivado por moderación ("
                                + texto(reporte.getMotivo()) + ").");
            }
        } catch (BLException e) {
            TransactionsManager.rollback();
            throw e;
        } catch (SQLException | RuntimeException e) {
            if (TransactionsManager.activa()) {
                TransactionsManager.rollback();
            }
            throw new BLException("No se pudo sancionar el reporte. Inténtalo de nuevo.", e);
        }
    }

    // Si la denuncia no procede: la etiqueta "Reportado · en revision" se quita sola cuando no quedan reportes
    // pendientes. L12-06: si el reporte lo habia ocultado (CONTENIDO_PROHIBIDO) y no queda otro reporte pendiente
    // que lo oculte, el anuncio OBSERVADO vuelve a estar disponible. Un anuncio observado a mano por el
    // administrador (accion "Observar") no cambia: se habilita desde moderacion.
    @Override
    public void desestimar(int idReporte, int idAdministrador) throws BLException {
        ReporteAnuncio reporte = buscarReportePendiente(idReporte);
        validarAdministrador(idAdministrador);

        TransactionsManager.iniciar();
        try {
            if (reporteDAO.resolver(idReporte, EstadoRevisionReporte.DESESTIMADO, idAdministrador) == 0) {
                throw new BLException("El reporte ya fue resuelto por otro administrador");
            }
            if (ocultaDeInmediato(reporte.getMotivo()) && !quedanReportesQueOcultan(reporte)) {
                anuncioDAO.cambiarEstado(reporte.getAnuncio().getIdAnuncio(),
                        EstadoAnuncio.OBSERVADO, EstadoAnuncio.DISPONIBLE);
            }
            TransactionsManager.commit();
            new Notificador().avisar(reporte.getDenunciante().getIdUsuario(), TipoNotificacion.MODERACION,
                    "Tu reporte #" + idReporte + " sobre '" + reporte.getAnuncio().getTitulo()
                            + "' fue revisado y se desestimó.");
        } catch (BLException e) {
            TransactionsManager.rollback();
            throw e;
        } catch (SQLException | RuntimeException e) {
            if (TransactionsManager.activa()) {
                TransactionsManager.rollback();
            }
            throw new BLException("No se pudo desestimar el reporte. Inténtalo de nuevo.", e);
        }
    }

    // L12-06: otros reportes PENDIENTE del mismo anuncio con un motivo que lo oculta.
    private boolean quedanReportesQueOcultan(ReporteAnuncio resuelto) throws SQLException {
        for (ReporteAnuncio otro : reporteDAO.findAll()) {
            if (otro.getIdReporte() != resuelto.getIdReporte() && otro.isActivo()
                    && otro.getEstadoRevision() == EstadoRevisionReporte.PENDIENTE
                    && otro.getAnuncio() != null
                    && otro.getAnuncio().getIdAnuncio() == resuelto.getAnuncio().getIdAnuncio()
                    && ocultaDeInmediato(otro.getMotivo())) {
                return true;
            }
        }
        return false;
    }

    private void validarDatos(ReporteAnuncio reporte) throws BLException {
        if (reporte == null) {
            throw new BLException("El reporte no puede ser nulo");
        }
        reporte.setDescripcion(validarDescripcionReporte(reporte.getDescripcion()));
        if (reporte.getMotivo() == null) {
            throw new BLException("El motivo del reporte es obligatorio");
        }
        UsuarioPUCP denunciante = buscarUsuario(reporte.getDenunciante(), "denunciante");
        Anuncio anuncio = buscarAnuncio(reporte.getAnuncio());
        if (anuncio.getVendedor().getIdUsuario() == denunciante.getIdUsuario()) {
            throw new BLException("Un usuario no puede reportar su propio anuncio");
        }
        // P-05: un solo reporte PENDIENTE del mismo denunciante contra el mismo anuncio.
        if (reporte.getIdReporte() == 0 && tienePendiente(denunciante.getIdUsuario(), anuncio.getIdAnuncio())) {
            throw new BLException("Ya reportaste el anuncio «" + anuncio.getTitulo()
                    + "» y tu reporte sigue en revisión. Espera a que un administrador lo resuelva.");
        }
    }

    private boolean tienePendiente(int idDenunciante, int idAnuncio) throws BLException {
        try {
            for (ReporteAnuncio otro : reporteDAO.findAll()) {
                if (otro.isActivo() && otro.getEstadoRevision() == EstadoRevisionReporte.PENDIENTE
                        && otro.getDenunciante() != null && otro.getDenunciante().getIdUsuario() == idDenunciante
                        && otro.getAnuncio() != null && otro.getAnuncio().getIdAnuncio() == idAnuncio) {
                    return true;
                }
            }
            return false;
        } catch (SQLException e) {
            throw new BLException("No se pudieron verificar tus reportes anteriores", e);
        }
    }

    private void validarAdministrador(int idAdministrador) throws BLException {
        AdministradorPUCP administrador;
        try {
            administrador = administradorDAO.findById(idAdministrador);
        } catch (SQLException e) {
            throw new BLException("No se pudo verificar el administrador", e);
        }
        if (administrador == null || !administrador.isActivo()) {
            throw new BLException("Solo un administrador activo puede resolver reportes");
        }
    }

    // C06: los chats son de un comprador sobre un anuncio; quien reporta el anuncio es el comprador.
    @Override
    public CanalChat buscarChat(int idReporte) throws BLException {
        ReporteAnuncio reporte = buscarReporte(idReporte);
        return new CanalChatBLImpl().buscarUltimo(reporte.getAnuncio().getIdAnuncio(),
                reporte.getDenunciante().getIdUsuario());
    }

    private ReporteAnuncio buscarReporte(int idReporte) throws BLException {
        ReporteAnuncio reporte = findById(idReporte);
        if (reporte == null || !reporte.isActivo()) {
            throw new BLException("El reporte no existe o ya no está disponible");
        }
        return reporte;
    }

    private ReporteAnuncio buscarReportePendiente(int idReporte) throws BLException {
        ReporteAnuncio reporte = buscarReporte(idReporte);
        if (reporte.getEstadoRevision() != EstadoRevisionReporte.PENDIENTE) {
            throw new BLException("El reporte ya fue resuelto (" + texto(reporte.getEstadoRevision()) + ")");
        }
        return reporte;
    }
}
