using ReUseWeb.DTOs;

namespace ReUseWeb.Servicios;

/// <summary>Facultades, carreras y materiales académicos (listas de los formularios y gestión del administrador).</summary>
public interface IAcademicoService
{
    Task<List<FacultadDTO>> ListarFacultades();
    Task<List<CarreraDTO>> ListarCarreras(int idFacultad);
    Task<List<MaterialAcademicoDTO>> ListarMateriales();

    // C18: facultades y carreras (administrador)
    Task<FacultadDTO?> ObtenerFacultad(int id);
    Task<FacultadDTO> RegistrarFacultad(FacultadDTO facultad);
    Task<FacultadDTO> ActualizarFacultad(FacultadDTO facultad);
    Task EliminarFacultad(int id);
    Task<List<CarreraDTO>> ListarTodasLasCarreras();
    Task<CarreraDTO> RegistrarCarrera(CarreraDTO carrera);
    Task<CarreraDTO> ActualizarCarrera(CarreraDTO carrera);
    Task EliminarCarrera(int id);

    // C02: materiales académicos
    Task<MaterialAcademicoDTO?> ObtenerMaterial(int id);
    Task<MaterialAcademicoDTO> RegistrarMaterial(MaterialAcademicoDTO material);
    Task<MaterialAcademicoDTO> ActualizarMaterial(MaterialAcademicoDTO material);
    Task EliminarMaterial(int id);
}
