package pe.edu.pucp.reuse.dao;

import java.sql.SQLException;

import pe.edu.pucp.reuse.modelo.catalogo.MaterialAcademico;

/**
 * Material academico con sus carreras (tabla intermedia material_carrera, N:M).
 * insert, update y delete escriben en ambas tablas y requieren una
 * transaccion abierta por la capa de negocio.
 */
public interface MaterialAcademicoDAO extends DAO<MaterialAcademico> {

    int contarAnuncios(int idMaterial) throws SQLException;

    // C02: material activo con ese titulo en la categoria (sin distinguir mayusculas); null si no hay.
    MaterialAcademico obtenerPorTitulo(String titulo, int idCategoria) throws SQLException;
}
