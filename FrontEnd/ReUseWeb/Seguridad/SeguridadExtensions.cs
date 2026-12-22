using System.Net;
using System.Security.Cryptography;
using Microsoft.AspNetCore.Antiforgery;
using Microsoft.AspNetCore.Authentication.Cookies;
using Microsoft.AspNetCore.Mvc;
using Microsoft.AspNetCore.WebUtilities;
using ReUseWeb.DTOs;
using ReUseWeb.Servicios;
using ReUseWeb.Servicios.Impl;

namespace ReUseWeb.Seguridad;

/// <summary>Autenticación con cookie y endpoints de login/logout (patrón de la sesión de clase).</summary>
public static class SeguridadExtensions
{
    /// <summary>
    /// Cookie temporal con el nonce del ingreso con Google: el ID token que vuelve de Google debe traer
    /// este mismo valor, así se sabe que lo pidió este navegador (y no es un token reenviado por otro sitio).
    /// </summary>
    public const string CookieNonceGoogle = "ReUse.GoogleNonce";

    /// <summary>Ruta a la que vuelve Google. Debe estar en los "URI de redireccionamiento autorizados".</summary>
    public const string RutaRetornoGoogle = "/signin-google";

    private const string UrlAutorizacionGoogle = "https://accounts.google.com/o/oauth2/v2/auth";

    /// <summary>
    /// True si appsettings.json tiene Google:ClientId. No hace falta Client Secret: el ID token lo entrega
    /// Google directamente al navegador y el backend Java lo valida con las claves públicas de Google.
    /// </summary>
    public static bool GoogleConfigurado(IConfiguration configuracion) =>
        !string.IsNullOrWhiteSpace(configuracion["Google:ClientId"]);

    public static void AddSeguridad(this IServiceCollection services, IConfiguration configuracion)
    {
        services.AddAuthentication(CookieAuthenticationDefaults.AuthenticationScheme)
            .AddCookie(opciones =>
            {
                opciones.LoginPath = "/login";
                opciones.AccessDeniedPath = "/";
                opciones.ExpireTimeSpan = TimeSpan.FromHours(8);
            });

        services.AddAuthorization();
        services.AddCascadingAuthenticationState();
        services.AddHttpContextAccessor();
        services.AddMemoryCache();
        services.AddSingleton<RegistrosGooglePendientes>();
        services.AddScoped<ISesionService, SesionServiceImpl>();
    }

    public static void MapSesionEndpoints(this IEndpointRouteBuilder app)
    {
        app.MapPost("/cuenta/login", IniciarSesion);
        app.MapPost("/cuenta/logout", CerrarSesion);
        app.MapPost("/cuenta/google", IrAGoogle);
        app.MapGet(RutaRetornoGoogle, PaginaRetornoGoogle);
        app.MapPost("/cuenta/google/continuar", ContinuarConGoogle);
        app.MapGet("/cuenta/google/entrar", EntrarTrasRegistroGoogle);
        app.MapGet("/cuenta/refrescar", RefrescarSesion).RequireAuthorization();
        app.MapGet(VerificadorCuenta.RutaCierre, CerrarSesionSuspendida).RequireAuthorization();
    }

    /// <summary>
    /// C19: después de editar el perfil, vuelve a emitir la cookie (el nombre que se muestra sale de sus claims)
    /// y regresa a la página indicada. Solo se aceptan rutas locales.
    /// </summary>
    private static async Task<IResult> RefrescarSesion(HttpContext context, ISesionService sesionService,
        [FromQuery] string? volver)
    {
        await sesionService.RefrescarSesion(context);
        bool rutaLocal = !string.IsNullOrEmpty(volver) && volver.StartsWith('/')
                         && !volver.StartsWith("//") && !volver.StartsWith("/\\");
        return Results.Redirect(rutaLocal ? volver! : "/");
    }

    /// <summary>L12-04: con suspendida = true, /login agrega el correo de soporte (Soporte:Correo).</summary>
    /// <summary>
    /// L12-04: si la cuenta se suspendió con la sesión abierta, PaginaBase lleva aquí: se cierra la
    /// sesión y /login muestra el motivo y el correo de soporte.
    /// </summary>
    private static async Task<IResult> CerrarSesionSuspendida(HttpContext context, ISesionService sesionService,
        IUsuarioService usuarioService)
    {
        string mensaje = "Tu cuenta está suspendida.";
        try
        {
            UsuarioDTO? usuario = await usuarioService.Obtener(context.User.IdUsuario());
            if (usuario?.EstadoCuenta != "SUSPENDIDA")
            {
                return Results.Redirect("/");
            }
            mensaje = VerificadorCuenta.Mensaje(usuario.MotivoSuspension);
        }
        catch (ServicioException)
        {
            // Sin backend se cierra la sesión igual, con el mensaje general.
        }
        await sesionService.CerrarSesion(context);
        return Results.Redirect(RutaError(mensaje, suspendida: true));
    }

    public static string RutaError(string mensaje, bool suspendida = false) =>
        $"/login?error={Uri.EscapeDataString(mensaje)}" + (suspendida ? "&suspendida=true" : "");

    private static async Task<IResult> IniciarSesion(HttpContext context, ISesionService sesionService,
        [FromForm] string correo, [FromForm] string contrasena)
    {
        string destino = await sesionService.IniciarSesion(context, correo, contrasena);
        return Results.Redirect(destino);
    }

    private static async Task<IResult> CerrarSesion(HttpContext context, ISesionService sesionService)
    {
        await sesionService.CerrarSesion(context);
        return Results.Redirect("/login");
    }

    /// <summary>
    /// Botón "Continuar con Google": lleva a la pantalla de Google para elegir la cuenta.
    /// Se pide directamente el ID token (OpenID Connect, response_type=id_token), que solo necesita el
    /// Client ID público; por eso funciona en cualquier laptop que clone el repositorio sin configurar nada.
    /// </summary>
    private static IResult IrAGoogle(HttpContext context, IConfiguration configuracion, ILoggerFactory logs)
    {
        if (!GoogleConfigurado(configuracion))
        {
            // El detalle de configuración va al log del servidor, no a la pantalla.
            logs.CreateLogger("ReUseWeb.Seguridad").LogWarning(
                "Ingreso con Google sin configurar: falta Google:ClientId en appsettings.json (ver FrontEnd/README.md).");
            return Results.Redirect(RutaError(
                "El ingreso con Google no está disponible por ahora. Usa tu correo y contraseña."));
        }

        string nonce = Convert.ToHexString(RandomNumberGenerator.GetBytes(32));
        context.Response.Cookies.Append(CookieNonceGoogle, nonce, new CookieOptions
        {
            HttpOnly = true,
            Secure = context.Request.IsHttps,
            SameSite = SameSiteMode.Lax, // Google vuelve con una redirección GET: la cookie sí llega
            MaxAge = TimeSpan.FromMinutes(10)
        });

        string url = QueryHelpers.AddQueryString(UrlAutorizacionGoogle, new Dictionary<string, string?>
        {
            ["client_id"] = configuracion["Google:ClientId"]!.Trim(),
            ["redirect_uri"] = $"{context.Request.Scheme}://{context.Request.Host}{RutaRetornoGoogle}",
            ["response_type"] = "id_token",
            ["scope"] = "openid email profile",
            ["nonce"] = nonce,
            ["state"] = nonce,
            // hd: Google muestra primero las cuentas @pucp.edu.pe. Es solo una sugerencia;
            // la regla del dominio la hace cumplir el backend al validar el token.
            ["hd"] = "pucp.edu.pe",
            ["prompt"] = "select_account"
        });
        return Results.Redirect(url);
    }

    /// <summary>
    /// Vuelta de Google. El ID token llega en el fragmento de la URL (#id_token=...), que el navegador no
    /// envía al servidor: esta página mínima lo lee con JavaScript, lo borra de la barra de direcciones y
    /// lo envía con un POST (con token antiforgery) a /cuenta/google/continuar.
    /// </summary>
    private static IResult PaginaRetornoGoogle(HttpContext context, IAntiforgery antiforgery)
    {
        AntiforgeryTokenSet tokens = antiforgery.GetAndStoreTokens(context);
        string campo = WebUtility.HtmlEncode(tokens.FormFieldName);
        string valor = WebUtility.HtmlEncode(tokens.RequestToken ?? "");
        string html = $$"""
            <!DOCTYPE html>
            <html lang="es">
            <head>
                <meta charset="utf-8" />
                <meta name="referrer" content="no-referrer" />
                <title>Ingresando con Google · ReUse</title>
            </head>
            <body style="font-family: system-ui, sans-serif; text-align: center; padding-top: 4rem; color: #444;">
                <p>Ingresando con Google…</p>
                <form id="retorno" method="post" action="/cuenta/google/continuar">
                    <input type="hidden" name="{{campo}}" value="{{valor}}" />
                    <input type="hidden" name="id_token" />
                    <input type="hidden" name="state" />
                    <input type="hidden" name="error" />
                </form>
                <noscript>Activa JavaScript en tu navegador para ingresar con Google.</noscript>
                <script>
                    (function () {
                        var datos = new URLSearchParams(window.location.hash.substring(1));
                        history.replaceState(null, "", window.location.pathname);
                        var form = document.getElementById("retorno");
                        ["id_token", "state", "error"].forEach(function (nombre) {
                            form.elements[nombre].value = datos.get(nombre) || "";
                        });
                        if (!datos.get("id_token") && !datos.get("error")) {
                            form.elements["error"].value = "sin_respuesta";
                        }
                        form.submit();
                    })();
                </script>
            </body>
            </html>
            """;
        context.Response.Headers.CacheControl = "no-store";
        return Results.Content(html, "text/html; charset=utf-8");
    }

    private static async Task<IResult> ContinuarConGoogle(HttpContext context, ISesionService sesionService,
        [FromForm(Name = "id_token")] string? idToken, [FromForm] string? state, [FromForm] string? error) =>
        Results.Redirect(await sesionService.ContinuarConGoogle(context, idToken, state, error));

    private static async Task<IResult> EntrarTrasRegistroGoogle(HttpContext context, ISesionService sesionService,
        [FromQuery] string? t) =>
        Results.Redirect(await sesionService.EntrarTrasRegistroGoogle(context, t ?? ""));
}
