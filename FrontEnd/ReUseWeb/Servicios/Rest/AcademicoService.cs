using ReUseWeb.DTOs;

namespace ReUseWeb.Servicios.Rest;

/// <summary>Cliente REST de /facultades, /carreras y /materiales — Facultades, carreras y materiales académicos.</summary>
public class AcademicoService : IAcademicoService
{
    private string BaseUrl { get; }

    public AcademicoService(IConfiguration configuracion)
    {
        BaseUrl = $"{configuracion["RestApi:BaseUrl"]!.TrimEnd('/')}";
    }

    public Task<List<FacultadDTO>> ListarFacultades() => HttpUtils.DoGet<List<FacultadDTO>>($"{BaseUrl}/facultades");

    public Task<List<CarreraDTO>> ListarCarreras(int idFacultad) => HttpUtils.DoGet<List<CarreraDTO>>($"{BaseUrl}/facultades/{idFacultad}/carreras");

    public Task<List<MaterialAcademicoDTO>> ListarMateriales() => HttpUtils.DoGet<List<MaterialAcademicoDTO>>($"{BaseUrl}/materiales");

    public Task<FacultadDTO?> ObtenerFacultad(int id) => HttpUtils.DoGetOpcional<FacultadDTO>($"{BaseUrl}/facultades/{id}");

    public Task<FacultadDTO> RegistrarFacultad(FacultadDTO facultad) => HttpUtils.DoPost<FacultadDTO, FacultadDTO>($"{BaseUrl}/facultades", facultad);

    public Task<FacultadDTO> ActualizarFacultad(FacultadDTO facultad) => HttpUtils.DoPut<FacultadDTO, FacultadDTO>($"{BaseUrl}/facultades/{facultad.IdFacultad}", facultad);

    public Task EliminarFacultad(int id) => HttpUtils.DoDelete($"{BaseUrl}/facultades/{id}");

    public Task<List<CarreraDTO>> ListarTodasLasCarreras() => HttpUtils.DoGet<List<CarreraDTO>>($"{BaseUrl}/carreras");

    public Task<CarreraDTO> RegistrarCarrera(CarreraDTO carrera) => HttpUtils.DoPost<CarreraDTO, CarreraDTO>($"{BaseUrl}/carreras", carrera);

    public Task<CarreraDTO> ActualizarCarrera(CarreraDTO carrera) => HttpUtils.DoPut<CarreraDTO, CarreraDTO>($"{BaseUrl}/carreras/{carrera.IdCarrera}", carrera);

    public Task EliminarCarrera(int id) => HttpUtils.DoDelete($"{BaseUrl}/carreras/{id}");

    public Task<MaterialAcademicoDTO?> ObtenerMaterial(int id) => HttpUtils.DoGetOpcional<MaterialAcademicoDTO>($"{BaseUrl}/materiales/{id}");

    public Task<MaterialAcademicoDTO> RegistrarMaterial(MaterialAcademicoDTO material) => HttpUtils.DoPost<MaterialAcademicoDTO, MaterialAcademicoDTO>($"{BaseUrl}/materiales", material);

    public Task<MaterialAcademicoDTO> ActualizarMaterial(MaterialAcademicoDTO material) => HttpUtils.DoPut<MaterialAcademicoDTO, MaterialAcademicoDTO>($"{BaseUrl}/materiales/{material.IdMaterial}", material);

    public Task EliminarMaterial(int id) => HttpUtils.DoDelete($"{BaseUrl}/materiales/{id}");
}
