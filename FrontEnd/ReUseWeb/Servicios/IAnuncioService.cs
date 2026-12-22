using ReUseWeb.DTOs;

namespace ReUseWeb.Servicios;

/// <summary>RF-02: publicar, buscar, editar, archivar y eliminar anuncios.</summary>
public interface IAnuncioService
{
    Task<List<AnuncioDTO>> Buscar(FiltroAnuncios filtro);
    /// <summary>Anuncios del vendedor. Los archivados solo llegan si idUsuario (la sesión) es el vendedor o un administrador.</summary>
    Task<List<AnuncioDTO>> ListarPorVendedor(int idVendedor, int idUsuario);
    /// <summary>Detalle para el usuario de la sesión: null si no existe o está archivado y no es suyo (salvo administrador).</summary>
    Task<AnuncioDTO?> Obtener(int id, int idUsuario);
    Task<AnuncioDTO> Publicar(AnuncioDTO anuncio);
    Task<AnuncioDTO> Actualizar(AnuncioDTO anuncio);
    Task Eliminar(int id);
    Task<AnuncioDTO> Archivar(int id, int idVendedor);
    Task<AnuncioDTO> Republicar(int id, int idVendedor);
    Task<List<OfertaDTO>> ListarOfertas(int idAnuncio);
    /// <summary>RF-14 (administrador): todos los anuncios, en cualquier estado.</summary>
    Task<List<AnuncioDTO>> ListarTodos();
    /// <summary>RF-14: accion = OBSERVAR | HABILITAR | ARCHIVAR.</summary>
    Task<AnuncioDTO> Moderar(int id, string accion);
}
