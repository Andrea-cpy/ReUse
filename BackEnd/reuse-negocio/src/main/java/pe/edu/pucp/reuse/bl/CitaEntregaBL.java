package pe.edu.pucp.reuse.bl;

import pe.edu.pucp.reuse.modelo.transacciones.CitaEntrega;

/**
 * Insert propone una cita; update la renegocia (solo si sigue PROPUESTA).
 */
public interface CitaEntregaBL extends RegistroBL<CitaEntrega> {

    CitaEntrega obtenerPorTransaccion(int idTransaccion) throws BLException;

    /**
     * C03: desde el chat, propone la cita de su transaccion (o renegocia la propuesta) con las
     * mismas reglas que insert/update, deja en el chat un mensaje automatico de idUsuario con el
     * lugar, la fecha y la hora, y avisa a la contraparte. Devuelve el id de la cita.
     */
    int planearDesdeChat(int idChat, int idUsuario, CitaEntrega cita) throws BLException;

    /**
     * L12-02: el comprador o el vendedor cambia el punto, la fecha y la hora de una cita PROPUESTA o
     * CONFIRMADA cuya fecha no paso. La cita vuelve a PROPUESTA y se reinician las dos confirmaciones;
     * si estaba confirmada, la transaccion vuelve a EN_NEGOCIACION y el anuncio sigue RESERVADO.
     * Deja un mensaje automatico en el chat y avisa a la contraparte. El motivo es opcional.
     */
    void reprogramar(int idCita, int idUsuario, CitaEntrega nueva, String motivo) throws BLException;

    /**
     * L12-02: el comprador o el vendedor cancela una cita PROPUESTA o CONFIRMADA cuya fecha no paso
     * (motivo obligatorio). La cita pasa a CANCELADA, la transaccion sigue (o vuelve a) EN_NEGOCIACION
     * para proponer otra cita y, si la cita habia reservado el anuncio, este vuelve a DISPONIBLE.
     * No cancela la transaccion.
     */
    void cancelarCita(int idCita, int idUsuario, String motivo) throws BLException;
}
