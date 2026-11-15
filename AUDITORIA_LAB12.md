# Auditoría de código — ReUse (rama `lab11-integracion-rest`)

Fecha: 14/11/2026 · Alcance: `BackEnd/` (reuse-model, -dbmanager, -accesodatos, -negocio, -integraciones, -rest), `FrontEnd/ReUseWeb`, `ScriptSQL/reuse_schema.sql` y la configuración versionada de `glassfish8/`.

**Método.** Revisión estática del código fuente (no se ejecutó la aplicación ni pruebas). La correspondencia entre los 179 procedimientos almacenados y las llamadas `CallableStatement` se verificó con un script que cruza el número de `?`, los nombres de parámetros `p_*` y los `OUT` registrados. El historial de git se revisó para descartar credenciales filtradas.

---

## 1. Tabla resumen

| ID | Severidad | Eje | Hallazgo | Ubicación principal |
|----|-----------|-----|----------|---------------------|
| C1 | **CRÍTICO** | Seguridad | La API REST no autentica ni autoriza: cualquiera actúa como cualquier usuario o administrador (IDOR total) | `reuse-rest/**/*Resource.java` |
| C2 | **CRÍTICO** | Seguridad | SSRF: el backend descarga cualquier URL de "imagen", sigue redirecciones y devuelve el código HTTP | `ImagenesRemotas.java:27,50` |
| A1 | ALTO | Seguridad | Fuerza bruta del código OTP (reiniciable sin límite) y del login, sin rate limiting | `UsuarioBLImpl.java:73-129,306` |
| A2 | ALTO | Rendimiento | El prerendering ejecuta dos veces todas las cargas iniciales (llamadas REST duplicadas) | `App.razor:13,17` |
| A3 | ALTO | UX / Robustez | Una respuesta no-JSON o inesperada tumba el circuito Blazor (solo se captura `ServicioException`) | `PaginaBase.cs:61`, `HttpUtils.cs` |
| A4 | ALTO | Robustez | Errores no mapeados → HTTP 500 con página HTML de GlassFish (cuerpo nulo → NPE en vez de 400) | `CitasResource.java:37` y 5 más |
| A5 | ALTO | Rendimiento | Pool de 10 conexiones agotable: una vista de reputación usa hasta 5 conexiones en paralelo | `UsuariosResource.java:127`, `MetricasUsuario.java:51` |
| A6 | ALTO | Rendimiento | Polling del chat cada 5 s y campana que recarga todo en cada navegación (GET con efectos secundarios) | `Chat.razor:153`, `CampanaNotificaciones.razor:67` |
| A7 | ALTO | UX | Doble envío: `Ejecutar` no se protege, Enter en el chat y el botón del modal de confirmación no se deshabilitan | `PaginaBase.cs:50`, `Chat.razor:190,201`, `ModalConfirmacion.razor:23` |
| M1 | MEDIO | Seguridad | Conexión a RDS con SSL sin validar certificado y con el usuario maestro `admin` | `DBManager.java:74-75`, `db.properties` |
| M2 | MEDIO | Seguridad | La cookie de sesión (8 h) nunca se revalida: un usuario suspendido o un admin revocado sigue operando | `SeguridadExtensions.cs:32` |
| M3 | MEDIO | Seguridad | Enumeración de correos por tiempo de respuesta en el login | `UsuarioBLImpl.java:309-310` |
| M4 | MEDIO | Seguridad | El código OTP se escribe en claro en el log del servidor si falta `correo.properties` | `UsuarioBLImpl.java:91` |
| M5 | MEDIO | Seguridad | Exposición de datos personales (correo, código PUCP, nº de reportes) en endpoints de perfil y listado | `UsuariosResource.java:53,58` |
| M6 | MEDIO | UX | Pantallas de admin con datos *mock* (`DatosDemo`), componente huérfano y formularios sin validador | `Admin/Materiales.razor`, `Admin/Facultades.razor`, … |
| M7 | MEDIO | Rendimiento | Búsquedas y conteos en memoria (tablas completas), sin paginación; llamadas independientes en serie | `AnuncioBLImpl.java:227`, `Dashboard.razor:156`, `DetalleAnuncio.razor:186` |
| M8 | MEDIO | DRY | Código repetido: 20 servicios C#, 17 `toDTOs`, ~170 `catch (SQLException)`; `HttpResponseMessage` sin liberar | `Servicios/Rest/*`, `mapper/*`, `bl/impl/*` |
| M9 | MEDIO | Recursos | El hilo de envío de correo no se detiene al replegar la app (fuga en cada redespliegue) | `ServicioCorreo.java:56` |
| B1 | BAJO | Seguridad | CSS desde CDN sin Subresource Integrity | `App.razor:8-9` |
| B2 | BAJO | UX | Mensajes al usuario sin tildes, con nombres de enum o con datos técnicos (URL, código HTTP) | `BaseBLImpl.java`, `ImagenesRemotas.java` |
| B3 | BAJO | Robustez | Si falla algo después del `commit` en `sancionar`, se informa error aunque la sanción se guardó | `ReporteUsuarioBLImpl.java:122-155` |
| B4 | BAJO | UX | El frontend no limita la contraseña a 72 caracteres (el backend sí) | `RecuperarContrasena.razor`, `Registro.razor` |
| B5 | BAJO | BD | Los SP de listado devuelven el hash de la contraseña aunque no se use | `reuse_schema.sql:1120-1123` |
| B6 | BAJO | Configuración | GlassFish: consola de administración en 4848 y `domain.xml` modificado sin commit (solo reordena atributos) | `glassfish8/.../config/` |

**Totales:** 2 críticos · 7 altos · 9 medios · 6 bajos.

### Lo que ya está bien (verificado)

- **Secretos:** `db.properties` y `correo.properties` están en `.gitignore` y **nunca** aparecieron en el historial; el Client Secret de Google vive en `dotnet user-secrets`. El Client ID de `google.properties`/`appsettings.json` es público por diseño.
- **OTP:** el código de 6 dígitos **no** viaja en ninguna respuesta HTTP (`AuthResource.java:100-114`), se guarda hasheado con BCrypt, vence a los 15 min y es de un solo uso; `/auth/recuperar` responde igual exista o no la cuenta.
- **Contraseñas:** BCrypt con sal, límite de 72 bytes, `UsuarioMapper.toDTO` nunca copia el hash.
- **Token de Google:** se valida firma RS256, emisor, audiencia, vencimiento, `hd=pucp.edu.pe` y `email_verified`.
- **JDBC:** todos los `CallableStatement` y `ResultSet` usan *try-with-resources*; el pool se cierra en `CierrePoolListener`.
- **SPs:** 0 discrepancias de firma entre los 179 SP y sus llamadas Java; ningún SP usa SQL dinámico (`PREPARE`/`CONCAT`), así que no hay inyección SQL.
- **Transacciones:** todos los bloques `TransactionsManager.iniciar()` hacen *rollback* también ante `BLException`.
- **Blazor:** formularios de login/logout con `<AntiforgeryToken />`; las suscripciones (`LocationChanged`, `OnFieldChanged`, `Timer`) se liberan en `Dispose`; las rutas `/admin/*` exigen el rol por `_Imports.razor`; la descarga de PDF valida nombre y filtros con lista blanca.

---

## 2. Detalle de hallazgos

### C1 · CRÍTICO — La API REST no tiene autenticación ni autorización

**Ubicación:** todo `BackEnd/reuse-rest/src/main/java/pe/edu/pucp/reuse/rest/`. No existe ningún `ContainerRequestFilter`, `@RolesAllowed` ni lectura de `Authorization`. Ejemplos explotables:

| Endpoint | Archivo:línea | Qué permite |
|---|---|---|
| `PUT /usuarios/{id}/suspender`, `/verificar`, `/reactivar` | `UsuariosResource.java:99,106` | Suspender o verificar cualquier cuenta sin ser admin |
| `GET /chats/{id}/mensajes` | `ChatsResource.java:105` | Leer conversaciones privadas ajenas (iterando ids) |
| `POST /chats/{id}/mensajes` con `idEmisor` ajeno | `ChatsResource.java:119` | Escribir mensajes suplantando a otro estudiante |
| `PUT /denuncias/{id}/sancionar?administrador=N` | `DenunciasResource.java:87` | Sancionar: `validarAdministrador` solo comprueba que el id **enviado por el cliente** sea de un admin |
| `GET /reportes/usuarios` | `ReportesResource.java:64` | Descargar el PDF con todos los usuarios |
| `DELETE /anuncios/{id}`, `PUT /anuncios/{id}/moderar` | `AnunciosResource.java:121,145` | Borrar o moderar anuncios ajenos |
| `PUT /anuncios/{id}` | `AnuncioBLImpl.java:142` | El control "no se puede cambiar el vendedor" compara con el vendedor **del cuerpo**: basta enviar el id real |
| `GET /usuarios` | `UsuariosResource.java:53` | Lista correos y códigos PUCP de todos |

**Por qué es crítico:** la identidad se toma de parámetros que controla el cliente (`?usuario=`, `?administrador=`, `idEmisor`, `idComprador`). La sesión con cookie solo existe en Blazor; el puerto 8080 de GlassFish atiende peticiones directas (Postman, `curl`), así que los controles de la UI (por ejemplo `Chat.razor:160-164`, "No participas en esta conversación") no protegen nada.

**Solución recomendada:** el backend emite un token firmado al iniciar sesión y un filtro lo exige en cada petición. `nimbus-jose-jwt` ya es dependencia de `reuse-integraciones`.

```java
// reuse-rest/.../seguridad/Tokens.java
public final class Tokens {
    // Secreto de 32+ bytes, fuera del repo (variable de entorno).
    private static final byte[] SECRETO = System.getenv("REUSE_JWT_SECRET").getBytes(StandardCharsets.UTF_8);

    public static String emitir(int idUsuario, boolean admin) throws JOSEException {
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject(String.valueOf(idUsuario))
                .claim("admin", admin)
                .issueTime(new Date())
                .expirationTime(Date.from(Instant.now().plus(8, ChronoUnit.HOURS)))
                .build();
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        jwt.sign(new MACSigner(SECRETO));
        return jwt.serialize();
    }

    public static JWTClaimsSet validar(String token) throws ParseException, JOSEException {
        SignedJWT jwt = SignedJWT.parse(token);
        if (!jwt.verify(new MACVerifier(SECRETO))
                || jwt.getJWTClaimsSet().getExpirationTime().before(new Date())) {
            throw new JOSEException("Token invalido o vencido");
        }
        return jwt.getJWTClaimsSet();
    }
}
```

```java
// reuse-rest/.../seguridad/SoloAdministrador.java
@Retention(RetentionPolicy.RUNTIME) @Target({ElementType.TYPE, ElementType.METHOD})
public @interface SoloAdministrador { }

// reuse-rest/.../seguridad/FiltroAutenticacion.java
@Provider
@Priority(Priorities.AUTHENTICATION)
public class FiltroAutenticacion implements ContainerRequestFilter {
    @Context private ResourceInfo recurso;

    @Override
    public void filter(ContainerRequestContext ctx) {
        if (ctx.getUriInfo().getPath().startsWith("auth/")) {
            return; // login, Google y recuperacion son publicos
        }
        String cabecera = ctx.getHeaderString(HttpHeaders.AUTHORIZATION);
        JWTClaimsSet claims;
        try {
            claims = Tokens.validar(cabecera.substring("Bearer ".length()));
        } catch (Exception e) { // null, formato, firma o vencimiento
            ctx.abortWith(error(Response.Status.UNAUTHORIZED, "Tu sesion vencio. Vuelve a iniciar sesion."));
            return;
        }
        int idUsuario = Integer.parseInt(claims.getSubject());
        boolean admin = Boolean.TRUE.equals(claims.getClaim("admin"));
        boolean soloAdmin = recurso.getResourceMethod().isAnnotationPresent(SoloAdministrador.class)
                || recurso.getResourceClass().isAnnotationPresent(SoloAdministrador.class);
        if (soloAdmin && !admin) {
            ctx.abortWith(error(Response.Status.FORBIDDEN, "Solo un administrador puede hacer esto."));
            return;
        }
        boolean seguro = ctx.getSecurityContext().isSecure();
        ctx.setSecurityContext(new SecurityContext() {
            public Principal getUserPrincipal() { return () -> String.valueOf(idUsuario); }
            public boolean isUserInRole(String rol) { return admin && "ADMINISTRADOR".equals(rol); }
            public boolean isSecure() { return seguro; }
            public String getAuthenticationScheme() { return "Bearer"; }
        });
    }

    private static Response error(Response.Status status, String mensaje) {
        return Response.status(status).type(MediaType.APPLICATION_JSON).entity(Map.of("error", mensaje)).build();
    }
}
```

En los recursos, la identidad sale del token, nunca de un parámetro:

```java
@Context private SecurityContext seguridad;

private int yo() { return Integer.parseInt(seguridad.getUserPrincipal().getName()); }

@GET
@Path("/{id}/mensajes")
public Response mensajes(@PathParam("id") int id) throws BLException {
    chatBL.validarParticipante(id, yo());          // nueva regla en CanalChatBLImpl
    ...
}

@PUT
@Path("/{id}/sancionar")
@SoloAdministrador
public Response sancionar(@PathParam("id") int id) throws BLException {
    ... reporteUsuarioBL.sancionar(id, yo());      // se elimina ?administrador=
}
```

`AuthResource.login` / `ingresarConGoogle` devuelven además `token`. En Blazor, el token se guarda como claim de la cookie (cifrada por Data Protection) y se envía en cada llamada. Como `HttpUtils` es estático, conviene convertirlo en un cliente tipado que lea el estado de autenticación del circuito:

```csharp
// SesionServiceImpl.CrearSesion: new Claim(UsuarioClaims.Token, sesion.Token)

public class ApiClient(HttpClient http, AuthenticationStateProvider auth)
{
    public async Task<T> Get<T>(string ruta) => await Enviar<T>(HttpMethod.Get, ruta);

    private async Task<T> Enviar<T>(HttpMethod metodo, string ruta, object? cuerpo = null)
    {
        using HttpRequestMessage solicitud = new(metodo, ruta);
        ClaimsPrincipal usuario = (await auth.GetAuthenticationStateAsync()).User;
        string? token = usuario.FindFirst(UsuarioClaims.Token)?.Value;
        if (token is not null) solicitud.Headers.Authorization = new("Bearer", token);
        if (cuerpo is not null) solicitud.Content = JsonContent.Create(cuerpo);
        using HttpResponseMessage respuesta = await http.SendAsync(solicitud);
        await HttpUtils.VerificarRespuesta(respuesta);   // reutiliza el manejo actual de {"error": ...}
        return (await respuesta.Content.ReadFromJsonAsync<T>())!;
    }
}

// Program.cs
builder.Services.AddHttpClient<ApiClient>(c => c.BaseAddress = new Uri(builder.Configuration["RestApi:BaseUrl"]!.TrimEnd('/') + "/"));
```

**Mitigación inmediata** (si no da tiempo para lo anterior antes de la entrega): que GlassFish solo escuche en `127.0.0.1` o cerrar el puerto 8080 en el *security group* para que únicamente Blazor llegue al backend. No sustituye la corrección, pero corta el ataque directo.

---

### C2 · CRÍTICO — SSRF en la descarga de imágenes de anuncios

**Ubicación:** `BackEnd/reuse-rest/.../ImagenesRemotas.java:27` (`followRedirects(NORMAL)`), `:50-79` (`descargar`).

**Problema:** `POST /anuncios` (sin autenticación, ver C1) descarga cualquier URL `http(s)://` desde el servidor. Un atacante puede:
- llegar a servicios internos: `http://localhost:4848` (consola de GlassFish) o, si se despliega en EC2, `http://169.254.169.254/latest/meta-data/iam/security-credentials/` (credenciales de AWS);
- escanear la red interna usando los mensajes de error como oráculo (`"no esta disponible (codigo 401)"` frente a `"No se pudo acceder"`);
- saltarse un filtro de host con una redirección (se siguen automáticamente);
- ocupar hilos del servidor: 5 URLs × 10 s de *timeout*, en serie.

**Solución recomendada:**

```java
private static final HttpClient CLIENTE = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(5))
        .followRedirects(HttpClient.Redirect.NEVER)   // una redireccion podria apuntar a la red interna
        .build();
private static final String NO_PERMITIDA = "La URL de la imagen no esta permitida. Usa un enlace publico (https).";

private static void validarDestino(URI uri) throws BLException {
    String esquema = uri.getScheme();
    if (uri.getHost() == null || !("https".equalsIgnoreCase(esquema) || "http".equalsIgnoreCase(esquema))) {
        throw new BLException(NO_PERMITIDA);
    }
    int puerto = uri.getPort();
    if (puerto != -1 && puerto != 80 && puerto != 443) {
        throw new BLException(NO_PERMITIDA);
    }
    try {
        for (InetAddress ip : InetAddress.getAllByName(uri.getHost())) {
            boolean ipv6Privada = ip instanceof Inet6Address && (ip.getAddress()[0] & 0xFE) == 0xFC; // fc00::/7
            if (ip.isLoopbackAddress() || ip.isAnyLocalAddress() || ip.isLinkLocalAddress()
                    || ip.isSiteLocalAddress() || ip.isMulticastAddress() || ipv6Privada) {
                throw new BLException(NO_PERMITIDA);
            }
        }
    } catch (UnknownHostException e) {
        throw new BLException(NO_PERMITIDA);
    }
}

private static ImagenProducto descargar(String url) throws BLException {
    URI uri;
    try {
        uri = URI.create(url);
    } catch (IllegalArgumentException e) {
        throw new BLException(NO_PERMITIDA);
    }
    validarDestino(uri);
    ...
    if (respuesta.statusCode() != 200) {
        throw new BLException("No se pudo descargar la imagen " + (indice + 1) + "."); // sin codigo HTTP ni URL
    }
    ...
}
```

Queda un riesgo residual de *DNS rebinding* (resolver dos veces el host). La alternativa más robusta es no descargar nada: subir el archivo desde Blazor (`InputFile`) a S3 con una URL prefirmada, o aceptar solo hosts de una lista blanca.

---

### A1 · ALTO — Fuerza bruta del OTP y del login

**Ubicación:** `UsuarioBLImpl.java:73-93` (solicitar), `:96-129` (restablecer), `:306-322` (login).

**Problema:**
1. Cada `POST /auth/recuperar` **reemplaza** la solicitud (`RECUPERACIONES.put`, línea 82) y reinicia `intentos` a 0. Con 5 intentos por código y solicitudes ilimitadas, un atacante prueba códigos sin límite real (unas 200 000 rondas cubren el millón de combinaciones) y, de paso, inunda de correos a la víctima.
2. `solicitud.intentos++` (línea 110) no es atómico: peticiones concurrentes superan los 5 intentos.
3. `/auth/login` no tiene bloqueo ni límite por IP o por correo.

**Solución recomendada:**

```java
private static final class SolicitudRecuperacion {
    private final String hashCodigo;
    private final LocalDateTime creada = LocalDateTime.now();
    private final LocalDateTime vence;
    private final AtomicInteger intentos;

    private SolicitudRecuperacion(String hashCodigo, LocalDateTime vence, int intentosPrevios) {
        this.hashCodigo = hashCodigo;
        this.vence = vence;
        this.intentos = new AtomicInteger(intentosPrevios);
    }
}

// solicitarRecuperacion: maximo un correo por minuto y los intentos se heredan mientras la ventana siga vigente
SolicitudRecuperacion previa = RECUPERACIONES.get(correo);
LocalDateTime ahora = LocalDateTime.now();
if (previa != null && ahora.isBefore(previa.creada.plusMinutes(1))) {
    return; // misma respuesta generica
}
int heredados = previa != null && ahora.isBefore(previa.vence) ? previa.intentos.get() : 0;
if (heredados >= INTENTOS_MAXIMOS_CODIGO) {
    return; // espera a que venza la ventana de 15 minutos
}
RECUPERACIONES.put(correo, new SolicitudRecuperacion(hashear(codigo), ahora.plusMinutes(MINUTOS_VALIDEZ_CODIGO), heredados));

// restablecerContrasena
if (!coincide(codigo.trim(), solicitud.hashCodigo)) {
    int usados = solicitud.intentos.incrementAndGet();
    ...
}
```

En Blazor, limitar el endpoint de login (solo es efectivo junto con C1, porque hoy se puede llamar a `/auth/login` directamente):

```csharp
builder.Services.AddRateLimiter(o =>
{
    o.RejectionStatusCode = StatusCodes.Status429TooManyRequests;
    o.AddPolicy("login", ctx => RateLimitPartition.GetFixedWindowLimiter(
        ctx.Connection.RemoteIpAddress?.ToString() ?? "anonimo",
        _ => new FixedWindowRateLimiterOptions { PermitLimit = 10, Window = TimeSpan.FromMinutes(5) }));
});
app.UseRateLimiter();
app.MapPost("/cuenta/login", IniciarSesion).RequireRateLimiting("login");
```

Y en el backend, un contador de fallos por correo (por ejemplo, 5 fallos → espera de 5 minutos) en `iniciarSesion`.

---

### A2 · ALTO — El prerendering duplica todas las llamadas REST de carga

**Ubicación:** `FrontEnd/ReUseWeb/Components/App.razor:13,17` (`@rendermode="InteractiveServer"`, que por defecto usa `prerender: true`).

**Problema:** con prerendering, cada componente se ejecuta una vez en el servidor para generar el HTML y **otra vez** al abrirse el circuito SignalR. Todo `OnInitializedAsync`/`OnParametersSetAsync` corre dos veces: `DetalleAnuncio` pasa de 5 a 10 llamadas, `Dashboard` de 6 a 12 cargas de tablas completas, y la campana y `GET /notificaciones/recordatorios` (que escribe en la BD) también se duplican.

**Solución recomendada** (las páginas ya muestran `<Cargando>`, así que la experiencia no empeora):

```razor
<HeadOutlet @rendermode="SinPrerender" />
...
<Routes @rendermode="SinPrerender" />

@code {
    private static readonly IComponentRenderMode SinPrerender = new InteractiveServerRenderMode(prerender: false);
}
```

Si se quiere conservar el prerendering, .NET 10 permite pasar el estado del primer render al segundo con `[PersistentState]` en los campos cargados.

---

### A3 · ALTO — Excepciones no controladas tumban el circuito de Blazor

**Ubicación:** `Components/PaginaBase.cs:50-70` (solo `catch (ServicioException)`), `Servicios/Rest/HttpUtils.cs:17-19` y los demás `ReadFromJsonAsync`.

**Problema:** `Enviar` convierte errores de red en `ServicioException`, pero `ReadFromJsonAsync` está fuera de ese `try`. Si el backend devuelve HTML con 200 (un proxy o una página de error) o un JSON con otro formato, se lanza `JsonException`. Como `Ejecutar` no la captura, Blazor muestra la barra amarilla *"An unhandled error has occurred"* y el circuito queda inservible hasta recargar. Además, no hay `<ErrorBoundary>` en los layouts.

**Solución recomendada:**

```csharp
// HttpUtils: un solo punto de lectura
private static async Task<T> Leer<T>(HttpResponseMessage response)
{
    try
    {
        return (await response.Content.ReadFromJsonAsync<T>())!;
    }
    catch (Exception ex) when (ex is JsonException or NotSupportedException)
    {
        throw new ServicioException("La respuesta del servidor no tiene el formato esperado. Inténtalo de nuevo.", ex);
    }
}

// PaginaBase
[Inject] private ILogger<PaginaBase> Logger { get; set; } = default!;
...
catch (ServicioException ex)
{
    Error = ex.Message;
    return false;
}
catch (Exception ex) when (ex is not OperationCanceledException)
{
    Logger.LogError(ex, "Error inesperado en {Pagina}", GetType().Name);
    Error = "Ocurrió un error inesperado. Inténtalo de nuevo.";
    return false;
}
```

```razor
@* MainLayout.razor y AdminLayout.razor *@
<ErrorBoundary @ref="limite">
    <ChildContent>@Body</ChildContent>
    <ErrorContent>
        <Alertas Error="Algo salió mal al mostrar esta página." />
        <button class="btn btn-primary" @onclick="() => limite?.Recover()">Reintentar</button>
    </ErrorContent>
</ErrorBoundary>
@code { private ErrorBoundary? limite; }
```

---

### A4 · ALTO — Errores no mapeados devuelven HTTP 500 en lugar de 400

**Ubicación:**
- Sin comprobación de cuerpo nulo: `CitasResource.java:37`, `OfertasResource.java:53`, `FavoritosResource.java:46`, `CategoriasResource.java:53`, `PuntosEntregaResource.java:53`, `UsuariosResource.java:69`.
- Solo existen `BLExceptionMapper` e `EntradaInvalidaMapper`; no hay un mapeador general.

**Problema:** un `POST` sin cuerpo provoca `NullPointerException` en el mapper (`dto.getMontoPropuesto()`…). Esa excepción, igual que `IllegalStateException` o `NumberFormatException`, sale como 500 con la página HTML de GlassFish (que revela la versión del servidor) y sin `idSolicitud` para rastrearla. El frontend muestra entonces el mensaje genérico en vez de "Debe enviar los datos…".

**Solución recomendada:**

```java
// reuse-rest/.../error/ErrorGeneralMapper.java
@Provider
public class ErrorGeneralMapper implements ExceptionMapper<Throwable> {
    private static final Logger LOG = Logger.getLogger(ErrorGeneralMapper.class.getName());

    @Override
    public Response toResponse(Throwable ex) {
        if (ex instanceof WebApplicationException wae) {
            return wae.getResponse(); // 404, 405, 415 propios de JAX-RS
        }
        String idSolicitud = UUID.randomUUID().toString();
        LOG.log(Level.SEVERE, "[" + idSolicitud + "] Error no controlado", ex);
        return Response.serverError().type(MediaType.APPLICATION_JSON)
                .entity(Map.of("error", "Ocurrio un error inesperado. Intentalo de nuevo.", "idSolicitud", idSolicitud))
                .build();
    }
}
```

JAX-RS elige el mapeador más específico, así que `BLExceptionMapper` (400) e `EntradaInvalidaMapper` siguen aplicándose. Además, en cada `POST`/`PUT`:

```java
if (citaDTO == null) {
    return Respuestas.solicitudInvalida("Debe enviar la fecha, el punto de entrega y la transaccion");
}
```

o, de forma declarativa, `public Response proponer(@NotNull CitaEntregaDTO citaDTO)` (Bean Validation viene incluido en GlassFish y responde 400 automáticamente).

---

### A5 · ALTO — Pool de conexiones agotable por consultas en paralelo

**Ubicación:** `DBManager.java:23` (`POOL_MAXIMO = 10`), `UsuariosResource.java:127` (`CompletableFuture.supplyAsync`), `MetricasUsuario.java:51` (`parallelStream`).

**Problema:** `GET /usuarios/{id}/reputacion` abre 1 conexión para las sanciones y hasta 4 a la vez para las métricas. Con 2 o 3 perfiles abiertos al mismo tiempo, más el *polling* del chat (A6), se ocupan las 10 conexiones y el resto de peticiones espera hasta 30 s (`connectionTimeout`). Además, `parallelStream` y `supplyAsync` usan el `ForkJoinPool` común, que en Jakarta EE no es gestionado por el contenedor.

**Solución recomendada:** que un solo SP calcule todas las métricas en una consulta:

```sql
CREATE PROCEDURE obtener_metricas_usuario(IN p_id INT)
BEGIN
    SELECT
      (SELECT COUNT(*) FROM transaccion t JOIN anuncio a ON a.id_anuncio = t.id_anuncio
        WHERE a.id_vendedor = p_id AND t.estado = 'COMPLETADA' AND t.activo = 1) AS ventas_completadas,
      (SELECT COUNT(*) FROM transaccion t
        WHERE t.id_comprador = p_id AND t.estado = 'COMPLETADA' AND t.activo = 1) AS compras_completadas,
      (SELECT COALESCE(AVG(c.puntuacion), 0) FROM calificacion c
        WHERE c.id_calificado = p_id AND c.activo = 1) AS calificacion_promedio;
END$$
```

*(Ajustar nombres de columnas al esquema; la idea es 1 conexión y 1 ida y vuelta en lugar de 4.)* Mientras tanto, quitar el paralelismo y calcular las sanciones de forma secuencial; si se mantiene, usar `@Resource ManagedExecutorService` y subir `pool.maximo` en `db.properties` según el límite de conexiones de la instancia RDS.

---

### A6 · ALTO — Polling del chat y recargas completas de la campana

**Ubicación:** `Chat.razor:153` (timer cada 5 s → `ListarMensajes` + `Obtener`), `CampanaNotificaciones.razor:67,78`.

**Problema:**
- Cada pestaña de chat hace 2 peticiones cada 5 s y descarga **toda** la conversación; en el backend, `ChatsResource.mensajes` vuelve a resolver nombres (`NombresUsuario`) en cada petición.
- La campana descarga **todas** las notificaciones del usuario (solo para contar las no leídas) y llama a `GET /notificaciones/recordatorios` en **cada navegación**. Ese GET además inserta filas (`RECORDATORIO_CITA`): un GET con efectos secundarios que se repite y se duplica con el prerendering (A2).

**Solución recomendada:**

```java
// Backend: solo los mensajes nuevos
@GET
@Path("/{id}/mensajes")
public Response mensajes(@PathParam("id") int id, @QueryParam("despuesDe") int idUltimo) throws BLException { ... }

// Backend: contador liviano (SP con COUNT(*))
@GET
@Path("/no-leidas")
public Response noLeidas(...) { return Response.ok(Map.of("total", notificacionBL.contarNoLeidas(yo()))).build(); }
```

```csharp
// Chat.razor: pedir solo lo nuevo
int ultimo = mensajes.Count > 0 ? mensajes[^1].IdMensaje : 0;
List<MensajeDTO> nuevos = await ChatService.ListarMensajes(chat.IdChat, despuesDe: ultimo);
if (nuevos.Count > 0) { mensajes.AddRange(nuevos); StateHasChanged(); }

// CampanaNotificaciones.razor: como mucho una recarga por minuto al navegar
private DateTime ultimaCarga = DateTime.MinValue;
private void AlNavegar(object? s, LocationChangedEventArgs e)
{
    if (DateTime.UtcNow - ultimaCarga < TimeSpan.FromMinutes(1)) return;
    _ = InvokeAsync(async () => { await Cargar(); StateHasChanged(); });
}
```

Los recordatorios conviene generarlos con una tarea programada en el backend (`@Schedule` en un `@Singleton` EJB o un `ManagedScheduledExecutorService`) o, al menos, con `POST` y una sola vez por sesión.

---

### A7 · ALTO — Doble envío (double submit)

**Ubicación:**
- `PaginaBase.cs:50`: `Ejecutar` activa `Procesando` pero no rechaza una segunda llamada mientras la primera sigue en curso.
- `Chat.razor:110-111,190,201`: el `<input>` no se deshabilita con `Procesando` y `Enviar()` no lo comprueba. Pulsar Enter dos veces seguidas envía el mensaje dos veces.
- `ModalConfirmacion.razor:23`: el botón Confirmar nunca se deshabilita. Lo usan aceptar oferta, cancelar transacción, sancionar, eliminar, etc.; un doble clic rápido puede disparar `OnConfirmar` dos veces.

**Solución recomendada:**

```csharp
// PaginaBase.Ejecutar
protected async Task<bool> Ejecutar(Func<Task> accion, string? mensajeExito = null)
{
    if (Procesando) return false;   // ignora el segundo clic o Enter
    Error = null;
    ...
}
```

```razor
@* Chat.razor *@
<input ... disabled="@(!PuedeEscribir || Procesando)" />

private async Task Enviar()
{
    if (Procesando || chat is null || string.IsNullOrWhiteSpace(texto)) return;
    ...
}
```

```razor
@* ModalConfirmacion.razor *@
<button type="button" class="btn @ClaseBoton" disabled="@confirmando" @onclick="Confirmar">
    @if (confirmando) { <span class="spinner-border spinner-border-sm me-1"></span> }
    @TextoConfirmar
</button>

@code {
    private bool confirmando;

    private async Task Confirmar()
    {
        if (confirmando) return;
        confirmando = true;
        try
        {
            await OnConfirmar.InvokeAsync();
            await VisibleChanged.InvokeAsync(false);   // se cierra al terminar, no antes
        }
        finally
        {
            confirmando = false;
        }
    }
}
```

Del lado del servidor, las operaciones críticas ya son idempotentes en parte (control optimista de estados en `TransaccionBLImpl`), pero `POST /chats/{id}/mensajes`, `POST /ofertas` y `POST /denuncias/*` no lo son.

---

### M1 · MEDIO — SSL a RDS sin validar certificado y usuario maestro

**Ubicación:** `DBManager.java:74-75` (`sslMode=REQUIRED`), `db.properties` (`usuario=admin`, el usuario maestro de RDS).

**Problema:** `REQUIRED` cifra pero no valida la identidad del servidor (posible *man-in-the-middle*). Y si la aplicación se ve comprometida (por ejemplo, vía C2), el atacante obtiene privilegios de administrador sobre toda la instancia.

**Solución recomendada:**

```sql
CREATE USER 'reuse_app'@'%' IDENTIFIED BY '<clave-larga>' REQUIRE SSL;
GRANT EXECUTE ON reuse.* TO 'reuse_app'@'%';   -- los SP corren con los privilegios del DEFINER
```

```java
config.setJdbcUrl("jdbc:mysql://" + servidor + ":" + puerto + "/" + esquema
        + "?sslMode=VERIFY_IDENTITY"
        + "&trustCertificateKeyStoreUrl=" + rb.getString("ssl.truststore")   // file:/.../rds-ca.p12 (bundle oficial de AWS)
        + "&trustCertificateKeyStoreType=PKCS12"
        + "&trustCertificateKeyStorePassword=" + rb.getString("ssl.truststoreClave"));
```

---

### M2 · MEDIO — La sesión de Blazor no se revalida

**Ubicación:** `Seguridad/SeguridadExtensions.cs:28-33`.

**Problema:** el rol y el id quedan fijos en la cookie durante 8 horas. Un estudiante suspendido (RF-13) o un administrador revocado sigue operando hasta que la cookie vence. Tampoco se fuerza `Secure` fuera de desarrollo.

**Solución recomendada:**

```csharp
.AddCookie(opciones =>
{
    opciones.LoginPath = "/login";
    opciones.AccessDeniedPath = "/";
    opciones.ExpireTimeSpan = TimeSpan.FromHours(8);
    opciones.SlidingExpiration = true;
    opciones.Cookie.SecurePolicy = CookieSecurePolicy.Always;   // en Development, SameAsRequest
    opciones.Events.OnValidatePrincipal = async ctx =>
    {
        if (ctx.Properties.IssuedUtc is { } emitida && DateTimeOffset.UtcNow - emitida < TimeSpan.FromMinutes(5)) return;
        IUsuarioService usuarios = ctx.HttpContext.RequestServices.GetRequiredService<IUsuarioService>();
        UsuarioDTO? actual = await usuarios.Obtener(ctx.Principal!.IdUsuario());
        if (actual is null || actual.EstadoCuenta != "ACTIVA")
        {
            ctx.RejectPrincipal();
            await ctx.HttpContext.SignOutAsync(CookieAuthenticationDefaults.AuthenticationScheme);
            return;
        }
        ctx.ShouldRenew = true;   // reemite la cookie con nueva fecha de emision
    };
});
```

Dentro de un circuito ya abierto, la cookie no se vuelve a evaluar. Para eso existe `RevalidatingServerAuthenticationStateProvider`, con la misma comprobación cada 5 minutos.

---

### M3 · MEDIO — Enumeración de correos por tiempo de respuesta

**Ubicación:** `UsuarioBLImpl.java:309-310`.

**Problema:** si el correo no existe no se ejecuta BCrypt (~100 ms), así que la respuesta llega mucho más rápido que con una contraseña incorrecta. El mensaje es idéntico, pero el tiempo delata qué correos están registrados.

**Solución recomendada:**

```java
private static final String HASH_FICTICIO = BCrypt.hashpw("reuse-hash-ficticio", BCrypt.gensalt());

UsuarioPUCP usuario = obtenerPorCorreo(correoInstitucional);
String hash = usuario != null && usuario.isActivo() ? usuario.getContrasena() : HASH_FICTICIO;
boolean claveCorrecta = coincide(contrasena, hash);   // siempre cuesta lo mismo
if (usuario == null || !usuario.isActivo() || !claveCorrecta) {
    throw new BLException(CREDENCIALES_INVALIDAS);
}
```

---

### M4 · MEDIO — Código OTP en claro en el log del servidor

**Ubicación:** `UsuarioBLImpl.java:89-92`.

**Problema:** si en producción falta `correo.properties` o las variables `REUSE_SMTP_*`, cada código de recuperación queda en `server.log`. Quien lea los logs puede cambiar cualquier contraseña.

**Solución recomendada:** que el "modo desarrollo" sea explícito.

```java
if (servicioCorreo.estaConfigurado()) {
    servicioCorreo.enviarCodigoRecuperacion(correo, codigo, MINUTOS_VALIDEZ_CODIGO);
} else if (Boolean.getBoolean("reuse.modoDesarrollo")) {   // -Dreuse.modoDesarrollo=true solo en local
    LOG.info("[DEV] Codigo de recuperacion para " + correo + ": " + codigo);
} else {
    LOG.severe("Correo sin configurar: no se pudo enviar el codigo de recuperacion");
}
```

---

### M5 · MEDIO — Exposición de datos personales

**Ubicación:** `UsuariosResource.java:53` (`GET /usuarios`), `:58` (`GET /usuarios/{id}`), `UsuarioMapper.toDTO`.

**Problema:** el perfil público y el listado devuelven `correoInstitucional`, `codigoPUCP`, `contadorReportes` y `estadoCuenta` de cualquier estudiante. Incluso después de corregir C1, un estudiante no debería ver el correo ni el historial de reportes de otro.

**Solución recomendada:** `GET /usuarios` solo para administradores (`@SoloAdministrador`) y un DTO público reducido:

```java
public static UsuarioPublicoDTO toPublicoDTO(UsuarioPUCP u) {
    UsuarioPublicoDTO dto = new UsuarioPublicoDTO();
    dto.setIdUsuario(u.getIdUsuario());
    dto.setNombres(u.getNombres());
    dto.setApellidos(u.getApellidos());
    dto.setNombreCarrera(u.getCarrera() == null ? null : u.getCarrera().getNombre());
    dto.setFotoPerfil(u.getFotoPerfil());
    dto.setReputacionVendedor(u.getReputacionVendedor());
    dto.setReputacionComprador(u.getReputacionComprador());
    return dto;
}
// findById: si yo() == id o es admin -> UsuarioDTO completo; si no -> UsuarioPublicoDTO
```

---

### M6 · MEDIO — Pantallas con datos de prueba, componentes huérfanos y formularios sin validador

**Ubicación:**
- `Admin/Materiales.razor:17,34`, `Admin/FormMaterial.razor:22,38,62`, `Admin/Facultades.razor:12`, `Admin/FormFacultad.razor:54` usan `Datos/DatosDemo.cs`. Son accesibles por URL y sus botones Guardar/Eliminar **no persisten nada**, sin avisar al usuario.
- `Shared/Paginacion.razor` no se usa en ningún lugar.
- `Admin/FormInsignia.razor`, `FormFacultad.razor` y `FormMaterial.razor` tienen `<EditForm>` sin `<DataAnnotationsValidator />`. En `FormInsignia` (que sí llama a la API) los errores solo aparecen después de la ida al backend.

**Solución recomendada:** para la entrega, eliminar las rutas *mock* o mostrar un aviso de "en construcción", y borrar `DatosDemo.cs` cuando ya nada lo use. Si se integran, el backend ya tiene `GET /materiales` y `GET /facultades/{id}/carreras`. En `FormInsignia`:

```razor
<EditForm Model="modelo" OnValidSubmit="Guardar">
    <DataAnnotationsValidator />
    ...
    <BotonEnviar Texto="Guardar insignia" Procesando="@Procesando" />
</EditForm>
```

con `[Required]`, `[StringLength]` y `[Range]` en `InsigniaDTO`/`ReglaInsigniaDTO` (o en un modelo de formulario propio).

---

### M7 · MEDIO — Búsquedas y conteos en memoria; llamadas independientes en serie

**Ubicación:**
- `AnuncioBLImpl.java:227-238`: cada búsqueda del catálogo carga **todos** los anuncios (`findAll()`) y **todos** los materiales, y filtra en Java.
- `DenunciasResource.java:121`: "Mis reportes" (`?denunciante=`) carga todas las denuncias del sistema y luego las filtra.
- `Dashboard.razor:156-166`: 6 llamadas **secuenciales** que traen tablas completas solo para contarlas.
- `DetalleAnuncio.razor:186-204`: 5 llamadas secuenciales independientes; para saber si ya existe un chat se descargan **todos** los chats del usuario.
- No hay paginación (y `Paginacion.razor` está huérfano).

**Solución recomendada:** a corto plazo, paralelizar en el frontend (el `HttpClient` estático es seguro entre hilos):

```csharp
protected override async Task OnInitializedAsync()
{
    await Ejecutar(async () =>
    {
        Task<List<UsuarioDTO>> tUsuarios = UsuarioService.Listar();
        Task<List<AnuncioDTO>> tDisponibles = AnuncioService.Buscar(new FiltroAnuncios());
        Task<List<CategoriaMaterialDTO>> tCategorias = CategoriaService.Listar();
        Task<List<PuntoEntregaDTO>> tPuntos = PuntoEntregaService.Listar();
        Task<List<DenunciaDTO>> tDenuncias = DenunciaService.Listar(estado: "PENDIENTE");
        Task<List<AnuncioDTO>> tTodos = AnuncioService.ListarTodos();
        await Task.WhenAll(tUsuarios, tDisponibles, tCategorias, tPuntos, tDenuncias, tTodos);

        usuarios = tUsuarios.Result;
        disponibles = tDisponibles.Result;
        categoriasActivas = tCategorias.Result.Count(c => c.Activo);
        puntosActivos = tPuntos.Result.Count(p => p.Activo);
        denunciasPendientes = tDenuncias.Result.Count;
        anunciosObservados = tTodos.Result.Count(a => a.Estado == "OBSERVADO");
    });
    cargando = false;
}
```

A mediano plazo, mover los filtros al SP (`buscar_anuncios(p_texto, p_id_categoria, p_condicion, p_precio_min, p_precio_max, p_id_usuario, p_limite, p_desplazamiento)` con `LIMIT/OFFSET`), crear `listar_reportes_por_denunciante(p_id)` y un endpoint `GET /admin/resumen` que devuelva los contadores con `COUNT(*)`.

---

### M8 · MEDIO — Código repetido (DRY) y recursos HTTP sin liberar

**Ubicación y problema:**
- 20 servicios en `Servicios/Rest/` repiten `BaseUrl = $"{configuracion["RestApi:BaseUrl"]!.TrimEnd('/')}/recurso"`.
- `HttpUtils` es estático: no admite inyección (bloquea C1) y ningún `HttpResponseMessage` se libera (`using`).
- 17 métodos `toDTOs` idénticos en `rest/mapper/`.
- ~170 bloques `try { dao... } catch (SQLException e) { throw new BLException("...", e); }` en `bl/impl/`.

**Solución recomendada:**

```csharp
public abstract class ServicioRestBase(IConfiguration configuracion, string recurso)
{
    protected string BaseUrl { get; } = $"{configuracion["RestApi:BaseUrl"]!.TrimEnd('/')}/{recurso}";
}

public class FavoritoService(IConfiguration configuracion)
    : ServicioRestBase(configuracion, "favoritos"), IFavoritoService { ... }

// HttpUtils: en cada método
using HttpResponseMessage response = await Enviar(() => http.GetAsync(url));
```

```java
// rest/mapper/Listas.java
public final class Listas {
    private Listas() { }
    public static <A, B> List<B> mapear(Collection<A> origen, Function<A, B> conversion) {
        return origen.stream().map(conversion).collect(Collectors.toCollection(ArrayList::new));
    }
}
// UsuarioMapper.toDTOs(...) -> return Listas.mapear(usuarios, UsuarioMapper::toDTO);
```

```java
// BaseBLImpl
@FunctionalInterface
protected interface OperacionBD<T> { T ejecutar() throws SQLException; }

protected static <T> T bd(OperacionBD<T> operacion, String mensajeError) throws BLException {
    try {
        return operacion.ejecutar();
    } catch (SQLException e) {
        throw new BLException(mensajeError, e);
    }
}

// UsuarioBLImpl.findById
return bd(() -> usuarioDAO.findById(idUsuario), "No se pudo recuperar el usuario");
```

---

### M9 · MEDIO — El hilo de correo no se detiene al replegar la aplicación

**Ubicación:** `reuse-integraciones/.../correo/ServicioCorreo.java:56`, `reuse-rest/.../CierrePoolListener.java`.

**Problema:** el `ExecutorService` es *daemon* (no bloquea el apagado del servidor), pero nunca se cierra. En cada redespliegue en GlassFish queda vivo un hilo que retiene el `ClassLoader` anterior: fuga de memoria (*Metaspace*) acumulativa.

**Solución recomendada:**

```java
// ServicioCorreo
public static synchronized void cerrar() {
    if (instancia != null) {
        instancia.envios.shutdown();
        try {
            instancia.envios.awaitTermination(5, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        instancia = null;
    }
}

// CierrePoolListener.contextDestroyed
ServicioCorreo.cerrar();
DBManager.cerrar();
```

---

### B1 · BAJO — CDN sin Subresource Integrity

**Ubicación:** `App.razor:8-9`. Si jsDelivr sirviera un archivo alterado, el navegador lo aplicaría sin comprobarlo.

```html
<link rel="stylesheet" href="https://cdn.jsdelivr.net/npm/bootstrap@5.3.3/dist/css/bootstrap.min.css"
      integrity="sha384-QWTKZyjpPEjISv5WaRU9OFeRpok6YctnYmDr5pNlyT2bRjXh0JMhjY6hW+ALEwIH" crossorigin="anonymous" />
```

*(Verificar el hash en la página oficial de Bootstrap; para `bootstrap-icons`, generarlo con `openssl dgst -sha384 -binary archivo | openssl base64 -A`.)* La alternativa es copiar ambos archivos a `wwwroot/lib`.

### B2 · BAJO — Mensajes de error poco amigables

**Ubicación:** `BaseBLImpl.java` (`"La cuenta del ... esta PENDIENTE_VERIFICACION; debe estar ACTIVA"`), `UsuarioBLImpl.java` (`"contrasena"`, `"esta SUSPENDIDA"`), `ImagenesRemotas.java` (repite la URL y el código HTTP). El usuario ve nombres de enum en mayúsculas y textos sin tildes. Conviene centralizar los textos (por ejemplo, un `Mensajes.properties` en UTF-8) y traducir los estados: `"tu cuenta aún no ha sido verificada"`.

### B3 · BAJO — Error informado después de un `commit` exitoso

**Ubicación:** `ReporteUsuarioBLImpl.java:122-155` (y el mismo patrón en `ReporteAnuncioBLImpl`). Las notificaciones y `texto(reporte.getMotivo().name())` se ejecutan **dentro** del `try` después de `commit()`. Una `RuntimeException` en ese punto (por ejemplo, `getMotivo()` nulo) cae en el `catch` y se responde "No se pudo sancionar…" aunque la sanción ya quedó guardada. Mover las notificaciones fuera del bloque `try/catch`:

```java
boolean suspender;
int sanciones;
TransactionsManager.iniciar();
try {
    ...
    TransactionsManager.commit();
} catch (BLException e) { TransactionsManager.rollback(); throw e; }
  catch (SQLException | RuntimeException e) { ... }
notificarSancion(reporte, idDenunciado, sanciones, suspender);   // ya fuera de la transaccion
return suspender;
```

### B4 · BAJO — Longitud máxima de contraseña no validada en el frontend

**Ubicación:** `RecuperarContrasena.razor` (`CambioModelo.Nueva`) y el modelo de `Registro.razor`. El backend rechaza más de 72 caracteres, pero el formulario lo permite y el usuario recién se entera tras enviarlo. Agregar `[MaxLength(72, ErrorMessage = "La contraseña no puede superar 72 caracteres.")]`.

### B5 · BAJO — Los SP de listado devuelven el hash de la contraseña

**Ubicación:** `reuse_schema.sql:1120-1123` (`listar_usuarios`) y los SP de búsqueda de usuario que comparten el `mapear`. No llega al JSON, pero cada listado trae los hashes a memoria y a cualquier log o volcado. Dejar `contrasena` solo en `obtener_usuario_por_correo` (el único que la necesita para el login) y quitarla de los demás SELECT (en Java, leerla solo si la columna existe o con un mapeo separado).

### B6 · BAJO — Configuración de GlassFish versionada

**Ubicación:** `glassfish8/glassfish/domains/domain1/config/`. `domain.xml` aparece modificado en el árbol de trabajo, pero el diff solo reordena atributos: conviene descartarlo (`git restore`) para no ensuciar los commits. Como el dominio se comparte por el repositorio, verificar que la consola (puerto 4848) tenga contraseña (`asadmin change-admin-password`) y no sea accesible fuera de `localhost` en el despliegue. Con C2 sin corregir, la consola es alcanzable desde el propio backend.

---

## 3. Orden sugerido de corrección (antes de la entrega del Lab 12)

1. **C1** (al menos la mitigación de red y que el backend tome la identidad de una cabecera firmada) y **C2**: son las únicas que permiten a un tercero tomar el control de datos.
2. **A3 + A4**: dos clases nuevas (`ErrorGeneralMapper`, `catch` general en `PaginaBase`) que eliminan las caídas visibles durante la demo.
3. **A7 + A2**: cambios de pocas líneas que eliminan los envíos duplicados y la mitad de las llamadas REST.
4. **A1, M3, M4**: endurecen el flujo de recuperación que se mostrará en la presentación.
5. **A5, A6, M7**: rendimiento; importa más cuanto más datos y usuarios haya en la demo.
6. Medios y bajos restantes como limpieza.
