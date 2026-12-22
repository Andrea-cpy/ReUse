using System.Buffers.Text;
using System.Security.Claims;
using System.Text.Json;
using Microsoft.AspNetCore.Authentication;
using Microsoft.AspNetCore.Authentication.Cookies;
using ReUseWeb.DTOs;
using ReUseWeb.Seguridad;
using ReUseWeb.Servicios.Rest;

namespace ReUseWeb.Servicios.Impl;

public class SesionServiceImpl : ISesionService
{
    // Une el ticket de /registro/google con el navegador que inició el ingreso con Google.
    private const string CookieRegistroGoogle = "ReUse.RegistroGoogle";

    private readonly string urlAuth;
    private readonly string urlUsuarios;
    private readonly RegistrosGooglePendientes pendientes;
    private readonly ILogger<SesionServiceImpl> logger;

    public SesionServiceImpl(IConfiguration configuracion, RegistrosGooglePendientes pendientes,
        ILogger<SesionServiceImpl> logger)
    {
        urlAuth = $"{configuracion["RestApi:BaseUrl"]!.TrimEnd('/')}/auth";
        urlUsuarios = $"{configuracion["RestApi:BaseUrl"]!.TrimEnd('/')}/usuarios";
        this.pendientes = pendientes;
        this.logger = logger;
    }

    public async Task<string> IniciarSesion(HttpContext context, string correo, string contrasena)
    {
        UsuarioDTO usuario;
        try
        {
            // POST /auth/login: el backend compara el hash BCrypt y valida que la cuenta esté ACTIVA
            usuario = await HttpUtils.DoPost<CredencialesDTO, UsuarioDTO>($"{urlAuth}/login",
                new CredencialesDTO { Correo = correo.Trim(), Contrasena = contrasena });
        }
        catch (ServicioException ex)
        {
            return SeguridadExtensions.RutaError(ex.Message, ex.Codigo == ServicioException.CuentaSuspendida);
        }
        return await CrearSesion(context, usuario);
    }

    public async Task<string> ContinuarConGoogle(HttpContext context, string? idToken, string? state, string? error)
    {
        string? nonce = context.Request.Cookies[SeguridadExtensions.CookieNonceGoogle];
        context.Response.Cookies.Delete(SeguridadExtensions.CookieNonceGoogle);

        if (error == "access_denied")
        {
            return SeguridadExtensions.RutaError("Cancelaste el ingreso con Google.");
        }
        string? motivo =
            !string.IsNullOrEmpty(error) ? $"Google respondió con error '{error}'"
            : string.IsNullOrEmpty(nonce) ? "la cookie del nonce no llegó (expiró o el navegador la bloqueó)"
            : state != nonce ? "el parámetro state no coincide con la cookie"
            : string.IsNullOrEmpty(idToken) ? "Google no devolvió el ID token"
            : NonceDelToken(idToken) != nonce ? "el nonce del ID token no coincide con la cookie"
            : null;
        if (motivo is not null)
        {
            logger.LogWarning("Ingreso con Google rechazado: {Motivo}.", motivo);
            return SeguridadExtensions.RutaError("No se pudo completar el ingreso con Google. Vuelve a intentarlo.");
        }
        return await IngresarConGoogle(context, idToken!);
    }

    /// <summary>
    /// Lee el claim "nonce" del ID token sin validarlo: la firma, el Client ID y el vencimiento los valida
    /// el backend Java. Aquí solo se comprueba que el token se pidió desde este navegador.
    /// </summary>
    private static string? NonceDelToken(string idToken)
    {
        string[] partes = idToken.Split('.');
        if (partes.Length != 3)
        {
            return null;
        }
        try
        {
            using JsonDocument payload = JsonDocument.Parse(Base64Url.DecodeFromChars(partes[1]));
            return payload.RootElement.TryGetProperty("nonce", out JsonElement nonce)
                   && nonce.ValueKind == JsonValueKind.String ? nonce.GetString() : null;
        }
        catch (Exception ex) when (ex is FormatException or JsonException)
        {
            return null;
        }
    }

    public async Task<string> EntrarTrasRegistroGoogle(HttpContext context, string ticket)
    {
        RegistroGooglePendiente? pendiente = pendientes.Obtener(ticket);
        bool mismoNavegador = context.Request.Cookies[CookieRegistroGoogle] == ticket;
        context.Response.Cookies.Delete(CookieRegistroGoogle);
        if (pendiente is null || !mismoNavegador)
        {
            return SeguridadExtensions.RutaError("Tu cuenta fue creada, pero la sesión con Google expiró. Vuelve a ingresar con Google.");
        }
        pendientes.Quitar(ticket);
        return await IngresarConGoogle(context, pendiente.IdToken);
    }

    public async Task CerrarSesion(HttpContext context)
    {
        await context.SignOutAsync(CookieAuthenticationDefaults.AuthenticationScheme);
    }

    /// <summary>POST /auth/google: el backend valida el token (firma, Client ID, dominio pucp.edu.pe).</summary>
    private async Task<string> IngresarConGoogle(HttpContext context, string idToken)
    {
        IngresoGoogleDTO ingreso;
        try
        {
            ingreso = await HttpUtils.DoPost<GoogleTokenDTO, IngresoGoogleDTO>($"{urlAuth}/google",
                new GoogleTokenDTO { IdToken = idToken });
        }
        catch (ServicioException ex)
        {
            return SeguridadExtensions.RutaError(ex.Message, ex.Codigo == ServicioException.CuentaSuspendida);
        }

        if (ingreso.Registrado && ingreso.Usuario is not null)
        {
            return await CrearSesion(context, ingreso.Usuario);
        }

        // Primera vez con Google: se guarda el token en el servidor y se piden los datos que faltan.
        string ticket = pendientes.Crear(idToken, ingreso.Usuario ?? new UsuarioDTO());
        context.Response.Cookies.Append(CookieRegistroGoogle, ticket, new CookieOptions
        {
            HttpOnly = true,
            Secure = context.Request.IsHttps,
            SameSite = SameSiteMode.Lax,
            MaxAge = TimeSpan.FromMinutes(15)
        });
        return $"/registro/google?t={ticket}";
    }

    /// <summary>
    /// C19: vuelve a emitir la cookie con los datos actuales del usuario (GET /usuarios/{id}), conservando
    /// su rol. Se llama desde un endpoint HTTP porque SignInAsync no funciona dentro del circuito de Blazor.
    /// </summary>
    public async Task RefrescarSesion(HttpContext context)
    {
        int idUsuario = context.User.IdUsuario();
        if (idUsuario <= 0)
        {
            return;
        }
        UsuarioDTO? usuario;
        try
        {
            usuario = await HttpUtils.DoGetOpcional<UsuarioDTO>($"{urlUsuarios}/{idUsuario}");
        }
        catch (ServicioException ex)
        {
            // Si no se puede leer, se conserva la sesión actual: solo el nombre mostrado queda desactualizado.
            logger.LogWarning("No se pudo refrescar la sesión del usuario {Id}: {Mensaje}", idUsuario, ex.Message);
            return;
        }
        if (usuario is null)
        {
            return;
        }
        usuario.Administrador = context.User.EsAdministrador();
        await CrearSesion(context, usuario);
    }

    private static async Task<string> CrearSesion(HttpContext context, UsuarioDTO usuario)
    {
        string rol = usuario.Administrador ? Roles.Administrador : Roles.Estudiante;
        string nombre = $"{usuario.Nombres} {usuario.Apellidos}".Trim();
        List<Claim> claims =
        [
            new Claim(ClaimTypes.NameIdentifier, usuario.IdUsuario.ToString()),
            new Claim(ClaimTypes.Name, nombre),
            new Claim(ClaimTypes.Email, usuario.CorreoInstitucional ?? ""),
            new Claim(ClaimTypes.Role, rol),
            new Claim(UsuarioClaims.Codigo, usuario.CodigoPUCP ?? ""),
            new Claim(UsuarioClaims.Carrera, usuario.NombreCarrera ?? "")
        ];
        ClaimsIdentity identidad = new(claims, CookieAuthenticationDefaults.AuthenticationScheme);
        await context.SignInAsync(CookieAuthenticationDefaults.AuthenticationScheme, new ClaimsPrincipal(identidad));
        return usuario.Administrador ? "/admin" : "/";
    }
}
