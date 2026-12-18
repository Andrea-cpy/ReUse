using ReUseWeb.Seguridad;
using ReUseWeb.Servicios.Rest;
using ReUseWeb.Utiles;

namespace ReUseWeb.Servicios;

/// <summary>
/// F-01: GET /reportes-pdf/{reporte}?filtros… pide el PDF al war reuse-reportes (Reportes:BaseUrl) y lo
/// devuelve al navegador. Así, en EC2 solo se publica ReUseWeb (el puerto de GlassFish puede quedar cerrado),
/// solo un ADMINISTRADOR con sesión puede generarlo y su id sale de la cookie, no de la URL.
/// </summary>
public static class ReportesEndpoints
{
    public const string Ruta = "/reportes-pdf";
    private static readonly HashSet<string> Reportes = ["incidentes", "transacciones", "usuarios"];
    private static readonly HashSet<string> Filtros = ["tipo", "estado", "desde", "hasta", "facultad"];

    public static void MapReportes(this IEndpointRouteBuilder app)
    {
        app.MapGet(Ruta + "/{reporte}", Generar)
            .RequireAuthorization(politica => politica.RequireRole(Roles.Administrador));
    }

    private static async Task<IResult> Generar(string reporte, HttpContext context, IConfiguration configuracion,
        ILoggerFactory logs)
    {
        if (!Reportes.Contains(reporte))
        {
            return Results.NotFound();
        }
        IEnumerable<string> parametros = context.Request.Query
            .Where(q => Filtros.Contains(q.Key) && !string.IsNullOrWhiteSpace(q.Value))
            .Select(q => $"{q.Key}={Uri.EscapeDataString(q.Value.ToString())}")
            .Append($"administrador={context.User.IdUsuario()}");
        string url = $"{configuracion["Reportes:BaseUrl"]!.TrimEnd('/')}/{reporte}?{string.Join('&', parametros)}";
        try
        {
            (byte[] Contenido, string Tipo)? pdf = await HttpUtils.DoGetBytes(url);
            if (pdf is null || pdf.Value.Tipo != "application/pdf")
            {
                return Volver("No se pudo generar el reporte. Revisa los filtros e inténtalo de nuevo.");
            }
            context.Response.Headers.ContentDisposition =
                $"inline; filename=\"reporte-{reporte}-{HoraPeru.Hoy():yyyyMMdd}.pdf\"";
            return Results.File(pdf.Value.Contenido, "application/pdf");
        }
        catch (ServicioException ex)
        {
            logs.CreateLogger("ReUseWeb.Reportes").LogWarning(ex, "No se pudo generar el reporte {Reporte}", reporte);
            return Volver("No se pudo generar el reporte. Revisa los filtros e inténtalo de nuevo en unos minutos.");
        }
    }

    private static IResult Volver(string mensaje) =>
        Results.Redirect($"/admin/reportes?error={Uri.EscapeDataString(mensaje)}");
}
