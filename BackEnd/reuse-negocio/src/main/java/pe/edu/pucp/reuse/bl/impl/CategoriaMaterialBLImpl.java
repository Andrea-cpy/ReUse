package pe.edu.pucp.reuse.bl.impl;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import pe.edu.pucp.reuse.bl.BLException;
import pe.edu.pucp.reuse.bl.CategoriaMaterialBL;
import pe.edu.pucp.reuse.dao.CategoriaMaterialDAO;
import pe.edu.pucp.reuse.dao.MaterialAcademicoDAO;
import pe.edu.pucp.reuse.dao.impl.CategoriaMaterialDAOImpl;
import pe.edu.pucp.reuse.dao.impl.MaterialAcademicoDAOImpl;
import pe.edu.pucp.reuse.dao.transacciones.TransactionsManager;
import pe.edu.pucp.reuse.modelo.catalogo.CategoriaMaterial;
import pe.edu.pucp.reuse.modelo.catalogo.MaterialAcademico;

public class CategoriaMaterialBLImpl extends BaseBLImpl implements CategoriaMaterialBL {

    private final CategoriaMaterialDAO categoriaDAO = new CategoriaMaterialDAOImpl();
    private final MaterialAcademicoDAO materialDAO = new MaterialAcademicoDAOImpl();

    // C02: toda categoria tiene al menos un material; la categoria y sus materiales se registran juntos.
    @Override
    public int insert(CategoriaMaterial categoria) throws BLException {
        validarDatos(categoria);
        validarNombreUnico(categoria);
        validarMaterialesNuevos(categoria);

        TransactionsManager.iniciar();
        try {
            int idCategoria = categoriaDAO.insert(categoria);
            for (MaterialAcademico material : categoria.getMateriales()) {
                materialDAO.insert(material);
            }
            TransactionsManager.commit();
            return idCategoria;
        } catch (SQLException | RuntimeException e) {
            if (TransactionsManager.activa()) {
                TransactionsManager.rollback();
            }
            throw new BLException("No se pudo registrar la categoría con su material académico", e);
        }
    }

    @Override
    public int update(CategoriaMaterial categoria) throws BLException {
        validarDatos(categoria);
        validarExiste(categoria.getIdCategoria());
        validarNombreUnico(categoria);
        if (!categoria.isActivo()) {
            throw new BLException("Para dar de baja una categoría, elimínala desde la lista de categorías.");
        }
        try {
            return categoriaDAO.update(categoria);
        } catch (SQLException e) {
            throw new BLException("No se pudo actualizar la categoría", e);
        }
    }

    /**
     * C02: la categoria no puede quedar activa sin materiales ni sus materiales sin categoria activa:
     * se dan de baja juntos, siempre que ningun material tenga anuncios activos.
     */
    @Override
    public int delete(int idCategoria) throws BLException {
        validarExiste(idCategoria);
        List<MaterialAcademico> materiales = new ArrayList<>();
        try {
            for (MaterialAcademico material : materialDAO.findAll()) {
                if (material.getCategoria() != null && material.getCategoria().getIdCategoria() == idCategoria) {
                    if (materialDAO.contarAnuncios(material.getIdMaterial()) > 0) {
                        throw new BLException("No se puede eliminar la categoría porque el material «"
                                + material.getTitulo() + "» tiene anuncios activos.");
                    }
                    materiales.add(material);
                }
            }
        } catch (SQLException e) {
            throw new BLException("No se pudieron verificar los materiales de la categoría", e);
        }

        TransactionsManager.iniciar();
        try {
            for (MaterialAcademico material : materiales) {
                materialDAO.delete(material.getIdMaterial());
            }
            int filas = categoriaDAO.delete(idCategoria);
            TransactionsManager.commit();
            return filas;
        } catch (SQLException | RuntimeException e) {
            if (TransactionsManager.activa()) {
                TransactionsManager.rollback();
            }
            throw new BLException("No se pudo eliminar la categoría", e);
        }
    }

    @Override
    public CategoriaMaterial findById(int idCategoria) throws BLException {
        try {
            return categoriaDAO.findById(idCategoria);
        } catch (SQLException e) {
            throw new BLException("No se pudo recuperar la categoría", e);
        }
    }

    @Override
    public ArrayList<CategoriaMaterial> findAll() throws BLException {
        try {
            return categoriaDAO.findAll();
        } catch (SQLException e) {
            throw new BLException("No se pudieron listar las categorías", e);
        }
    }

    private void validarDatos(CategoriaMaterial categoria) throws BLException {
        if (categoria == null) {
            throw new BLException("La categoría no puede ser nula");
        }
        validarTexto(categoria.getNombre(), "El nombre de la categoría es obligatorio");
        validarLongitudMaxima(categoria.getNombre(), 80, "El nombre de la categoría");
        validarLongitudMaxima(categoria.getDescripcion(), 300, "La descripción de la categoría");
    }

    // Al menos un material, con titulo y carreras validos y sin titulos repetidos.
    private void validarMaterialesNuevos(CategoriaMaterial categoria) throws BLException {
        if (categoria.getMateriales().isEmpty()) {
            throw new BLException("Registra al menos un material académico para la categoría.");
        }
        MaterialAcademicoBLImpl materialBL = new MaterialAcademicoBLImpl();
        Set<String> titulos = new HashSet<>();
        for (MaterialAcademico material : categoria.getMateriales()) {
            materialBL.validarTituloYCarreras(material);
            if (!titulos.add(material.getTitulo().trim().toLowerCase(Locale.ROOT))) {
                throw new BLException("El material «" + material.getTitulo() + "» está repetido.");
            }
        }
    }

    private void validarExiste(int idCategoria) throws BLException {
        if (findById(idCategoria) == null) {
            throw new BLException("La categoría no existe o ya no está disponible");
        }
    }

    private void validarNombreUnico(CategoriaMaterial categoria) throws BLException {
        try {
            CategoriaMaterial existente = categoriaDAO.obtenerPorNombre(categoria.getNombre());
            if (existente != null && existente.getIdCategoria() != categoria.getIdCategoria()) {
                throw new BLException("Ya existe una categoría con el nombre '" + categoria.getNombre() + "'");
            }
        } catch (SQLException e) {
            throw new BLException("No se pudo verificar la unicidad del nombre de la categoría", e);
        }
    }
}
