package pe.edu.pucp.reuse.rest.dto;

import java.util.ArrayList;
import java.util.List;

public class MaterialAcademicoDTO {
    private int idMaterial;
    private String titulo;
    // P-02: anuncios activos del material (solo lectura).
    private int cantidadAnuncios;
    private int idCategoria;
    private String nombreCategoria;
    // Carreras relacionadas (N:M); al registrar o modificar basta con idCarrera.
    private List<CarreraDTO> carreras = new ArrayList<>();

    public MaterialAcademicoDTO() {
    }

    public int getIdMaterial() {
        return idMaterial;
    }

    public void setIdMaterial(int idMaterial) {
        this.idMaterial = idMaterial;
    }

    public int getCantidadAnuncios() {
        return cantidadAnuncios;
    }

    public void setCantidadAnuncios(int cantidadAnuncios) {
        this.cantidadAnuncios = cantidadAnuncios;
    }

    public String getTitulo() {
        return titulo;
    }

    public void setTitulo(String titulo) {
        this.titulo = titulo;
    }

    public int getIdCategoria() {
        return idCategoria;
    }

    public void setIdCategoria(int idCategoria) {
        this.idCategoria = idCategoria;
    }

    public String getNombreCategoria() {
        return nombreCategoria;
    }

    public void setNombreCategoria(String nombreCategoria) {
        this.nombreCategoria = nombreCategoria;
    }

    public List<CarreraDTO> getCarreras() {
        return carreras;
    }

    public void setCarreras(List<CarreraDTO> carreras) {
        this.carreras = carreras;
    }
}
