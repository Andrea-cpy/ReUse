package pe.edu.pucp.reuse.bl.impl;

import java.sql.SQLException;
import java.util.ArrayList;

import pe.edu.pucp.reuse.bl.BLException;
import pe.edu.pucp.reuse.bl.TransaccionBL;
import pe.edu.pucp.reuse.dao.CanalChatDAO;
import pe.edu.pucp.reuse.dao.CitaEntregaDAO;
import pe.edu.pucp.reuse.dao.OfertaDAO;
import pe.edu.pucp.reuse.dao.impl.CanalChatDAOImpl;
import pe.edu.pucp.reuse.dao.impl.CitaEntregaDAOImpl;
import pe.edu.pucp.reuse.dao.impl.OfertaDAOImpl;
import pe.edu.pucp.reuse.dao.transacciones.TransactionsManager;
import pe.edu.pucp.reuse.modelo.catalogo.Anuncio;
import pe.edu.pucp.reuse.modelo.enums.EstadoAnuncio;
import pe.edu.pucp.reuse.modelo.enums.EstadoCanalChat;
import pe.edu.pucp.reuse.modelo.enums.EstadoCita;
import pe.edu.pucp.reuse.modelo.mensajeria.CanalChat;
import pe.edu.pucp.reuse.modelo.enums.EstadoOferta;
import pe.edu.pucp.reuse.modelo.enums.EstadoTransaccion;
import pe.edu.pucp.reuse.modelo.transacciones.CitaEntrega;
import pe.edu.pucp.reuse.modelo.transacciones.Oferta;
import pe.edu.pucp.reuse.modelo.transacciones.Transaccion;
import pe.edu.pucp.reuse.modelo.usuarios.UsuarioPUCP;

public class TransaccionBLImpl extends BaseBLImpl implements TransaccionBL {

    private final CitaEntregaDAO citaDAO = new CitaEntregaDAOImpl();
    private final OfertaDAO ofertaDAO = new OfertaDAOImpl();
    private final CanalChatDAO chatDAO = new CanalChatDAOImpl();

    // Inicia una negociacion (EN_NEGOCIACION) sobre un anuncio disponible.
    @Override
    public int insert(Transaccion transaccion) throws BLException {
        if (transaccion == null) {
            throw new BLException("La transacción no puede ser nula");
        }
        Anuncio anuncio = buscarAnuncio(transaccion.getAnuncio());
        if (anuncio.getEstado() != EstadoAnuncio.DISPONIBLE) {
            throw new BLException("No se puede negociar un anuncio " + texto(anuncio.getEstado()));
        }
        UsuarioPUCP comprador = buscarUsuarioHabilitado(transaccion.getComprador(), "comprador");
        if (anuncio.getVendedor().getIdUsuario() == comprador.getIdUsuario()) {
            throw new BLException("El comprador no puede ser el vendedor del anuncio");
        }
        validarOferta(transaccion);
        validarSinNegociacionAbierta(anuncio.getIdAnuncio(), comprador.getIdUsuario());

        transaccion.setEstado(EstadoTransaccion.EN_NEGOCIACION);
        transaccion.setConfirmacionComprador(false);
        transaccion.setConfirmacionVendedor(false);
        try {
            return transaccionDAO.insert(transaccion);
        } catch (SQLException e) {
            throw new BLException("No se pudo registrar la transacción", e);
        }
    }

    // Mientras se negocia solo cambia la oferta asociada; el estado y las
    // confirmaciones cambian unicamente con confirmarCita, confirmarEntrega y cancelar.
    @Override
    public int update(Transaccion transaccion) throws BLException {
        if (transaccion == null) {
            throw new BLException("La transacción no puede ser nula");
        }
        Transaccion actual = buscarTransaccion(transaccion.getIdTransaccion());
        if (actual.getEstado() != EstadoTransaccion.EN_NEGOCIACION) {
            throw new BLException("Solo se puede actualizar una transacción en negociación");
        }
        if (transaccion.getAnuncio() == null || transaccion.getComprador() == null
                || transaccion.getAnuncio().getIdAnuncio() != actual.getAnuncio().getIdAnuncio()
                || transaccion.getComprador().getIdUsuario() != actual.getComprador().getIdUsuario()) {
            throw new BLException("No se puede cambiar el anuncio ni el comprador de una transacción");
        }
        validarOferta(transaccion);
        transaccion.setEstado(actual.getEstado());
        transaccion.setConfirmacionComprador(actual.isConfirmacionComprador());
        transaccion.setConfirmacionVendedor(actual.isConfirmacionVendedor());
        try {
            return transaccionDAO.update(transaccion);
        } catch (SQLException e) {
            throw new BLException("No se pudo actualizar la transacción", e);
        }
    }

    // No se borra el historial de ventas: solo negociaciones abiertas o canceladas.
    @Override
    public int delete(int idTransaccion) throws BLException {
        Transaccion actual = buscarTransaccion(idTransaccion);
        if (actual.getEstado() == EstadoTransaccion.COMPLETADA
                || actual.getEstado() == EstadoTransaccion.CITA_CONFIRMADA) {
            throw new BLException("No se puede eliminar una transacción " + texto(actual.getEstado())
                    + " (forma parte del historial o tiene una cita confirmada)");
        }
        TransactionsManager.iniciar();
        try {
            if (actual.getCitaEntrega() != null) {
                citaDAO.delete(actual.getCitaEntrega().getIdCita());
            }
            int filas = transaccionDAO.delete(idTransaccion);
            TransactionsManager.commit();
            return filas;
        } catch (SQLException | RuntimeException e) {
            if (TransactionsManager.activa()) {
                TransactionsManager.rollback();
            }
            throw new BLException("No se pudo eliminar la transacción", e);
        }
    }

    @Override
    public Transaccion findById(int idTransaccion) throws BLException {
        try {
            return transaccionDAO.findById(idTransaccion);
        } catch (SQLException e) {
            throw new BLException("No se pudo recuperar la transacción", e);
        }
    }

    @Override
    public ArrayList<Transaccion> findAll() throws BLException {
        try {
            return transaccionDAO.findAll();
        } catch (SQLException e) {
            throw new BLException("No se pudieron listar las transacciones", e);
        }
    }

    @Override
    public ArrayList<Transaccion> listarPorAnuncio(int idAnuncio) throws BLException {
        try {
            return transaccionDAO.listarPorAnuncio(idAnuncio);
        } catch (SQLException e) {
            throw new BLException("No se pudieron listar las transacciones del anuncio", e);
        }
    }

    /**
     * C05: cada parte confirma la cita por separado. Proponerla no cuenta como confirmarla.
     * Recien con ambas confirmaciones la cita queda CONFIRMADA, la transaccion CITA_CONFIRMADA
     * y el anuncio RESERVADO.
     */
    @Override
    public void confirmarCita(int idTransaccion, int idUsuario) throws BLException {
        Transaccion transaccion = buscarTransaccion(idTransaccion);
        if (transaccion.getEstado() != EstadoTransaccion.EN_NEGOCIACION) {
            throw new BLException("La cita solo se puede confirmar mientras la transacción está en negociación.");
        }
        boolean esComprador = transaccion.getComprador().getIdUsuario() == idUsuario;
        boolean esVendedor = idVendedor(transaccion) == idUsuario;
        if (!esComprador && !esVendedor) {
            throw new BLException("Solo el comprador o el vendedor pueden confirmar la cita.");
        }
        CitaEntrega cita = buscarCitaDe(idTransaccion);
        if (cita == null || cita.getEstado() != EstadoCita.PROPUESTA) {
            throw new BLException("La transacción no tiene una cita propuesta para confirmar.");
        }
        if ((esComprador && cita.isConfirmacionComprador()) || (esVendedor && cita.isConfirmacionVendedor())) {
            throw new BLException("Ya confirmaste esta cita. Falta que la otra parte la confirme.");
        }
        int idAnuncio = transaccion.getAnuncio().getIdAnuncio();

        TransactionsManager.iniciar();
        try {
            citaDAO.registrarConfirmacion(cita.getIdCita(), esComprador);
            // Se relee dentro de la transaccion para ver ambas confirmaciones actualizadas.
            CitaEntrega actual = citaDAO.obtenerPorTransaccion(idTransaccion);
            if (actual.isConfirmacionComprador() && actual.isConfirmacionVendedor()) {
                transaccionDAO.cambiarEstado(idTransaccion, EstadoTransaccion.CITA_CONFIRMADA);
                citaDAO.cambiarEstado(cita.getIdCita(), EstadoCita.CONFIRMADA);
                // Control optimista: solo se reserva si el anuncio sigue DISPONIBLE en la base de datos.
                // L12-02: si la cita se reprogramo despues de confirmarse, el anuncio ya esta reservado para ella.
                if (anuncioDAO.cambiarEstado(idAnuncio, EstadoAnuncio.DISPONIBLE, EstadoAnuncio.RESERVADO) == 0
                        && !anuncioReservadoPor(transaccion)) {
                    // La transaccion de BD se revierte (rollback) en el catch; el usuario solo ve el motivo.
                    throw new BLException("El anuncio ya no está disponible; no se pudo confirmar la cita");
                }
                // Solo una transaccion por anuncio puede quedar confirmada: las demas se cancelan.
                for (Transaccion otra : transaccionDAO.listarPorAnuncio(idAnuncio)) {
                    if (otra.getIdTransaccion() != idTransaccion && otra.getEstado() == EstadoTransaccion.EN_NEGOCIACION) {
                        transaccionDAO.finalizar(otra.getIdTransaccion(), EstadoTransaccion.CANCELADA);
                        if (otra.getCitaEntrega() != null) {
                            citaDAO.cambiarEstado(otra.getCitaEntrega().getIdCita(), EstadoCita.CANCELADA);
                        }
                    }
                }
            }
            TransactionsManager.commit();
        } catch (BLException e) {
            TransactionsManager.rollback();
            throw e;
        } catch (SQLException | RuntimeException e) {
            if (TransactionsManager.activa()) {
                TransactionsManager.rollback();
            }
            throw new BLException("No se pudo confirmar la cita. Inténtalo de nuevo.", e);
        }
    }

    @Override
    public void confirmarEntrega(int idTransaccion, int idUsuario) throws BLException {
        Transaccion transaccion = buscarTransaccion(idTransaccion);
        // C05: la entrega se confirma solo despues de que ambas partes confirmaron la cita.
        CitaEntrega citaActual = buscarCitaDe(idTransaccion);
        if (transaccion.getEstado() != EstadoTransaccion.CITA_CONFIRMADA || citaActual == null
                || !citaActual.isConfirmacionComprador() || !citaActual.isConfirmacionVendedor()) {
            throw new BLException("La entrega solo se puede confirmar cuando el comprador y el vendedor "
                    + "ya confirmaron la cita.");
        }
        boolean esComprador = transaccion.getComprador().getIdUsuario() == idUsuario;
        boolean esVendedor = idVendedor(transaccion) == idUsuario;
        if (!esComprador && !esVendedor) {
            throw new BLException("Solo el comprador o el vendedor pueden confirmar la entrega");
        }
        if ((esComprador && transaccion.isConfirmacionComprador())
                || (esVendedor && transaccion.isConfirmacionVendedor())) {
            throw new BLException("Ya confirmaste esta entrega");
        }
        int idAnuncio = transaccion.getAnuncio().getIdAnuncio();

        boolean completada = false;
        TransactionsManager.iniciar();
        try {
            transaccionDAO.registrarConfirmacion(idTransaccion, esComprador);
            // Se relee dentro de la transaccion para ver ambas confirmaciones actualizadas.
            Transaccion actual = transaccionDAO.findById(idTransaccion);
            if (actual.isConfirmacionComprador() && actual.isConfirmacionVendedor()) {
                completada = true;
                transaccionDAO.finalizar(idTransaccion, EstadoTransaccion.COMPLETADA);
                if (anuncioDAO.cambiarEstado(idAnuncio, EstadoAnuncio.RESERVADO, EstadoAnuncio.VENDIDO) == 0) {
                    // La transaccion de BD se revierte (rollback) en el catch.
                    throw new BLException("El anuncio ya no estaba reservado; no se completó la operación");
                }
                if (actual.getCitaEntrega() != null) {
                    citaDAO.cambiarEstado(actual.getCitaEntrega().getIdCita(), EstadoCita.REALIZADA);
                }
                // C10: con la transaccion completada, su chat se cierra (con fecha de cierre).
                CanalChat chat = chatDAO.obtenerAbierto(idAnuncio, transaccion.getComprador().getIdUsuario());
                if (chat != null) {
                    chatDAO.cerrar(chat.getIdChat(), EstadoCanalChat.CERRADO);
                }
            }
            TransactionsManager.commit();
        } catch (BLException e) {
            TransactionsManager.rollback();
            throw e;
        } catch (SQLException | RuntimeException e) {
            if (TransactionsManager.activa()) {
                TransactionsManager.rollback();
            }
            throw new BLException("No se pudo confirmar la entrega. Inténtalo de nuevo.", e);
        }
        // RF-18: una venta completada puede desbloquear insignias de ambas partes.
        if (completada) {
            InsigniaUsuarioBLImpl insignias = new InsigniaUsuarioBLImpl();
            insignias.evaluarSinFallar(transaccion.getComprador().getIdUsuario());
            insignias.evaluarSinFallar(idVendedor(transaccion));
        }
    }

    @Override
    public void cancelar(int idTransaccion, int idUsuario) throws BLException {
        Transaccion transaccion = buscarTransaccion(idTransaccion);
        // Antes cualquiera que conociera el id podia cancelarla: solo pueden hacerlo sus participantes.
        if (transaccion.getComprador().getIdUsuario() != idUsuario && idVendedor(transaccion) != idUsuario) {
            throw new BLException("Solo el comprador o el vendedor pueden cancelar la transacción.");
        }
        EstadoTransaccion estado = transaccion.getEstado();
        if (estado == EstadoTransaccion.COMPLETADA || estado == EstadoTransaccion.CANCELADA) {
            throw new BLException("La transacción ya está " + texto(estado));
        }
        int idAnuncio = transaccion.getAnuncio().getIdAnuncio();
        CitaEntrega cita = transaccion.getCitaEntrega();
        boolean liberarAnuncio;
        try {
            liberarAnuncio = anuncioReservadoPor(transaccion);
        } catch (SQLException e) {
            throw new BLException("No se pudo verificar el anuncio de la transacción", e);
        }

        TransactionsManager.iniciar();
        try {
            transaccionDAO.finalizar(idTransaccion, EstadoTransaccion.CANCELADA);
            if (cita != null) {
                citaDAO.cambiarEstado(cita.getIdCita(), EstadoCita.CANCELADA);
            }
            // Si la cita estaba confirmada (o se reprogramo despues de confirmarse, L12-02),
            // el anuncio se libera para otros compradores.
            if (liberarAnuncio) {
                anuncioDAO.cambiarEstado(idAnuncio, EstadoAnuncio.RESERVADO, EstadoAnuncio.DISPONIBLE);
            }
            TransactionsManager.commit();
        } catch (SQLException | RuntimeException e) {
            if (TransactionsManager.activa()) {
                TransactionsManager.rollback();
            }
            throw new BLException("No se pudo cancelar la transacción. Inténtalo de nuevo.", e);
        }
    }

    // C03: la transaccion en curso del anuncio y comprador del chat o, si no hay, la mas reciente.
    @Override
    public Transaccion buscarPorChat(int idChat) throws BLException {
        CanalChat chat;
        try {
            chat = chatDAO.findById(idChat);
        } catch (SQLException e) {
            throw new BLException("No se pudo recuperar el chat", e);
        }
        if (chat == null || !chat.isActivo()) {
            throw new BLException("La conversación no existe o ya no está disponible.");
        }
        Transaccion ultima = null;
        // listarPorAnuncio devuelve las transacciones de la mas antigua a la mas reciente.
        for (Transaccion transaccion : listarPorAnuncio(chat.getAnuncio().getIdAnuncio())) {
            if (transaccion.getComprador().getIdUsuario() != chat.getComprador().getIdUsuario()) {
                continue;
            }
            if (transaccion.getEstado() == EstadoTransaccion.EN_NEGOCIACION
                    || transaccion.getEstado() == EstadoTransaccion.CITA_CONFIRMADA) {
                return transaccion;
            }
            ultima = transaccion;
        }
        return ultima;
    }

    private CitaEntrega buscarCitaDe(int idTransaccion) throws BLException {
        try {
            return citaDAO.obtenerPorTransaccion(idTransaccion);
        } catch (SQLException e) {
            throw new BLException("No se pudo recuperar la cita de la transacción", e);
        }
    }

    // La oferta es opcional; si se indica, debe ser del mismo comprador y anuncio y no estar rechazada.

    @Override
    public ArrayList<Transaccion> listarPorUsuario(int idUsuario) throws BLException {
        ArrayList<Transaccion> resultado = new ArrayList<>();
        for (Transaccion transaccion : findAll()) {
            boolean esComprador = transaccion.getComprador() != null
                    && transaccion.getComprador().getIdUsuario() == idUsuario;
            boolean esVendedor = transaccion.getAnuncio() != null && transaccion.getAnuncio().getVendedor() != null
                    && transaccion.getAnuncio().getVendedor().getIdUsuario() == idUsuario;
            if (esComprador || esVendedor) {
                resultado.add(transaccion);
            }
        }
        return resultado;
    }

    private void validarOferta(Transaccion transaccion) throws BLException {
        if (transaccion.getOferta() == null) {
            return;
        }
        Oferta oferta;
        try {
            oferta = ofertaDAO.findById(transaccion.getOferta().getIdOferta());
        } catch (SQLException e) {
            throw new BLException("No se pudo verificar la oferta", e);
        }
        if (oferta == null || !oferta.isActivo()) {
            throw new BLException("La oferta no existe o ya no está disponible");
        }
        if (oferta.getAnuncio().getIdAnuncio() != transaccion.getAnuncio().getIdAnuncio()
                || oferta.getComprador().getIdUsuario() != transaccion.getComprador().getIdUsuario()) {
            throw new BLException("La oferta debe ser del mismo comprador y del mismo anuncio que la transacción");
        }
        if (oferta.getEstado() == EstadoOferta.RECHAZADA || oferta.getEstado() == EstadoOferta.CONTRAOFERTADA) {
            throw new BLException("No se puede usar una oferta " + texto(oferta.getEstado()));
        }
    }

    private void validarSinNegociacionAbierta(int idAnuncio, int idComprador) throws BLException {
        for (Transaccion existente : listarPorAnuncio(idAnuncio)) {
            if (existente.getComprador().getIdUsuario() == idComprador
                    && (existente.getEstado() == EstadoTransaccion.EN_NEGOCIACION
                    || existente.getEstado() == EstadoTransaccion.CITA_CONFIRMADA)) {
                throw new BLException("El comprador ya tiene una negociación abierta para este anuncio");
            }
        }
    }
}
