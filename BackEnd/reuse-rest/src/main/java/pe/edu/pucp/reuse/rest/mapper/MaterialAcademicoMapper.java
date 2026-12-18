package pe.edu.pucp.reuse.rest.mapper;

import java.util.ArrayList;
import java.util.List;

import pe.edu.pucp.reuse.modelo.academico.Carrera;
import pe.edu.pucp.reuse.modelo.catalogo.CategoriaMaterial;
import pe.edu.pucp.reuse.modelo.catalogo.MaterialAcademico;
import pe.edu.pucp.reuse.rest.dto.CarreraDTO;
import pe.edu.pucp.reuse.rest.dto.MaterialAcademicoDTO;

/** Materiales con su categoria y sus carreras (C02). */
public final class MaterialAcademicoMapper {
    private MaterialAcademicoMapper() {
    }

    public static MaterialAcademicoDTO toDTO(MaterialAcademico material) {
        MaterialAcademicoDTO dto = new MaterialAcademicoDTO();
        dto.setIdMaterial(material.getIdMaterial());
        dto.setTitulo(material.getTitulo());
        dto.setCantidadAnuncios(material.getCantidadAnuncios());
        if (material.getCategoria() != null) {
            dto.setIdCategoria(material.getCategoria().getIdCategoria());
            dto.setNombreCategoria(material.getCategoria().getNombre());
        }
        dto.setCarreras(AcademicoMapper.carrerasToDTOs(material.getCarreras()));
        return dto;
    }

    public static List<MaterialAcademicoDTO> toDTOs(List<MaterialAcademico> materiales) {
        List<MaterialAcademicoDTO> dtos = new ArrayList<>();
        for (MaterialAcademico material : materiales) {
            dtos.add(toDTO(material));
        }
        return dtos;
    }

    /** El material con la categoria indicada en el DTO. */
    public static MaterialAcademico toModelo(MaterialAcademicoDTO dto) {
        CategoriaMaterial categoria = new CategoriaMaterial();
        categoria.setIdCategoria(dto.getIdCategoria());
        return toModelo(dto, categoria);
    }

    /** El material dentro de una categoria que todavia no tiene id (registro de una categoria nueva). */
    public static MaterialAcademico toModelo(MaterialAcademicoDTO dto, CategoriaMaterial categoria) {
        MaterialAcademico material = new MaterialAcademico();
        material.setIdMaterial(dto.getIdMaterial());
        material.setTitulo(dto.getTitulo() == null ? null : dto.getTitulo().trim());
        material.setCategoria(categoria);
        if (dto.getCarreras() != null) {
            for (CarreraDTO carreraDTO : dto.getCarreras()) {
                Carrera carrera = new Carrera();
                carrera.setIdCarrera(carreraDTO.getIdCarrera());
                material.agregarCarrera(carrera);
            }
        }
        return material;
    }
}
