package pe.edu.pucp.reuse.bl.impl;

import java.sql.SQLException;
import java.util.ArrayList;

import pe.edu.pucp.reuse.bl.BLException;
import pe.edu.pucp.reuse.bl.ReporteUsuarioBL;
import pe.edu.pucp.reuse.dao.AdministradorDAO;
import pe.edu.pucp.reuse.dao.ReporteUsuarioDAO;
import pe.edu.pucp.reuse.dao.impl.AdministradorDAOImpl;
import pe.edu.pucp.reuse.dao.impl.ReporteUsuarioDAOImpl;
import pe.edu.pucp.reuse.dao.transacciones.TransactionsManager;
import pe.edu.pucp.reuse.modelo.enums.EstadoCuenta;
import pe.edu.pucp.reuse.modelo.enums.EstadoRevisionReporte;
import pe.edu.pucp.reuse.modelo.enums.TipoNotificacion;
import pe.edu.pucp.reuse.modelo.mensajeria.CanalChat;
import pe.edu.pucp.reuse.modelo.moderacion.ReglaReincidencia;
import pe.edu.pucp.reuse.modelo.moderacion.ReporteUsuario;
import pe.edu.pucp.reuse.modelo.transacciones.Transaccion;
import pe.edu.pucp.reuse.modelo.usuarios.AdministradorPUCP;
import pe.edu.pucp.reuse.modelo.usuarios.UsuarioPUCP;

public class ReporteUsuarioBLImpl extends BaseBLImpl implements ReporteUsuarioBL {

    // RF-13 (catalogo de requisitos v6.0): suspension automatica al acumular 4 o mas sanciones en 90 dias.
    // Solo cuentan los reportes de usuario SANCIONADOS (no las sanciones a los anuncios del vendedor).
    // L12-07: los valores estan en ReglaReincidencia (modelo), que tambien usa el reporte PDF de usuarios.
    public static final int SANCIONES_PARA_SUSPENDER = ReglaReincidencia.SANCIONES_PARA_SUSPENDER;
    public static final int DIAS_VENTANA_SANCIONES = ReglaReincidencia.DIAS_VENTANA;

    /** L12-07: true si con esa cantidad de sanciones recientes la cuenta debe suspenderse. */
    public static boolean alcanzaUmbral(int sancionesRecientes) {
        return sancionesRecientes >= SANCIONES_PARA_SUSPENDER;
    }

    /** L12-04: motivo que vera el usuario suspendido automaticamente al intentar iniciar sesion. */
    static String motivoSuspensionAutomatica(int sanciones) {
        return "Acumulaste " + sanciones + " sanciones por reportes en los últimos " + DIAS_VENTANA_SANCIONES + " días.";
    }

    private final ReporteUsuarioDAO reporteDAO = new ReporteUsuarioDAOImpl();
    private final AdministradorDAO administradorDAO = new AdministradorDAOImpl();

    /**
     * Registra la denuncia (reporte + reporte_usuario) y aumenta el
     * contador de reportes del denunciado, todo en una transaccion.
     */
    @Override
    public int insert(ReporteUsuario reporte) throws BLException {
        validarDatos(reporte);
        reporte.setEstadoRevision(EstadoRevisionReporte.PENDIENTE);

        TransactionsManager.iniciar();
        try {
            int idReporte = reporteDAO.insert(reporte);
            usuarioDAO.actualizarContadorReportes(reporte.getDenunciado().getIdUsuario(), 1);
            TransactionsManager.commit();
            return idReporte;
        } catch (SQLException | RuntimeException e) {
            if (TransactionsManager.activa()) {
                TransactionsManager.rollback();
            }
            throw new BLException("No se pudo registrar el reporte. Inténtalo de nuevo.", e);
        }
    }

    @Override
    public int update(ReporteUsuario reporte) throws BLException {
        validarDatos(reporte);
        ReporteUsuario actual = buscarReporte(reporte.getIdReporte());
        if (actual.getEstadoRevision() != EstadoRevisionReporte.PENDIENTE) {
            throw new BLException("Solo se puede actualizar un reporte pendiente");
        }
        if (actual.getDenunciado().getIdUsuario() != reporte.getDenunciado().getIdUsuario()) {
            throw new BLException("No se puede cambiar el usuario denunciado");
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

    // Anula la denuncia (borrado logico de ambas tablas) y descuenta el contador del denunciado.
    @Override
    public int delete(int idReporte) throws BLException {
        ReporteUsuario actual = buscarReporte(idReporte);

        TransactionsManager.iniciar();
        try {
            int filas = reporteDAO.delete(idReporte);
            usuarioDAO.actualizarContadorReportes(actual.getDenunciado().getIdUsuario(), -1);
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
    public ReporteUsuario findById(int idReporte) throws BLException {
        try {
            return reporteDAO.findById(idReporte);
        } catch (SQLException e) {
            throw new BLException("No se pudo recuperar el reporte", e);
        }
    }

    @Override
    public ArrayList<ReporteUsuario> findAll() throws BLException {
        try {
            return reporteDAO.findAll();
        } catch (SQLException e) {
            throw new BLException("No se pudieron listar los reportes de usuarios", e);
        }
    }

    @Override
    public boolean sancionar(int idReporte, int idAdministrador) throws BLException {
        ReporteUsuario reporte = buscarReportePendiente(idReporte);
        validarAdministrador(idAdministrador);
        int idDenunciado = reporte.getDenunciado().getIdUsuario();
        // El listado del reporte solo trae datos de referencia: se lee el estado real de la cuenta.
        UsuarioPUCP denunciado = buscarUsuario(idDenunciado, "denunciado");

        TransactionsManager.iniciar();
        try {
            if (reporteDAO.resolver(idReporte, EstadoRevisionReporte.SANCIONADO, idAdministrador) == 0) {
                throw new BLException("El reporte ya fue resuelto por otro administrador");
            }
            int sanciones = reporteDAO.contarSancionesRecientes(idDenunciado, DIAS_VENTANA_SANCIONES);
            // RF-13: reincidente. Solo se suspende una cuenta que aun no lo esta.
            boolean suspender = alcanzaUmbral(sanciones)
                    && denunciado.getEstadoCuenta() != EstadoCuenta.SUSPENDIDA;
            if (suspender) {
                // L12-04: el motivo es el que vera al intentar iniciar sesion.
                usuarioDAO.suspender(idDenunciado, motivoSuspensionAutomatica(sanciones));
            }
            TransactionsManager.commit();

            Notificador notificador = new Notificador();
            notificador.avisar(reporte.getDenunciante().getIdUsuario(), TipoNotificacion.MODERACION,
                    "Tu reporte #" + idReporte + " fue revisado: se sancionó al usuario denunciado.");
            // L12-07: el aviso dice el mismo umbral que aplica el codigo.
            notificador.avisar(idDenunciado, TipoNotificacion.MODERACION,
                    "Recibiste una sanción por un reporte de " + texto(reporte.getMotivo())
                            + ". Llevas " + sanciones + " sanción(es) en los últimos " + DIAS_VENTANA_SANCIONES + " días"
                            + (alcanzaUmbral(sanciones) ? "." : "; con " + SANCIONES_PARA_SUSPENDER
                            + " tu cuenta se suspende automáticamente."));
            if (suspender) {
                notificador.avisar(idDenunciado, TipoNotificacion.MODERACION,
                        "Tu cuenta fue suspendida por acumular " + sanciones + " sanciones en "
                                + DIAS_VENTANA_SANCIONES + " días.");
            }
            return suspender;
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

    @Override
    public void desestimar(int idReporte, int idAdministrador) throws BLException {
        ReporteUsuario reporte = buscarReportePendiente(idReporte);
        validarAdministrador(idAdministrador);
        try {
            if (reporteDAO.resolver(idReporte, EstadoRevisionReporte.DESESTIMADO, idAdministrador) == 0) {
                throw new BLException("El reporte ya fue resuelto por otro administrador");
            }
        } catch (SQLException e) {
            throw new BLException("No se pudo desestimar el reporte", e);
        }
        new Notificador().avisar(reporte.getDenunciante().getIdUsuario(), TipoNotificacion.MODERACION,
                "Tu reporte #" + idReporte + " fue revisado y se desestimó: no se encontró una infracción.");
    }

    @Override
    public int contarSancionesRecientes(int idUsuario) throws BLException {
        buscarUsuario(idUsuario, "usuario");
        try {
            return reporteDAO.contarSancionesRecientes(idUsuario, DIAS_VENTANA_SANCIONES);
        } catch (SQLException e) {
            throw new BLException("No se pudieron contar las sanciones del usuario", e);
        }
    }

    // "NO_SE_PRESENTO_A_LA_CITA" -> "no se presento a la cita"
    private void validarDatos(ReporteUsuario reporte) throws BLException {
        if (reporte == null) {
            throw new BLException("El reporte no puede ser nulo");
        }
        reporte.setDescripcion(validarDescripcionReporte(reporte.getDescripcion()));
        if (reporte.getMotivo() == null) {
            throw new BLException("El motivo del reporte es obligatorio");
        }
        UsuarioPUCP denunciante = buscarUsuario(reporte.getDenunciante(), "denunciante");
        UsuarioPUCP denunciado = buscarUsuario(reporte.getDenunciado(), "denunciado");
        if (denunciante.getIdUsuario() == denunciado.getIdUsuario()) {
            throw new BLException("Un usuario no puede reportarse a sí mismo");
        }
        // P-05: un solo reporte PENDIENTE del mismo denunciante contra el mismo usuario.
        if (reporte.getIdReporte() == 0 && tienePendiente(denunciante.getIdUsuario(), denunciado.getIdUsuario())) {
            throw new BLException("Ya reportaste a " + denunciado.getNombres() + " " + denunciado.getApellidos()
                    + " y tu reporte sigue en revisión. Espera a que un administrador lo resuelva.");
        }
        // Si la denuncia se vincula a una transaccion, ambos deben ser sus participantes.
        if (reporte.getTransaccion() != null) {
            Transaccion transaccion = buscarTransaccion(reporte.getTransaccion().getIdTransaccion());
            int idComprador = transaccion.getComprador().getIdUsuario();
            int idVendedor = idVendedor(transaccion);
            boolean participan = (denunciante.getIdUsuario() == idComprador && denunciado.getIdUsuario() == idVendedor)
                    || (denunciante.getIdUsuario() == idVendedor && denunciado.getIdUsuario() == idComprador);
            if (!participan) {
                throw new BLException("El denunciante y el denunciado deben ser las partes de la transacción");
            }
        }
    }

    private boolean tienePendiente(int idDenunciante, int idDenunciado) throws BLException {
        try {
            for (ReporteUsuario otro : reporteDAO.findAll()) {
                if (otro.isActivo() && otro.getEstadoRevision() == EstadoRevisionReporte.PENDIENTE
                        && otro.getDenunciante() != null && otro.getDenunciante().getIdUsuario() == idDenunciante
                        && otro.getDenunciado() != null && otro.getDenunciado().getIdUsuario() == idDenunciado) {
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

    // C06: el chat se identifica por el anuncio y el comprador de la transaccion, asi que da igual
    // si reporto el comprador o el vendedor.
    @Override
    public CanalChat buscarChat(int idReporte) throws BLException {
        ReporteUsuario reporte = buscarReporte(idReporte);
        if (reporte.getTransaccion() == null) {
            return null;
        }
        Transaccion transaccion = buscarTransaccion(reporte.getTransaccion().getIdTransaccion());
        return new CanalChatBLImpl().buscarUltimo(transaccion.getAnuncio().getIdAnuncio(),
                transaccion.getComprador().getIdUsuario());
    }

    private ReporteUsuario buscarReporte(int idReporte) throws BLException {
        ReporteUsuario reporte = findById(idReporte);
        if (reporte == null || !reporte.isActivo()) {
            throw new BLException("El reporte no existe o ya no está disponible");
        }
        return reporte;
    }

    private ReporteUsuario buscarReportePendiente(int idReporte) throws BLException {
        ReporteUsuario reporte = buscarReporte(idReporte);
        if (reporte.getEstadoRevision() != EstadoRevisionReporte.PENDIENTE) {
            throw new BLException("El reporte ya fue resuelto (" + texto(reporte.getEstadoRevision()) + ")");
        }
        return reporte;
    }
}
