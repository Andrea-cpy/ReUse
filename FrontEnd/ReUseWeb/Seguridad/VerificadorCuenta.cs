using ReUseWeb.DTOs;
using ReUseWeb.Servicios;

namespace ReUseWeb.Seguridad;

/// <summary>
/// L12-04: si un administrador suspende la cuenta mientras el usuario tiene la sesión abierta, en su
/// siguiente acción (PaginaBase.Ejecutar) se detecta y se cierra la sesión. Para no consultar al backend
/// en cada clic, el estado se vuelve a leer como máximo cada <see cref="Intervalo"/> por circuito.
/// </summary>
public class VerificadorCuenta
{
    public const string RutaCierre = "/cuenta/suspendida";
    private static readonly TimeSpan Intervalo = TimeSpan.FromSeconds(20);

    private readonly IUsuarioService usuarioService;
    private DateTime ultimaConsulta = DateTime.MinValue;
    private bool suspendida;

    public VerificadorCuenta(IUsuarioService usuarioService)
    {
        this.usuarioService = usuarioService;
    }

    /// <summary>True si la cuenta de la sesión está suspendida. Si el backend no responde, no bloquea.</summary>
    public async Task<bool> EstaSuspendida(int idUsuario)
    {
        if (idUsuario <= 0) return false;
        if (suspendida) return true;
        if (DateTime.UtcNow - ultimaConsulta < Intervalo) return false;
        ultimaConsulta = DateTime.UtcNow;
        try
        {
            UsuarioDTO? usuario = await usuarioService.Obtener(idUsuario);
            suspendida = usuario?.EstadoCuenta == "SUSPENDIDA";
        }
        catch (ServicioException)
        {
            // La acción misma mostrará el error de conexión.
        }
        return suspendida;
    }

    /// <summary>Mismo texto que UsuarioBLImpl.mensajeSuspension en el backend.</summary>
    public static string Mensaje(string? motivo)
    {
        string m = string.IsNullOrWhiteSpace(motivo) ? "no se registró el motivo" : motivo.Trim();
        return $"Tu cuenta está suspendida. Motivo: {(m.EndsWith('.') ? m : m + ".")}";
    }
}
