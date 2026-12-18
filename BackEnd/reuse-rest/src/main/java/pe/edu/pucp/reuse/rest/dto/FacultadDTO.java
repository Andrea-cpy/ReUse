package pe.edu.pucp.reuse.rest.dto;

import java.util.ArrayList;
import java.util.List;

public class FacultadDTO {
    private int idFacultad;
    private String nombre;
    // Al registrar una facultad llegan sus carreras (al menos una); GET /facultades/{id} las devuelve.
    private List<CarreraDTO> carreras = new ArrayList<>();

    public FacultadDTO() {
    }

    public int getIdFacultad() {
        return idFacultad;
    }

    public void setIdFacultad(int idFacultad) {
        this.idFacultad = idFacultad;
    }

    public String getNombre() {
        return nombre;
    }

    public void setNombre(String nombre) {
        this.nombre = nombre;
    }

    public List<CarreraDTO> getCarreras() {
        return carreras;
    }

    public void setCarreras(List<CarreraDTO> carreras) {
        this.carreras = carreras;
    }
}
