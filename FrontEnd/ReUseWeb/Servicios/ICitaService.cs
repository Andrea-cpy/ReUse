using ReUseWeb.DTOs;

namespace ReUseWeb.Servicios;

/// <summary>RF-03: proponer y renegociar la cita de entrega.</summary>
public interface ICitaService
{
    Task<CitaEntregaDTO> Proponer(CitaEntregaDTO cita);
    Task<CitaEntregaDTO> Renegociar(CitaEntregaDTO cita);
    Task Retirar(int idCita);
    /// <summary>L12-02: nuevo punto, fecha y hora (motivo opcional). La cita vuelve a quedar propuesta.</summary>
    Task<CitaEntregaDTO> Reprogramar(int idCita, int idUsuario, CambioCitaDTO cambio);
    /// <summary>L12-02: cancela solo la cita (motivo obligatorio); la transacción sigue en negociación.</summary>
    Task<CitaEntregaDTO> CancelarCita(int idCita, int idUsuario, string motivo);
}
