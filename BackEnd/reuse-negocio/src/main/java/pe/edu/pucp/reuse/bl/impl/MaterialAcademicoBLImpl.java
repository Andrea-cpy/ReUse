package pe.edu.pucp.reuse.bl.impl;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;

import pe.edu.pucp.reuse.bl.BLException;
import pe.edu.pucp.reuse.bl.MaterialAcademicoBL;
import pe.edu.pucp.reuse.dao.CarreraDAO;
import pe.edu.pucp.reuse.dao.CategoriaMaterialDAO;
import pe.edu.pucp.reuse.dao.MaterialAcademicoDAO;
import pe.edu.pucp.reuse.dao.impl.CarreraDAOImpl;
import pe.edu.pucp.reuse.dao.impl.CategoriaMaterialDAOImpl;
import pe.edu.pucp.reuse.dao.impl.MaterialAcademicoDAOImpl;
import pe.edu.pucp.reuse.dao.transacciones.TransactionsManager;
import pe.edu.pucp.reuse.modelo.academico.Carrera;
import pe.edu.pucp.reuse.modelo.catalogo.CategoriaMaterial;
import pe.edu.pucp.reuse.modelo.catalogo.MaterialAcademico;

public class MaterialAcademicoBLImpl extends BaseBLImpl implements MaterialAcademicoBL {

    private final MaterialAcademicoDAO materialDAO = new MaterialAcademicoDAOImpl();
    private final CategoriaMaterialDAO categoriaDAO = new CategoriaMaterialDAOImpl();
    private final CarreraDAO carreraDAO = new CarreraDAOImpl();

    // material_academico + material_carrera: ambas tablas o ninguna.
    @Override
    public int insert(MaterialAcademico material) throws BLException {
        validarDatos(material);
        validarTituloUnico(material);

        TransactionsManager.iniciar();
        try {
            int idMaterial = materialDAO.insert(material);
            TransactionsManager.commit();
            return idMaterial;
        } catch (SQLException | RuntimeException e) {
            if (TransactionsManager.activa()) {
                TransactionsManager.rollback();
            }
            throw new BLException("No se pudo registrar el material académico con sus carreras", e);
        }
    }

    @Override
    public int update(MaterialAcademico material) throws BLException {
        validarDatos(material);
        MaterialAcademico actual = validarExiste(material.getIdMaterial());
        validarTituloUnico(material);
        // C02: desactivarlo o cambiarlo de categoria no puede dejar a su categoria sin materiales.
        if (!material.isActivo()
                || actual.getCategoria().getIdCategoria() != material.getCategoria().getIdCategoria()) {
            validarNoEsUltimoMaterial(actual);
        }

        TransactionsManager.iniciar();
        try {
            int filas = materialDAO.update(material);
            TransactionsManager.commit();
            return filas;
        } catch (SQLException | RuntimeException e) {
            if (TransactionsManager.activa()) {
                TransactionsManager.rollback();
            }
            throw new BLException("No se pudo actualizar el material académico", e);
        }
    }

    @Override
    public int delete(int idMaterial) throws BLException {
        MaterialAcademico actual = validarExiste(idMaterial);
        try {
            int anuncios = materialDAO.contarAnuncios(idMaterial);
            if (anuncios > 0) {
                // P-02: mismo criterio que las categorias con materiales asociados.
                throw new BLException("No se puede eliminar «" + actual.getTitulo() + "»: tiene " + anuncios
                        + (anuncios == 1 ? " anuncio" : " anuncios") + ". Puedes editarlo.");
            }
        } catch (SQLException e) {
            throw new BLException("No se pudieron verificar los anuncios del material", e);
        }
        validarNoEsUltimoMaterial(actual);

        TransactionsManager.iniciar();
        try {
            int filas = materialDAO.delete(idMaterial);
            TransactionsManager.commit();
            return filas;
        } catch (SQLException | RuntimeException e) {
            if (TransactionsManager.activa()) {
                TransactionsManager.rollback();
            }
            throw new BLException("No se pudo eliminar el material académico", e);
        }
    }

    @Override
    public MaterialAcademico findById(int idMaterial) throws BLException {
        try {
            return materialDAO.findById(idMaterial);
        } catch (SQLException e) {
            throw new BLException("No se pudo recuperar el material académico", e);
        }
    }

    @Override
    public ArrayList<MaterialAcademico> findAll() throws BLException {
        try {
            return materialDAO.findAll();
        } catch (SQLException e) {
            throw new BLException("No se pudieron listar los materiales académicos", e);
        }
    }

    private void validarDatos(MaterialAcademico material) throws BLException {
        validarTituloYCarreras(material);
        // C02: un material siempre pertenece a una categoria activa.
        if (material.getCategoria() == null) {
            throw new BLException("Elige la categoría del material académico.");
        }
        try {
            CategoriaMaterial categoria = categoriaDAO.findById(material.getCategoria().getIdCategoria());
            if (categoria == null || !categoria.isActivo()) {
                throw new BLException("La categoría elegida no existe o ya no está disponible.");
            }
        } catch (SQLException e) {
            throw new BLException("No se pudo verificar la categoría del material", e);
        }
    }

    /**
     * Titulo y carreras del material. Tambien la usa CategoriaMaterialBLImpl para validar el primer
     * material de una categoria nueva (que aun no existe en la BD).
     */
    void validarTituloYCarreras(MaterialAcademico material) throws BLException {
        if (material == null) {
            throw new BLException("El material académico no puede ser nulo");
        }
        validarTexto(material.getTitulo(), "El título del material es obligatorio.");
        // P-02: se quitan los espacios sobrantes (al inicio, al final y repetidos) antes de validar y guardar.
        material.setTitulo(material.getTitulo().trim().replaceAll("\\s+", " "));
        validarLongitudMaxima(material.getTitulo(), 200, "El título del material");
        // Un material se relaciona con una o mas carreras.
        if (material.getCarreras().isEmpty()) {
            throw new BLException("El material debe estar asociado al menos a una carrera.");
        }
        try {
            Set<Integer> idsCarreras = new HashSet<>();
            for (Carrera carrera : material.getCarreras()) {
                if (!idsCarreras.add(carrera.getIdCarrera())) {
                    throw new BLException("Una carrera está repetida en el material.");
                }
                Carrera existente = carreraDAO.findById(carrera.getIdCarrera());
                if (existente == null || !existente.isActivo()) {
                    throw new BLException("La carrera no existe o ya no está disponible");
                }
            }
        } catch (SQLException e) {
            throw new BLException("No se pudieron verificar las carreras del material", e);
        }
    }

    // C02 / P-02: no se repite el titulo dentro de la misma categoria. La comparacion la hace la BD con la
    // intercalacion utf8mb4_unicode_ci: no distingue mayusculas ni tildes («Calculo» = «Cálculo»).
    private void validarTituloUnico(MaterialAcademico material) throws BLException {
        try {
            MaterialAcademico existente = materialDAO.obtenerPorTitulo(material.getTitulo().trim(),
                    material.getCategoria().getIdCategoria());
            if (existente != null && existente.getIdMaterial() != material.getIdMaterial()) {
                throw new BLException("Ya existe el material académico «" + existente.getTitulo()
                        + "» en esta categoría. Elígelo en la lista.");
            }
        } catch (SQLException e) {
            throw new BLException("No se pudo verificar si el material ya existe", e);
        }
    }

    // C02: una categoria activa siempre conserva al menos un material activo.
    private void validarNoEsUltimoMaterial(MaterialAcademico material) throws BLException {
        try {
            if (material.isActivo() && categoriaDAO.contarMateriales(material.getCategoria().getIdCategoria()) <= 1) {
                throw new BLException("No se puede eliminar ni desactivar el último material académico de la categoría. "
                        + "Una categoría debe tener al menos un material.");
            }
        } catch (SQLException e) {
            throw new BLException("No se pudieron verificar los materiales de la categoría", e);
        }
    }

    private MaterialAcademico validarExiste(int idMaterial) throws BLException {
        MaterialAcademico material = findById(idMaterial);
        if (material == null || !material.isActivo()) {
            throw new BLException("El material académico no existe o ya no está disponible");
        }
        return material;
    }
}
