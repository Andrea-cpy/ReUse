namespace ReUseWeb.DTOs;

/// <summary>
/// L12-02: espejo de pe.edu.pucp.reuse.rest.dto.CambioCitaDTO. Reprogramar usa punto, fecha y hora
/// (motivo opcional); cancelar la cita usa solo el motivo (obligatorio).
/// </summary>
public class CambioCitaDTO
{
    public int IdPuntoEntrega { get; set; }
    public string? FechaHora { get; set; }
    public string? Motivo { get; set; }
}
