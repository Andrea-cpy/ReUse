namespace ReUseWeb.DTOs;

/// <summary>Cuerpo de error que devuelve el backend: {"error": "...", "idSolicitud": "..."}.</summary>
public class ErrorDTO
{
    public string? Error { get; set; }
    public string? IdSolicitud { get; set; }
    /// <summary>L12-04: código opcional para distinguir casos (por ejemplo CUENTA_SUSPENDIDA). No se muestra.</summary>
    public string? Codigo { get; set; }
}
