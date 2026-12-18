package pe.edu.pucp.reuse.dao;

import java.sql.SQLException;

import pe.edu.pucp.reuse.modelo.transacciones.PuntoEntrega;

public interface PuntoEntregaDAO extends DAO<PuntoEntrega> {

    PuntoEntrega obtenerPorNombre(String nombre) throws SQLException;

    // C17: citas PROPUESTA o CONFIRMADA en el punto de transacciones EN_NEGOCIACION o CITA_CONFIRMADA.
    int contarTransaccionesActivas(int idPuntoEntrega) throws SQLException;
}
