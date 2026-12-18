using Microsoft.AspNetCore.Components;
using Microsoft.AspNetCore.Components.Authorization;
using ReUseWeb.Seguridad;
using ReUseWeb.Servicios;

namespace ReUseWeb.Components;

/// <summary>
/// Base de las páginas que consumen los servicios web: da el usuario de la sesión
/// y un manejo común de errores (el mensaje de la regla de negocio que devuelve Java).
/// </summary>
public abstract class PaginaBase : ComponentBase
{
    [CascadingParameter]
    protected Task<AuthenticationState>? EstadoAutenticacion { get; set; }

    /// <summary>Mensaje de error que se muestra en la página (null si no hay).</summary>
    protected string? Error { get; set; }

    /// <summary>Mensaje de éxito de la última acción.</summary>
    protected string? Exito { get; set; }

    /// <summary>True mientras se espera la respuesta de una acción (para deshabilitar botones).</summary>
    protected bool Procesando { get; set; }

    private int idUsuario;
    private string nombreUsuario = "";

    protected async Task<int> IdUsuarioAsync()
    {
        await CargarUsuario();
        return idUsuario;
    }

    protected async Task<string> NombreUsuarioAsync()
    {
        await CargarUsuario();
        return nombreUsuario;
    }

    private async Task CargarUsuario()
    {
        if (idUsuario > 0 || EstadoAutenticacion is null) return;
        AuthenticationState estado = await EstadoAutenticacion;
        idUsuario = estado.User.IdUsuario();
        nombreUsuario = estado.User.NombreCompleto();
    }

    [Inject] private VerificadorCuenta VerificadorCuenta { get; set; } = default!;
    [Inject] private NavigationManager Navegacion { get; set; } = default!;

    [Inject] private ILogger<PaginaBase> Log { get; set; } = default!;

    // L12-05: true dentro de una llamada a Ejecutar (y en lo que ella espera). Distingue una llamada anidada
    // (Ejecutar dentro de otra acción, que sí se permite) de un segundo clic o un Enter repetido (que se ignora).
    private static readonly AsyncLocal<bool> dentroDeEjecutar = new();

    /// <summary>
    /// Ejecuta una llamada al backend. Si falla, guarda el mensaje en Error y devuelve false.
    /// L12-05: mientras otra acción está en curso (Procesando), una segunda llamada se ignora y devuelve false.
    /// F-02: cualquier otra falla (red, tiempo de espera, respuesta inesperada) también se muestra en español
    /// sin tumbar el circuito; el detalle queda en el log de ReUseWeb.
    /// </summary>
    protected async Task<bool> Ejecutar(Func<Task> accion, string? mensajeExito = null)
    {
        bool anidada = dentroDeEjecutar.Value;
        if (Procesando && !anidada)
        {
            return false;
        }
        if (!anidada)
        {
            Error = null;
            Exito = null;
            Procesando = true;
        }
        dentroDeEjecutar.Value = true;
        try
        {
            // L12-04: si la cuenta se suspendió con la sesión abierta, se cierra la sesión y se muestra el motivo.
            if (!anidada && await VerificadorCuenta.EstaSuspendida(await IdUsuarioAsync()))
            {
                Navegacion.NavigateTo(VerificadorCuenta.RutaCierre, forceLoad: true);
                return false;
            }
            await accion();
            if (!anidada || mensajeExito is not null)
            {
                Exito = mensajeExito;
            }
            return true;
        }
        catch (ServicioException ex)
        {
            Error = ex.Message;
            return false;
        }
        catch (Exception ex) when (ex is not NavigationException)
        {
            Log.LogError(ex, "Error no controlado en {Pagina}", GetType().Name);
            Error = "Ocurrió un problema inesperado. Inténtalo de nuevo en unos segundos.";
            return false;
        }
        finally
        {
            dentroDeEjecutar.Value = anidada;
            if (!anidada)
            {
                Procesando = false;
            }
        }
    }
}
