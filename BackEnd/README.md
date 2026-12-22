# ReUse — Backend Java (versión final: 18 de 18 RF integrados)

Marketplace de materiales académicos entre estudiantes PUCP. Equipo **Erasmolovers** · Programación 3 (1INF30).

## Módulos (Maven multi-módulo)

| Módulo | Capa | Qué contiene |
|---|---|---|
| `reuse-model` | Dominio | Entidades y enums (`UsuarioPUCP`, `Anuncio`, `Oferta`, `Transaccion`, …) |
| `reuse-dbmanager` | Conexión | `DBManager` (singleton, lee `db.properties`) |
| `reuse-accesodatos` | Datos | DAOs que llaman a los procedimientos almacenados |
| `reuse-integraciones` | Integraciones | Comunicación con sistemas externos: validación del token de Google y envío de correos (Jakarta Mail) |
| `reuse-negocio` | Negocio | BL con todas las reglas (`BLException`, BCrypt, transacciones) |
| `reuse-main` | Pruebas | `Principal`: pruebas de consola de la BL |
| **`reuse-rest`** (nuevo) | **Servicios web** | API RESTful con Jakarta REST (war) que consume el frontend Blazor |
| **`reuse-reportes`** | **Reportes PDF** | War aparte con un servlet por reporte (JasperReports 7.0.6); el `.jrxml` llama a un procedimiento almacenado |

`reuse-rest` sigue el patrón de la sesión de clase: por entidad hay un **DTO** (`rest/dto`), un **Mapper** modelo ↔ DTO (`rest/mapper`) y un **Resource** (`rest/*Resource.java`). Los errores de negocio se convierten en JSON en un solo lugar (`rest/error/BLExceptionMapper`): regla incumplida → **400**, falla de base de datos → **500**, siempre como `{"error": "mensaje", "idSolicitud": "…"}` (el id se registra en el log del servidor: RNF-06).

## Cómo desplegar

1. **Base de datos**: ejecutar completo `ScriptSQL/reuse_schema.sql` (en la raíz del repo; crea tablas, procedimientos y datos de prueba).
2. **Conexión**: copiar `reuse-dbmanager/src/main/resources/db.properties.example` como `db.properties` en la misma carpeta y completar sus datos (ese archivo está en `.gitignore`).
3. **Compilar**: en IntelliJ IDEA, abrir la carpeta `BackEnd` y hacer *Clean and Build* del proyecto padre `ReUse` (o `mvn clean install` dentro de `BackEnd`). Se generan dos war: `reuse-rest/target/reuse-rest.war` y `reuse-reportes/target/reuse-reportes.war`.
4. **Desplegar**: usar el GlassFish 8.0.5 del laboratorio que está en la carpeta `glassfish8` del repo y desplegar **los dos war** en el mismo servidor. En NetBeans: *Services → Servers → Add Server → GlassFish* apuntando a esa carpeta, y luego *Run* sobre `reuse-rest` y sobre `reuse-reportes`. También se pueden copiar ambos war a `glassfish8/glassfish/domains/domain1/autodeploy`, o desde la consola de administración (`http://localhost:4848` → *Applications → Deploy*). Su `domain.xml` espera el JDK en `C:\Program Files\Java\jdk-25.0.4`; si su JDK está en otra ruta, cambien `java-home` en `glassfish8/glassfish/domains/domain1/config/domain.xml`.
5. **Clave del servicio (obligatoria)**: `reuse-rest` y `reuse-reportes` solo atienden peticiones que traen la cabecera `X-ReUse-Clave` con la clave compartida; sin ella responden **401**, y si el servidor no tiene clave, **503**. Así nadie puede usar la API directamente por el puerto 8080. La clave (32 caracteres o más) va fuera del repositorio: variable de entorno `REUSE_API_CLAVE` del proceso de GlassFish, o propiedad de la JVM `-Dreuse.api.clave=...` (`asadmin create-jvm-options "-Dreuse.api.clave=SU_CLAVE"` y reiniciar el dominio). ReUseWeb debe tener la misma clave en `RestApi:Clave` (ver `FrontEnd/README.md`). Para generar una en PowerShell (64 caracteres hexadecimales): `$b = New-Object byte[] 32; [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b); ($b | ForEach-Object { $_.ToString("x2") }) -join ""`.
6. **Probar**: en PowerShell, `Invoke-RestMethod http://localhost:8080/reuse-rest/api/v1/categorias -Headers @{ "X-ReUse-Clave" = "SU_CLAVE" }` → debe devolver las categorías (sin la cabecera, 401). Los reportes se prueban desde ReUseWeb, en *Admin → Reportes*.

URL base: **`http://localhost:8080/reuse-rest/api/v1`** (es la que usa el frontend en `appsettings.json` → `RestApi:BaseUrl`).
Reportes: **`http://localhost:8080/reuse-reportes/reportes`** (`appsettings.json` → `Reportes:BaseUrl`).

## Reportes PDF (`reuse-reportes`)

Siguen el estándar del curso (sesión 22): un `HttpServlet` por reporte lee los filtros de la *query string*, arma
el `Map` de parámetros, toma una conexión con `DBManager.getInstance().getConnection()` y llena el `.jasper`, cuyo
`.jrxml` llama a un procedimiento almacenado (un parámetro `NULL` significa "sin filtro"). La respuesta es
`application/pdf` y el frontend la abre en otra pestaña.

| Servlet | URL | Filtros | Procedimiento |
|---|---|---|---|
| `ReporteIncidentes` | `/reportes/incidentes` | `tipo` (USUARIO, ANUNCIO), `estado` (PENDIENTE, SANCIONADO, DESESTIMADO), `desde`, `hasta` | `reporte_incidentes` |
| `ReporteTransacciones` | `/reportes/transacciones` | `estado` (EN_NEGOCIACION, CITA_CONFIRMADA, COMPLETADA, CANCELADA), `desde`, `hasta` | `reporte_transacciones` |
| `ReporteUsuarios` | `/reportes/usuarios` | `estado` (ACTIVA, PENDIENTE_VERIFICACION, SUSPENDIDA), `facultad` (id) | `reporte_usuarios` |

- Todos piden `administrador=ID` (un administrador activo; su nombre sale en el PDF). Las fechas van como `yyyy-MM-dd`.
- El navegador no llama a estos servlets: ReUseWeb los pide en `/reportes-pdf/{reporte}` (solo con rol administrador),
  pone el `administrador` de la sesión y envía la clave del servicio (`X-ReUse-Clave`). En EC2 el puerto 8080 de
  GlassFish puede quedar cerrado además.
- Los `.jasper` traen clases compiladas con **Java 25**: GlassFish debe correr con JDK 25.
- Un filtro con un valor desconocido o un rango con «desde» posterior a «hasta» responde **400** con el motivo.
- Diseños en `reuse-reportes/src/main/resources/reportes/*.jrxml` (Jaspersoft Studio 7) junto a su `.jasper`
  compilado; **si se modifica un `.jrxml`, hay que volver a compilarlo** (en Jaspersoft Studio: *Compile Report*)
  y subir el `.jasper` nuevo. El logo es `src/main/resources/imagenes/reuse-logo.png` (parámetro `logo`).
- `reuse-reportes` usa el mismo `db.properties` de `reuse-dbmanager` (va dentro de su jar).

## Usuarios de prueba

Todos usan la contraseña **`Demo1234`** (en la base solo se guarda su hash BCrypt).

| Correo | Nombre | Estado | Para probar |
|---|---|---|---|
| `a20260001@pucp.edu.pe` | Ana Torres | ACTIVA | Compradora / vendedora |
| `a20260002@pucp.edu.pe` | Bruno Ramos | ACTIVA | Comprador |
| `a20260003@pucp.edu.pe` | Carla López | ACTIVA | Compradora |
| `a20260004@pucp.edu.pe` | Diego Mendoza | ACTIVA | Vendedor (tiene anuncios DISPONIBLE) |
| `a20260005@pucp.edu.pe` | Elena Castro | PENDIENTE_VERIFICACION | El login se rechaza hasta que un admin la verifique |
| `a20260006@pucp.edu.pe` | Fabián León | SUSPENDIDA | El login se rechaza y muestra el motivo de la suspensión |
| `admin.demo@pucp.edu.pe` | Admin Prueba | ACTIVA + administrador | Panel de administración |
| `a20260008@pucp.edu.pe` | Rodrigo Rivas | ACTIVA | Reincidente: 3 sanciones recientes y 1 reporte pendiente; al sancionarlo se suspende (RF-13) |

Detalle de cada usuario: `docs/usuarios.txt`.

## Endpoints

| Requerimiento | Método y ruta | Regla principal en la BL |
|---|---|---|
| RF-01 Login | `POST /auth/login` | BCrypt; cuenta ACTIVA; devuelve `administrador` |
| RF-01 Usuarios | `GET /usuarios`, `GET /usuarios/{id}`, `POST /usuarios`, `PUT /usuarios/{id}`, `PUT /usuarios/{id}/contrasena` | Código de 8 dígitos, correo @pucp.edu.pe, sin duplicados, contraseña ≥ 8 |
| RF-01 Estado de cuenta | `PUT /usuarios/{id}/verificar` · `/suspender` (cuerpo `{"motivo"}`, obligatorio) · `/reactivar` | Transiciones válidas de `EstadoCuenta`; el motivo se muestra al intentar iniciar sesión (código de error `CUENTA_SUSPENDIDA`) |
| Listas | `GET /facultades`, `GET /facultades/{id}/carreras`, `GET /materiales` | — |
| RF-02 Anuncios | `GET /anuncios?texto=&categoria=&condicion=&precioMin=&precioMax=&excluirUsuario=` · `GET /anuncios?vendedor=` · `GET/POST/PUT/DELETE /anuncios[/{id}]` · `PUT /anuncios/{id}/archivar?vendedor=` · `/republicar?vendedor=` | Precio > 0, material existente, no borrar con transacciones, solo el vendedor cambia el estado |
| RF-02 Fotos | En `POST/PUT /anuncios`, campo `imagenes`: lista de enlaces directos en orden (la primera es la portada) | `ImagenesRemotas` descarga cada enlace: JPG, PNG o WEBP, hasta 5 MB, máximo 5 por anuncio. ReUse no guarda archivos |
| RF-05 Puntos de entrega | `GET/POST/PUT/DELETE /puntos-entrega[/{id}]` | No eliminar con citas pendientes |
| RF-06 Categorías | `GET/POST/PUT/DELETE /categorias[/{id}]` | No eliminar con materiales asociados |
| RF-07 Favoritos | `GET /favoritos?usuario=`, `POST /favoritos`, `DELETE /favoritos/{id}` | Sin duplicados; no el propio anuncio |
| RF-09 Solicitar chat | `POST /chats`, `PUT /chats/{id}/aceptar` · `/rechazar` · `/cerrar`, `GET /chats?usuario=`, `GET /chats/{id}` | Anuncio DISPONIBLE, sin bloqueo, una solicitud abierta por anuncio |
| RF-08 Chatear | `GET /chats/{id}/mensajes`, `POST /chats/{id}/mensajes` | Chat ACTIVO y emisor participante |
| RF-16 Respuestas rápidas | `GET /respuestas-rapidas?creador=`, `POST`, `PUT /{id}`, `DELETE /{id}`, `POST /chats/{id}/respuestas-rapidas/{idRespuesta}?emisor=` | Solo respuestas propias |
| RF-17 Ofertas | `GET /ofertas?comprador=`, `GET /anuncios/{id}/ofertas`, `POST /ofertas`, `DELETE /ofertas/{id}`, `PUT /ofertas/{id}/aceptar` · `/rechazar` · `/contraoferta` · `/contraoferta/aceptar` · `/contraoferta/rechazar` | Aceptar abre la transacción y rechaza las demás pendientes; contraoferta > monto ofrecido y ≤ precio |
| RF-15 Historial | `GET /transacciones?usuario=`, `GET /transacciones/{id}` | Compras y ventas del usuario |
| RF-03 Citas | `POST /citas`, `PUT /citas/{id}`, `DELETE /citas/{id}`, `GET /transacciones/{id}/cita`, `PUT /transacciones/{id}/confirmar-cita` | Fecha futura, punto activo; al confirmar, el anuncio pasa a RESERVADO |
| RF-03 Reprogramar y cancelar cita | `PUT /citas/{id}/reprogramar?usuario=` (cuerpo `{idPuntoEntrega, fechaHora, motivo}`) · `PUT /citas/{id}/cancelar?usuario=` (cuerpo `{motivo}`, obligatorio) | Cita PROPUESTA o CONFIRMADA y con fecha futura; solo comprador o vendedor. Reprogramar: la cita vuelve a PROPUESTA y la transacción a EN_NEGOCIACION. Cancelar: el anuncio reservado vuelve a DISPONIBLE. Mensaje en el chat y aviso a la contraparte |
| RF-11 Confirmar entrega | `PUT /transacciones/{id}/confirmar-entrega?usuario=`, `PUT /transacciones/{id}/cancelar?usuario=` | Cada parte confirma una vez; con ambas, COMPLETADA y anuncio VENDIDO (con rollback). Solo el comprador o el vendedor cancelan |

Las fechas viajan como texto ISO (`2026-11-12T12:30`) y los enums como su nombre (`DISPONIBLE`).

### Endpoints agregados en el Lab 12

| Requerimiento | Método y ruta | Regla principal en la BL |
|---|---|---|
| RF-01 Recuperar contraseña | `POST /auth/recuperar` `{correo}` · `POST /auth/restablecer` `{correo, codigo, contrasenaNueva}` | Código de 6 dígitos (hash BCrypt), 15 min, 5 intentos, un solo uso. Misma respuesta exista o no la cuenta. El código se envía al correo PUCP (`reuse-integraciones/.../correo.properties`, ver `correo.properties.example`); sin correo configurado, solo queda en el `server.log` de GlassFish (nunca en la respuesta) |
| RF-04 Denuncias | `GET /denuncias?tipo=&estado=&denunciante=`, `GET /denuncias/{id}`, `POST /denuncias/usuarios`, `POST /denuncias/anuncios`, `PUT /denuncias/{id}/sancionar?administrador=` · `/desestimar?administrador=` | Solo un administrador activo resuelve; solo reportes PENDIENTE; se notifica al denunciante |
| RF-04 Reportes PDF (JasperReports) | En el war `reuse-reportes` (ver "Reportes PDF") | Un servlet por reporte, con filtros |
| RF-10 Bloqueos | `GET /bloqueos?usuario=`, `GET /bloqueos/entre?usuarioA=&usuarioB=`, `POST /bloqueos`, `PUT /bloqueos/{id}/desbloquear` | Cierra los chats con `bloquear_chats_entre` en la misma transacción; oculta los anuncios en ambos sentidos y bloquea chats y ofertas |
| RF-12 Recordatorios | `GET /notificaciones?usuario=`, `PUT /notificaciones/{id}/leer`, `PUT /notificaciones/leer-todas?usuario=`, `GET /notificaciones/recordatorios?usuario=&horas=24` | Citas CONFIRMADAS en las próximas horas (1–168); deja un RECORDATORIO_CITA por cita, sin duplicar |
| RF-13 Reincidentes | `PUT /denuncias/{id}/sancionar` (campo `cuentaSuspendida`), `GET /usuarios/{id}/sanciones` | Con 4 sanciones en 90 días (`ReglaReincidencia` en `reuse-model`, `contar_sanciones_recientes`) la cuenta pasa a SUSPENDIDA en la misma transacción, con el motivo automático |
| RF-14 Moderación de anuncios | `GET /anuncios?todos=true`, `PUT /anuncios/{id}/moderar?accion=OBSERVAR\|HABILITAR\|ARCHIVAR` | Un reporte por contenido prohibido deja el anuncio OBSERVADO; con otros motivos sigue visible con `enRevision = true` («Reportado · en revisión»). Sancionar lo ARCHIVA (borrado lógico); desestimar quita la etiqueta y, si lo había ocultado, lo vuelve DISPONIBLE |
| RF-15 Calificar desde el historial | `GET /calificaciones?calificado=` · `?calificador=`, `POST /calificaciones` | Solo transacciones COMPLETADAS, 1–5, una vez por parte; recalcula la reputación (`recalcular_reputacion`) |
| RF-18 Reputación e insignias | `GET /usuarios/{id}/reputacion`, `GET /usuarios/{id}/insignias`, `POST /usuarios/{id}/insignias/evaluar`, `GET/POST/PUT/DELETE /insignias[/{id}]` | Patrón *Specification* (`bl/insignias`): cada insignia es la conjunción de sus reglas; se evalúa sola al calificar y al completar una venta |

## Reputación separada (observación del Lab 9)

La tabla `usuario` ya no tiene una sola columna `reputacion`: ahora tiene `reputacion_vendedor` (promedio de las
calificaciones `COMPRADOR_A_VENDEDOR` recibidas) y `reputacion_comprador` (promedio de las `VENDEDOR_A_COMPRADOR`).
El procedimiento `recalcular_reputacion` actualiza las dos, y viajan así hasta Java (`UsuarioPUCP`), el DTO y Blazor.
Hay que volver a ejecutar el script completo para tener el cambio.

## Cambios en las capas existentes (Lab 11)

- `AnuncioBL`: `listarPorVendedor`, `buscar` (filtros del catálogo), `archivar`, `republicar`.
- `POST /anuncios` acepta las fotos como URLs en `imagenes`; `rest/ImagenesRemotas` descarga cada una para registrar su peso y formato reales, y la BL las guarda junto con el anuncio en una sola transacción (máx. 5, hasta 5 MB, jpg/png/webp).
- `UsuarioBL.iniciarSesion` rechaza también las cuentas `PENDIENTE_VERIFICACION` (antes solo las `SUSPENDIDA`).
- `OfertaBL`: `listarPorComprador`, `contraofertar`, `responderContraoferta`.
- `TransaccionBL.listarPorUsuario` y `CanalChatBL.listarPorUsuario` (como comprador o vendedor).
- `DBManager.getConnection` carga el driver de MySQL de forma explícita (necesario dentro de GlassFish).
