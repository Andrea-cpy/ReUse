using ReUseWeb.DTOs;

namespace ReUseWeb.Servicios;

/// <summary>RF-15 historial, RF-11 confirmación de entrega y RF-03 confirmación de cita.</summary>
public interface ITransaccionService
{
    Task<List<TransaccionDTO>> ListarPorUsuario(int idUsuario);
    Task<TransaccionDTO?> Obtener(int id);
    Task<CitaEntregaDTO?> ObtenerCita(int idTransaccion);
    /// <summary>C05: registra la confirmación de la cita de quien confirma (comprador o vendedor).</summary>
    Task<TransaccionDTO> ConfirmarCita(int id, int idUsuario);
    Task<TransaccionDTO> ConfirmarEntrega(int id, int idUsuario);
    /// <summary>Solo el comprador o el vendedor (idUsuario de la sesión) pueden cancelar.</summary>
    Task<TransaccionDTO> Cancelar(int id, int idUsuario);
}
