package pe.edu.pucp.reuse.bl.impl;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

import pe.edu.pucp.reuse.bl.BLException;
import pe.edu.pucp.reuse.bl.FacultadBL;
import pe.edu.pucp.reuse.dao.CarreraDAO;
import pe.edu.pucp.reuse.dao.FacultadDAO;
import pe.edu.pucp.reuse.dao.impl.CarreraDAOImpl;
import pe.edu.pucp.reuse.dao.impl.FacultadDAOImpl;
import pe.edu.pucp.reuse.dao.transacciones.TransactionsManager;
import pe.edu.pucp.reuse.modelo.academico.Carrera;
import pe.edu.pucp.reuse.modelo.academico.Facultad;

public class FacultadBLImpl extends BaseBLImpl implements FacultadBL {

    private final FacultadDAO facultadDAO = new FacultadDAOImpl();
    private final CarreraDAO carreraDAO = new CarreraDAOImpl();

    // C18: toda facultad tiene al menos una carrera; facultad y carreras se registran juntas.
    @Override
    public int insert(Facultad facultad) throws BLException {
        validarDatos(facultad);
        validarNombreUnico(facultad);
        validarCarrerasNuevas(facultad);

        TransactionsManager.iniciar();
        try {
            int idFacultad = facultadDAO.insert(facultad);
            for (Carrera carrera : facultad.getCarreras()) {
                carreraDAO.insert(carrera);
            }
            TransactionsManager.commit();
            return idFacultad;
        } catch (SQLException | RuntimeException e) {
            if (TransactionsManager.activa()) {
                TransactionsManager.rollback();
            }
            throw new BLException("No se pudo registrar la facultad con sus carreras", e);
        }
    }

    @Override
    public int update(Facultad facultad) throws BLException {
        validarDatos(facultad);
        validarExiste(facultad.getIdFacultad());
        validarNombreUnico(facultad);
        if (!facultad.isActivo()) {
            throw new BLException("Para dar de baja una facultad, elimínala desde la lista de facultades.");
        }
        try {
            return facultadDAO.update(facultad);
        } catch (SQLException e) {
            throw new BLException("No se pudo actualizar la facultad", e);
        }
    }

    /**
     * La facultad no puede quedar activa sin carreras ni sus carreras sin facultad: se dan de
     * baja juntas, siempre que ninguna carrera tenga alumnos o materiales asociados.
     */
    @Override
    public int delete(int idFacultad) throws BLException {
        validarExiste(idFacultad);
        ArrayList<Carrera> carreras;
        try {
            carreras = carreraDAO.listarPorFacultad(idFacultad);
            for (Carrera carrera : carreras) {
                if (carreraDAO.contarUsuarios(carrera.getIdCarrera()) > 0) {
                    throw new BLException("No se puede eliminar la facultad porque la carrera «"
                            + carrera.getNombre() + "» tiene alumnos.");
                }
                if (carreraDAO.contarMateriales(carrera.getIdCarrera()) > 0) {
                    throw new BLException("No se puede eliminar la facultad porque la carrera «"
                            + carrera.getNombre() + "» tiene materiales asociados.");
                }
            }
        } catch (SQLException e) {
            throw new BLException("No se pudieron verificar las carreras de la facultad", e);
        }

        TransactionsManager.iniciar();
        try {
            for (Carrera carrera : carreras) {
                carreraDAO.delete(carrera.getIdCarrera());
            }
            int filas = facultadDAO.delete(idFacultad);
            TransactionsManager.commit();
            return filas;
        } catch (SQLException | RuntimeException e) {
            if (TransactionsManager.activa()) {
                TransactionsManager.rollback();
            }
            throw new BLException("No se pudo eliminar la facultad", e);
        }
    }

    @Override
    public Facultad findById(int idFacultad) throws BLException {
        try {
            return facultadDAO.findById(idFacultad);
        } catch (SQLException e) {
            throw new BLException("No se pudo recuperar la facultad", e);
        }
    }

    @Override
    public ArrayList<Facultad> findAll() throws BLException {
        try {
            return facultadDAO.findAll();
        } catch (SQLException e) {
            throw new BLException("No se pudieron listar las facultades", e);
        }
    }

    private void validarDatos(Facultad facultad) throws BLException {
        if (facultad == null) {
            throw new BLException("La facultad no puede ser nula");
        }
        validarTexto(facultad.getNombre(), "El nombre de la facultad es obligatorio");
        validarLongitudMaxima(facultad.getNombre(), 120, "El nombre de la facultad");
    }

    // Carreras con nombre, sin repetirse en la lista y sin chocar con carreras ya registradas.
    private void validarCarrerasNuevas(Facultad facultad) throws BLException {
        if (facultad.getCarreras().isEmpty()) {
            throw new BLException("La facultad debe tener al menos una carrera.");
        }
        Set<String> nombres = new HashSet<>();
        try {
            for (Carrera carrera : facultad.getCarreras()) {
                validarTexto(carrera.getNombre(), "El nombre de cada carrera es obligatorio");
                validarLongitudMaxima(carrera.getNombre(), 120, "El nombre de la carrera");
                if (!nombres.add(carrera.getNombre().trim().toLowerCase(Locale.ROOT))) {
                    throw new BLException("La carrera «" + carrera.getNombre() + "» está repetida.");
                }
                if (carreraDAO.obtenerPorNombre(carrera.getNombre()) != null) {
                    throw new BLException("Ya existe una carrera con el nombre «" + carrera.getNombre() + "».");
                }
            }
        } catch (SQLException e) {
            throw new BLException("No se pudieron verificar las carreras de la facultad", e);
        }
    }

    private void validarExiste(int idFacultad) throws BLException {
        if (findById(idFacultad) == null) {
            throw new BLException("La facultad no existe o ya no está disponible");
        }
    }

    private void validarNombreUnico(Facultad facultad) throws BLException {
        try {
            Facultad existente = facultadDAO.obtenerPorNombre(facultad.getNombre());
            if (existente != null && existente.getIdFacultad() != facultad.getIdFacultad()) {
                throw new BLException("Ya existe una facultad con el nombre '" + facultad.getNombre() + "'");
            }
        } catch (SQLException e) {
            throw new BLException("No se pudo verificar la unicidad del nombre de la facultad", e);
        }
    }
}
