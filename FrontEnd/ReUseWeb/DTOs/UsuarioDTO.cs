namespace ReUseWeb.DTOs;

/// <summary>Espejo de pe.edu.pucp.reuse.rest.dto.UsuarioDTO (JSON en camelCase).</summary>
public class UsuarioDTO
{
    public int IdUsuario { get; set; }
    public string? CodigoPUCP { get; set; }
    public string? Nombres { get; set; }
    public string? Apellidos { get; set; }
    public string? CorreoInstitucional { get; set; }
    public string? Contrasena { get; set; }
    public int IdCarrera { get; set; }
    public string? NombreCarrera { get; set; }
    public int IdFacultad { get; set; }
    public string? NombreFacultad { get; set; }
    public bool Verificado { get; set; }
    public string? EstadoCuenta { get; set; }
    /// <summary>L12-04: motivo y fecha de la suspensión (null si no está suspendida).</summary>
    public string? MotivoSuspension { get; set; }
    public string? FechaSuspension { get; set; }
    public decimal ReputacionVendedor { get; set; }
    public decimal ReputacionComprador { get; set; }
    public int ContadorReportes { get; set; }
    public string? FotoPerfil { get; set; }
    public string? FechaRegistro { get; set; }
    public bool Administrador { get; set; }
}
