namespace ReUseWeb.DTOs;

/// <summary>Espejo de pe.edu.pucp.reuse.rest.dto.FacultadDTO (JSON en camelCase).</summary>
public class FacultadDTO
{
    public int IdFacultad { get; set; }
    public string? Nombre { get; set; }
    /// <summary>Al registrar una facultad, sus carreras (al menos una).</summary>
    public List<CarreraDTO> Carreras { get; set; } = [];
}
