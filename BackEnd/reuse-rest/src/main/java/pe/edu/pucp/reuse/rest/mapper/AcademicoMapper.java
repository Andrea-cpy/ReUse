package pe.edu.pucp.reuse.rest.mapper;

import java.util.ArrayList;
import java.util.List;

import pe.edu.pucp.reuse.modelo.academico.Carrera;
import pe.edu.pucp.reuse.modelo.academico.Facultad;
import pe.edu.pucp.reuse.rest.dto.CarreraDTO;
import pe.edu.pucp.reuse.rest.dto.FacultadDTO;

/** Facultades y carreras: combos del registro y del perfil, y gestion del administrador (C18). */
public final class AcademicoMapper {
    private AcademicoMapper() {
    }

    public static FacultadDTO toDTO(Facultad facultad) {
        FacultadDTO dto = new FacultadDTO();
        dto.setIdFacultad(facultad.getIdFacultad());
        dto.setNombre(facultad.getNombre());
        return dto;
    }

    public static List<FacultadDTO> facultadesToDTOs(List<Facultad> facultades) {
        List<FacultadDTO> dtos = new ArrayList<>();
        for (Facultad facultad : facultades) {
            dtos.add(toDTO(facultad));
        }
        return dtos;
    }

    public static CarreraDTO toDTO(Carrera carrera) {
        CarreraDTO dto = new CarreraDTO();
        dto.setIdCarrera(carrera.getIdCarrera());
        dto.setNombre(carrera.getNombre());
        if (carrera.getFacultad() != null) {
            dto.setIdFacultad(carrera.getFacultad().getIdFacultad());
            dto.setNombreFacultad(carrera.getFacultad().getNombre());
        }
        return dto;
    }

    public static List<CarreraDTO> carrerasToDTOs(List<Carrera> carreras) {
        List<CarreraDTO> dtos = new ArrayList<>();
        for (Carrera carrera : carreras) {
            dtos.add(toDTO(carrera));
        }
        return dtos;
    }

    /** Facultad con las carreras que llegan en el DTO (registro de una facultad nueva). */
    public static Facultad toModelo(FacultadDTO dto) {
        Facultad facultad = new Facultad();
        facultad.setIdFacultad(dto.getIdFacultad());
        facultad.setNombre(recortar(dto.getNombre()));
        if (dto.getCarreras() != null) {
            for (CarreraDTO carreraDTO : dto.getCarreras()) {
                Carrera carrera = new Carrera();
                carrera.setNombre(recortar(carreraDTO.getNombre()));
                facultad.agregarCarrera(carrera);
            }
        }
        return facultad;
    }

    public static Carrera toModelo(CarreraDTO dto) {
        Carrera carrera = new Carrera();
        carrera.setIdCarrera(dto.getIdCarrera());
        carrera.setNombre(recortar(dto.getNombre()));
        Facultad facultad = new Facultad();
        facultad.setIdFacultad(dto.getIdFacultad());
        carrera.setFacultad(facultad);
        return carrera;
    }

    private static String recortar(String texto) {
        return texto == null ? null : texto.trim();
    }
}
