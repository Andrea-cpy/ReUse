namespace ReUseWeb.Components.Shared;

/// <summary>
/// L12-03: estado de un ModalConfirmacion que se reutiliza para varias acciones de una misma página.
/// Uso: confirmacion.Pedir("Rechazar oferta", $"¿Rechazar la oferta de {nombre}?…", "Rechazar", () => Rechazar(o));
/// y en el markup: &lt;ModalConfirmacion @bind-Visible="confirmacion.Visible" Titulo="@confirmacion.Titulo" … OnConfirmar="confirmacion.Ejecutar" /&gt;
/// </summary>
public class Confirmacion
{
    public bool Visible { get; set; }
    public string Titulo { get; private set; } = "Confirmar";
    public string Mensaje { get; private set; } = "";
    public string TextoConfirmar { get; private set; } = "Confirmar";
    /// <summary>btn-danger para las acciones destructivas o que afectan a otra persona.</summary>
    public string ClaseBoton { get; private set; } = "btn-danger";
    private Func<Task>? accion;

    public void Pedir(string titulo, string mensaje, string textoConfirmar, Func<Task> alConfirmar, bool destructiva = true)
    {
        Titulo = titulo;
        Mensaje = mensaje;
        TextoConfirmar = textoConfirmar;
        ClaseBoton = destructiva ? "btn-danger" : "btn-primary";
        accion = alConfirmar;
        Visible = true;
    }

    public async Task Ejecutar()
    {
        Func<Task>? pendiente = accion;
        accion = null;
        if (pendiente is not null)
        {
            await pendiente();
        }
    }
}
