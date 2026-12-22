package pe.edu.pucp.reuse.dao;

import java.sql.SQLException;

import pe.edu.pucp.reuse.modelo.enums.EstadoCita;
import pe.edu.pucp.reuse.modelo.transacciones.CitaEntrega;

public interface CitaEntregaDAO extends DAO<CitaEntrega> {

    CitaEntrega obtenerPorTransaccion(int idTransaccion) throws SQLException;

    int cambiarEstado(int idCita, EstadoCita estado) throws SQLException;

    // C05: registra la confirmacion del comprador (true) o del vendedor (false).
    int registrarConfirmacion(int idCita, boolean delComprador) throws SQLException;
}
