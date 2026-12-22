using ReUseWeb.Components;
using ReUseWeb.Seguridad;
using ReUseWeb.Servicios;
using ReUseWeb.Servicios.Rest;

var builder = WebApplication.CreateBuilder(args);

// C1: el backend Java exige una clave compartida en cada petición. Va fuera del repositorio:
// variable de entorno RestApi__Clave (la misma que REUSE_API_CLAVE en GlassFish). Ver FrontEnd/README.md.
string? claveServicio = builder.Configuration["RestApi:Clave"];
if (string.IsNullOrWhiteSpace(claveServicio) || claveServicio.Trim().Length < 32)
{
    throw new InvalidOperationException(
        "Falta RestApi:Clave (variable de entorno RestApi__Clave) con al menos 32 caracteres. Ver FrontEnd/README.md.");
}
HttpUtils.ConfigurarClave(claveServicio.Trim());

builder.Services.AddRazorComponents()
    .AddInteractiveServerComponents();

// Sesión con cookie: el login se valida contra el backend Java (POST /auth/login).
// Ingreso con Google (OpenID Connect, solo con Google:ClientId de appsettings.json; no usa Client Secret).
builder.Services.AddSeguridad(builder.Configuration);

// Clientes de los servicios web RESTful del backend Java (URL base en appsettings.json → RestApi:BaseUrl)
builder.Services.AddScoped<IUsuarioService, UsuarioService>();
builder.Services.AddScoped<IAcademicoService, AcademicoService>();
builder.Services.AddScoped<ICategoriaService, CategoriaService>();
builder.Services.AddScoped<IPuntoEntregaService, PuntoEntregaService>();
builder.Services.AddScoped<IAnuncioService, AnuncioService>();
builder.Services.AddScoped<IFavoritoService, FavoritoService>();
builder.Services.AddScoped<IOfertaService, OfertaService>();
builder.Services.AddScoped<ITransaccionService, TransaccionService>();
builder.Services.AddScoped<ICitaService, CitaService>();
builder.Services.AddScoped<IChatService, ChatService>();
builder.Services.AddScoped<IRespuestaRapidaService, RespuestaRapidaService>();
// Lab 12: moderación (RF-04, 13, 14), bloqueos (RF-10), recordatorios (RF-12), calificaciones e insignias (RF-15, 18)
builder.Services.AddScoped<IDenunciaService, DenunciaService>();
builder.Services.AddScoped<IBloqueoService, BloqueoService>();
builder.Services.AddScoped<INotificacionService, NotificacionService>();
builder.Services.AddScoped<ICalificacionService, CalificacionService>();
builder.Services.AddScoped<IInsigniaService, InsigniaService>();
// L12-04: cierra la sesión si la cuenta se suspende mientras está abierta
builder.Services.AddScoped<VerificadorCuenta>();

var app = builder.Build();

// F-01: en EC2 ReUseWeb queda detrás de un proxy con HTTPS (Caddy, en la misma máquina). Con estas cabeceras
// la app sabe que la petición original era https (cookies Secure y redirect_uri de Google correctos).
// Por defecto solo se confía en un proxy local (127.0.0.1 / ::1).
app.UseForwardedHeaders(new ForwardedHeadersOptions
{
    ForwardedHeaders = Microsoft.AspNetCore.HttpOverrides.ForwardedHeaders.XForwardedFor
                       | Microsoft.AspNetCore.HttpOverrides.ForwardedHeaders.XForwardedProto
});

if (!app.Environment.IsDevelopment())
{
    app.UseExceptionHandler("/Error", createScopeForErrors: true);
    app.UseHsts();
}

app.UseStatusCodePagesWithReExecute("/not-found", createScopeForStatusCodePages: true);
app.UseHttpsRedirection();

app.UseAuthentication();
app.UseAuthorization();
app.UseAntiforgery();

app.MapStaticAssets();
app.MapRazorComponents<App>()
    .AddInteractiveServerRenderMode();

app.MapSesionEndpoints();
app.MapReportes();

app.Run();
