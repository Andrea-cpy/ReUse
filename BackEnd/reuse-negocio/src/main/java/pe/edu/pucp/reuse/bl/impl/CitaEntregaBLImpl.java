package pe.edu.pucp.reuse.bl.impl;

import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;

import pe.edu.pucp.reuse.bl.BLException;
import pe.edu.pucp.reuse.modelo.HoraPeru;
import pe.edu.pucp.reuse.bl.CitaEntregaBL;
import pe.edu.pucp.reuse.dao.CanalChatDAO;
import pe.edu.pucp.reuse.dao.CitaEntregaDAO;
import pe.edu.pucp.reuse.dao.MensajeDAO;
import pe.edu.pucp.reuse.dao.PuntoEntregaDAO;
import pe.edu.pucp.reuse.dao.impl.CanalChatDAOImpl;
import pe.edu.pucp.reuse.dao.impl.CitaEntregaDAOImpl;
import pe.edu.pucp.reuse.dao.impl.MensajeDAOImpl;
import pe.edu.pucp.reuse.dao.impl.PuntoEntregaDAOImpl;
import pe.edu.pucp.reuse.dao.transacciones.TransactionsManager;
import pe.edu.pucp.reuse.modelo.enums.EstadoAnuncio;
import pe.edu.pucp.reuse.modelo.enums.EstadoCanalChat;
import pe.edu.pucp.reuse.modelo.enums.EstadoCita;
import pe.edu.pucp.reuse.modelo.enums.EstadoTransaccion;
import pe.edu.pucp.reuse.modelo.enums.TipoNotificacion;
import pe.edu.pucp.reuse.modelo.mensajeria.CanalChat;
import pe.edu.pucp.reuse.modelo.mensajeria.Mensaje;
import pe.edu.pucp.reuse.modelo.usuarios.UsuarioPUCP;
import pe.edu.pucp.reuse.modelo.transacciones.CitaEntrega;
import pe.edu.pucp.reuse.modelo.transacciones.PuntoEntrega;
import pe.edu.pucp.reuse.modelo.transacciones.Transaccion;

public class CitaEntregaBLImpl extends BaseBLImpl implements CitaEntregaBL {

    private static final DateTimeFormatter FORMATO_FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter FORMATO_HORA = DateTimeFormatter.ofPattern("HH:mm");

    private final CitaEntregaDAO citaDAO = new CitaEntregaDAOImpl();
    private final PuntoEntregaDAO puntoDAO = new PuntoEntregaDAOImpl();
    private final CanalChatDAO chatDAO = new CanalChatDAOImpl();
    private final MensajeDAO mensajeDAO = new MensajeDAOImpl();

    // Proponer una cita para una transaccion en negociacion.
    @Override
    public int insert(CitaEntrega cita) throws BLException {
        validarDatos(cita);
        CitaEntrega existente;
        try {
            existente = citaDAO.obtenerPorTransaccion(cita.getTransaccion().getIdTransaccion());
        } catch (SQLException e) {
            throw new BLException("No se pudo verificar la cita de la transacción", e);
        }
        // L12-02: una sola cita por transaccion (uq_cita_entrega_transaccion). Si la anterior se cancelo,
        // la nueva propuesta reutiliza esa misma fila.
        if (existente != null && existente.getEstado() != EstadoCita.CANCELADA) {
            throw new BLException("La transacción ya tiene una cita; renegocia la cita existente");
        }
        cita.setEstado(EstadoCita.PROPUESTA);
        // C05: proponer la cita no cuenta como confirmarla; cada parte la confirma despues.
        cita.setConfirmacionComprador(false);
        cita.setConfirmacionVendedor(false);
        try {
            if (existente != null) {
                cita.setIdCita(existente.getIdCita());
                citaDAO.update(cita);
                return existente.getIdCita();
            }
            return citaDAO.insert(cita);
        } catch (SQLException e) {
            throw new BLException("No se pudo registrar la cita", e);
        }
    }

    // Renegociar fecha o punto mientras la cita siga PROPUESTA.
    @Override
    public int update(CitaEntrega cita) throws BLException {
        validarDatos(cita);
        CitaEntrega actual = buscarCita(cita.getIdCita());
        if (actual.getEstado() != EstadoCita.PROPUESTA) {
            throw new BLException("Solo se puede renegociar una cita propuesta (estado actual: "
                    + texto(actual.getEstado()) + ")");
        }
        if (actual.getTransaccion().getIdTransaccion() != cita.getTransaccion().getIdTransaccion()) {
            throw new BLException("No se puede mover una cita a otra transacción");
        }
        cita.setEstado(EstadoCita.PROPUESTA);
        // C05: otra fecha u otro lugar reinicia las dos confirmaciones.
        cita.setConfirmacionComprador(false);
        cita.setConfirmacionVendedor(false);
        try {
            return citaDAO.update(cita);
        } catch (SQLException e) {
            throw new BLException("No se pudo renegociar la cita", e);
        }
    }

    @Override
    public int delete(int idCita) throws BLException {
        CitaEntrega actual = buscarCita(idCita);
        if (actual.getEstado() == EstadoCita.CONFIRMADA || actual.getEstado() == EstadoCita.REALIZADA) {
            throw new BLException("No se puede eliminar una cita " + texto(actual.getEstado())
                    + "; cancela la transacción si corresponde");
        }
        try {
            return citaDAO.delete(idCita);
        } catch (SQLException e) {
            throw new BLException("No se pudo eliminar la cita", e);
        }
    }

    @Override
    public CitaEntrega findById(int idCita) throws BLException {
        try {
            return citaDAO.findById(idCita);
        } catch (SQLException e) {
            throw new BLException("No se pudo recuperar la cita", e);
        }
    }

    @Override
    public ArrayList<CitaEntrega> findAll() throws BLException {
        try {
            return citaDAO.findAll();
        } catch (SQLException e) {
            throw new BLException("No se pudieron listar las citas", e);
        }
    }

    @Override
    public CitaEntrega obtenerPorTransaccion(int idTransaccion) throws BLException {
        try {
            return citaDAO.obtenerPorTransaccion(idTransaccion);
        } catch (SQLException e) {
            throw new BLException("No se pudo recuperar la cita de la transacción", e);
        }
    }

    /**
     * C03: "Planear cita" del chat. Propone la cita de la transaccion del chat o renegocia la que
     * sigue PROPUESTA (mismas reglas que insert y update), y en la misma transaccion de BD deja en
     * el chat un mensaje automatico con el lugar, la fecha y la hora. Luego avisa a la contraparte.
     */
    @Override
    public int planearDesdeChat(int idChat, int idUsuario, CitaEntrega cita) throws BLException {
        if (cita == null) {
            throw new BLException("Indica el punto de entrega y la fecha y hora de la cita.");
        }
        CanalChat chat;
        try {
            chat = chatDAO.findById(idChat);
        } catch (SQLException e) {
            throw new BLException("No se pudo recuperar el chat", e);
        }
        if (chat == null || !chat.isActivo()) {
            throw new BLException("La conversación no existe o ya no está disponible.");
        }
        if (chat.getEstado() != EstadoCanalChat.ACTIVO) {
            throw new BLException("Solo se puede planear una cita en una conversación activa.");
        }
        int idComprador = chat.getComprador().getIdUsuario();
        int idVendedorChat = chat.getAnuncio().getVendedor().getIdUsuario();
        if (idUsuario != idComprador && idUsuario != idVendedorChat) {
            throw new BLException("Solo el comprador o el vendedor pueden planear la cita.");
        }
        Transaccion transaccion = new TransaccionBLImpl().buscarPorChat(idChat);
        if (transaccion == null) {
            throw new BLException("Todavía no hay una transacción para coordinar la entrega: "
                    + "primero el vendedor debe aceptar una oferta.");
        }
        cita.setTransaccion(transaccion);
        validarDatos(cita);

        CitaEntrega actual;
        PuntoEntrega punto;
        try {
            actual = citaDAO.obtenerPorTransaccion(transaccion.getIdTransaccion());
            punto = puntoDAO.findById(cita.getPuntoEntrega().getIdPuntoEntrega());
        } catch (SQLException e) {
            throw new BLException("No se pudo verificar la cita de la transacción", e);
        }
        // L12-02: una cita CANCELADA se reemplaza por la nueva propuesta (misma fila).
        if (actual != null && actual.getEstado() != EstadoCita.PROPUESTA && actual.getEstado() != EstadoCita.CANCELADA) {
            throw new BLException("La cita de esta transacción ya está confirmada: para cambiarla usa «Reprogramar cita».");
        }
        cita.setEstado(EstadoCita.PROPUESTA);
        cita.setConfirmacionComprador(false);
        cita.setConfirmacionVendedor(false);
        if (actual != null) {
            cita.setIdCita(actual.getIdCita());
        }
        String detalle = punto.getNombre() + ", el " + cita.getFechaHora().format(FORMATO_FECHA)
                + " a las " + cita.getFechaHora().format(FORMATO_HORA);
        UsuarioPUCP emisor = new UsuarioPUCP();
        emisor.setIdUsuario(idUsuario);
        Mensaje mensaje = new Mensaje((actual == null ? "Propuse una cita de entrega: " : "Propuse otra cita de entrega: ")
                + detalle + ". Confírmala desde la transacción.", chat, emisor);
        mensaje.setLeido(false);

        int idCita;
        TransactionsManager.iniciar();
        try {
            if (actual == null) {
                idCita = citaDAO.insert(cita);
            } else {
                citaDAO.update(cita);
                idCita = actual.getIdCita();
            }
            mensajeDAO.insert(mensaje);
            TransactionsManager.commit();
        } catch (SQLException | RuntimeException e) {
            if (TransactionsManager.activa()) {
                TransactionsManager.rollback();
            }
            throw new BLException("No se pudo planear la cita. Inténtalo de nuevo.", e);
        }
        int idContraparte = idUsuario == idComprador ? idVendedorChat : idComprador;
        new Notificador().avisar(idContraparte, TipoNotificacion.SISTEMA,
                "Te propusieron una cita de entrega para «" + chat.getAnuncio().getTitulo() + "»: " + detalle + ".");
        return idCita;
    }

    // ---------------------------------------------------------------- L12-02: reprogramar y cancelar

    private static final int LONGITUD_MAXIMA_MOTIVO = 300;

    @Override
    public void reprogramar(int idCita, int idUsuario, CitaEntrega nueva, String motivo) throws BLException {
        CambioCita cambio = validarCambio(idCita, idUsuario);
        if (nueva == null || nueva.getFechaHora() == null || !nueva.getFechaHora().isAfter(HoraPeru.ahora())) {
            throw new BLException("Elige una fecha y hora futuras para la nueva cita.");
        }
        if (nueva.getPuntoEntrega() == null) {
            throw new BLException("Elige el punto de entrega de la nueva cita.");
        }
        PuntoEntrega punto;
        try {
            punto = puntoDAO.findById(nueva.getPuntoEntrega().getIdPuntoEntrega());
        } catch (SQLException e) {
            throw new BLException("No se pudo verificar el punto de entrega", e);
        }
        if (punto == null || !punto.isActivo()) {
            throw new BLException("El punto de entrega elegido no existe o está deshabilitado.");
        }
        String motivoLimpio = motivo == null ? "" : motivo.trim();
        validarLongitudMaxima(motivoLimpio, LONGITUD_MAXIMA_MOTIVO, "El motivo");

        CitaEntrega cita = cambio.cita;
        cita.setFechaHora(nueva.getFechaHora());
        cita.setPuntoEntrega(punto);
        cita.setTransaccion(cambio.transaccion);
        cita.setEstado(EstadoCita.PROPUESTA);
        cita.setConfirmacionComprador(false);
        cita.setConfirmacionVendedor(false);
        String detalle = punto.getNombre() + ", el " + cita.getFechaHora().format(FORMATO_FECHA)
                + " a las " + cita.getFechaHora().format(FORMATO_HORA);
        String texto = "Reprogramé la cita de entrega: " + detalle + "."
                + (motivoLimpio.isEmpty() ? "" : " Motivo: " + motivoLimpio + ".")
                + " Confírmala desde la transacción.";

        TransactionsManager.iniciar();
        try {
            citaDAO.update(cita);
            volverANegociacion(cambio.transaccion);
            dejarMensaje(cambio, idUsuario, texto);
            TransactionsManager.commit();
        } catch (SQLException | RuntimeException e) {
            if (TransactionsManager.activa()) {
                TransactionsManager.rollback();
            }
            throw new BLException("No se pudo reprogramar la cita. Inténtalo de nuevo.", e);
        }
        new Notificador().avisar(cambio.idContraparte(idUsuario), TipoNotificacion.SISTEMA,
                "Reprogramaron la cita de entrega de «" + cambio.tituloAnuncio() + "»: " + detalle + "."
                        + (motivoLimpio.isEmpty() ? "" : " Motivo: " + motivoLimpio + "."));
    }

    @Override
    public void cancelarCita(int idCita, int idUsuario, String motivo) throws BLException {
        CambioCita cambio = validarCambio(idCita, idUsuario);
        validarTexto(motivo, "Indica el motivo por el que cancelas la cita.");
        String motivoLimpio = motivo.trim();
        validarLongitudMaxima(motivoLimpio, LONGITUD_MAXIMA_MOTIVO, "El motivo");
        boolean liberarAnuncio;
        try {
            liberarAnuncio = anuncioReservadoPor(cambio.transaccion);
        } catch (SQLException e) {
            throw new BLException("No se pudo verificar el anuncio de la transacción", e);
        }
        String texto = "Cancelé la cita de entrega. Motivo: " + motivoLimpio
                + ". La negociación sigue abierta: podemos proponer otra cita.";

        TransactionsManager.iniciar();
        try {
            citaDAO.cambiarEstado(idCita, EstadoCita.CANCELADA);
            volverANegociacion(cambio.transaccion);
            if (liberarAnuncio) {
                anuncioDAO.cambiarEstado(cambio.transaccion.getAnuncio().getIdAnuncio(),
                        EstadoAnuncio.RESERVADO, EstadoAnuncio.DISPONIBLE);
            }
            dejarMensaje(cambio, idUsuario, texto);
            TransactionsManager.commit();
        } catch (SQLException | RuntimeException e) {
            if (TransactionsManager.activa()) {
                TransactionsManager.rollback();
            }
            throw new BLException("No se pudo cancelar la cita. Inténtalo de nuevo.", e);
        }
        new Notificador().avisar(cambio.idContraparte(idUsuario), TipoNotificacion.SISTEMA,
                "Cancelaron la cita de entrega de «" + cambio.tituloAnuncio() + "». Motivo: " + motivoLimpio
                        + ". La negociación sigue abierta para proponer otra cita.");
    }

    /** Reglas comunes de reprogramar y cancelar. */
    private CambioCita validarCambio(int idCita, int idUsuario) throws BLException {
        CitaEntrega cita = buscarCita(idCita);
        Transaccion transaccion = buscarTransaccion(cita.getTransaccion().getIdTransaccion());
        if (transaccion.getEstado() == EstadoTransaccion.COMPLETADA || transaccion.getEstado() == EstadoTransaccion.CANCELADA) {
            throw new BLException("La transacción ya está " + texto(transaccion.getEstado())
                    + ": su cita ya no se puede cambiar.");
        }
        int idComprador = transaccion.getComprador().getIdUsuario();
        int idVendedorTransaccion = idVendedor(transaccion);
        if (idUsuario != idComprador && idUsuario != idVendedorTransaccion) {
            throw new BLException("Solo el comprador o el vendedor pueden cambiar la cita.");
        }
        if (cita.getEstado() != EstadoCita.PROPUESTA && cita.getEstado() != EstadoCita.CONFIRMADA) {
            throw new BLException("Solo se puede reprogramar o cancelar una cita propuesta o confirmada (estado actual: "
                    + texto(cita.getEstado()) + ").");
        }
        if (cita.getFechaHora() == null || !cita.getFechaHora().isAfter(HoraPeru.ahora())) {
            throw new BLException("La fecha de la cita ya pasó: ya no se puede reprogramar ni cancelar.");
        }
        return new CambioCita(cita, transaccion, idComprador, idVendedorTransaccion);
    }

    // Si la cita estaba confirmada, la transaccion vuelve a negociacion y se reinician sus confirmaciones de entrega.
    private void volverANegociacion(Transaccion transaccion) throws SQLException {
        if (transaccion.getEstado() != EstadoTransaccion.CITA_CONFIRMADA) {
            return;
        }
        transaccion.setEstado(EstadoTransaccion.EN_NEGOCIACION);
        transaccion.setConfirmacionComprador(false);
        transaccion.setConfirmacionVendedor(false);
        transaccionDAO.update(transaccion);
    }

    // Mensaje automatico en el chat abierto de la negociacion (si lo hay), dentro de la misma transaccion de BD.
    private void dejarMensaje(CambioCita cambio, int idUsuario, String texto) throws SQLException {
        CanalChat chat = chatDAO.obtenerAbierto(cambio.transaccion.getAnuncio().getIdAnuncio(), cambio.idComprador);
        if (chat == null || chat.getEstado() != EstadoCanalChat.ACTIVO) {
            return;
        }
        UsuarioPUCP emisor = new UsuarioPUCP();
        emisor.setIdUsuario(idUsuario);
        Mensaje mensaje = new Mensaje(texto, chat, emisor);
        mensaje.setLeido(false);
        mensajeDAO.insert(mensaje);
    }

    private record CambioCita(CitaEntrega cita, Transaccion transaccion, int idComprador, int idVendedor) {
        int idContraparte(int idUsuario) {
            return idUsuario == idComprador ? idVendedor : idComprador;
        }

        String tituloAnuncio() {
            String titulo = transaccion.getAnuncio() == null ? null : transaccion.getAnuncio().getTitulo();
            return titulo == null ? "tu negociación" : titulo;
        }
    }

    private void validarDatos(CitaEntrega cita) throws BLException {
        if (cita == null) {
            throw new BLException("La cita no puede ser nula");
        }
        if (cita.getFechaHora() == null || !cita.getFechaHora().isAfter(HoraPeru.ahora())) {
            throw new BLException("La cita debe programarse en una fecha y hora futuras");
        }
        if (cita.getPuntoEntrega() == null) {
            throw new BLException("La cita debe indicar el punto de entrega");
        }
        try {
            PuntoEntrega punto = puntoDAO.findById(cita.getPuntoEntrega().getIdPuntoEntrega());
            if (punto == null || !punto.isActivo()) {
                throw new BLException("El punto de entrega elegido"
                        + " no existe o está deshabilitado");
            }
        } catch (SQLException e) {
            throw new BLException("No se pudo verificar el punto de entrega", e);
        }
        if (cita.getTransaccion() == null) {
            throw new BLException("La cita debe pertenecer a una transacción");
        }
        Transaccion transaccion = buscarTransaccion(cita.getTransaccion().getIdTransaccion());
        if (transaccion.getEstado() != EstadoTransaccion.EN_NEGOCIACION) {
            throw new BLException("Solo se proponen citas para transacciones en negociación (estado actual: "
                    + texto(transaccion.getEstado()) + ")");
        }
    }

    private CitaEntrega buscarCita(int idCita) throws BLException {
        CitaEntrega cita = findById(idCita);
        if (cita == null || !cita.isActivo()) {
            throw new BLException("La cita no existe o ya no está disponible");
        }
        return cita;
    }
}
