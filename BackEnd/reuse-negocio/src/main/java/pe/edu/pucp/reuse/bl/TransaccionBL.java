package pe.edu.pucp.reuse.bl;

import java.util.ArrayList;

import pe.edu.pucp.reuse.modelo.transacciones.Transaccion;

public interface TransaccionBL extends RegistroBL<Transaccion> {

    /**
     * C05: registra la confirmacion de la cita del comprador o del vendedor (idUsuario). Cuando
     * ambos confirmaron, la transaccion pasa a CITA_CONFIRMADA, la cita a CONFIRMADA, el anuncio
     * a RESERVADO y las demas negociaciones del anuncio se cancelan. Si algo falla, rollback.
     */
    void confirmarCita(int idTransaccion, int idUsuario) throws BLException;

    /**
     * C03: transaccion del anuncio y comprador de un chat: la que esta en curso o, si no hay,
     * la mas reciente. Null si el chat aun no tiene transaccion.
     */
    Transaccion buscarPorChat(int idChat) throws BLException;

    /**
     * Registra la confirmacion del comprador o del vendedor; con ambas, la
     * transaccion queda COMPLETADA, el anuncio VENDIDO y la cita REALIZADA.
     */
    void confirmarEntrega(int idTransaccion, int idUsuario) throws BLException;

    /** Solo el comprador o el vendedor (idUsuario, el usuario de la sesion) pueden cancelar la transaccion. */
    void cancelar(int idTransaccion, int idUsuario) throws BLException;

    ArrayList<Transaccion> listarPorAnuncio(int idAnuncio) throws BLException;

    /** Compras y ventas del usuario: es el comprador o el vendedor del anuncio. */
    ArrayList<Transaccion> listarPorUsuario(int idUsuario) throws BLException;
}
