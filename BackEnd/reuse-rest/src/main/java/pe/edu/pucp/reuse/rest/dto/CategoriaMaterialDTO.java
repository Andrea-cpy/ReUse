package pe.edu.pucp.reuse.rest.dto;

import java.util.ArrayList;
import java.util.List;

public class CategoriaMaterialDTO {
    private int idCategoria;
    private String nombre;
    private String descripcion;
    private boolean activo;
    // C02: al registrar una categoria llega su primer material (al menos uno).
    private List<MaterialAcademicoDTO> materiales = new ArrayList<>();

    public CategoriaMaterialDTO() {
    }

    public int getIdCategoria() {
        return idCategoria;
    }

    public void setIdCategoria(int idCategoria) {
        this.idCategoria = idCategoria;
    }

    public String getNombre() {
        return nombre;
    }

    public void setNombre(String nombre) {
        this.nombre = nombre;
    }

    public String getDescripcion() {
        return descripcion;
    }

    public void setDescripcion(String descripcion) {
        this.descripcion = descripcion;
    }

    public boolean isActivo() {
        return activo;
    }

    public void setActivo(boolean activo) {
        this.activo = activo;
    }

    public List<MaterialAcademicoDTO> getMateriales() {
        return materiales;
    }

    public void setMateriales(List<MaterialAcademicoDTO> materiales) {
        this.materiales = materiales;
    }
}
