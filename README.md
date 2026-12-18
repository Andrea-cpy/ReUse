# ReUse — Marketplace de materiales académicos PUCP

ReUse es una aplicación web donde los estudiantes de la PUCP compran, venden y reutilizan materiales académicos (libros, apuntes, instrumentos de dibujo, calculadoras, etc.). Cada usuario ingresa con su cuenta @pucp.edu.pe, publica anuncios, negocia por chat u ofertas y acuerda una cita de entrega en un punto del campus. Un panel de administración se encarga de la moderación.

El proyecto nació como capstone de **Ingeniería de Requisitos** y se construyó en **Programación 3 (1INF30)**, ciclo 2026-2.

---

## Funcionalidades principales

**Para estudiantes**

- Registro e ingreso con correo PUCP o con **Continuar con Google** (solo cuentas del dominio `pucp.edu.pe`), y recuperación de contraseña con código enviado al correo.
- Catálogo con búsqueda y filtros por texto, categoría, condición y rango de precio.
- Publicación de anuncios con hasta 5 fotos; archivar y republicar.
- Favoritos.
- Solicitud de chat al vendedor, mensajería y respuestas rápidas.
- Ofertas y contraofertas; al aceptar una oferta se abre la transacción.
- Citas de entrega en puntos del campus, confirmación de entrega por ambas partes y recordatorios de citas.
- Historial de compras y ventas, calificaciones y reputación separada como vendedor y como comprador.
- Insignias que se otorgan solas según la actividad del usuario.
- Bloqueo de usuarios y denuncias de usuarios o anuncios.

**Para administradores**

- Verificación, suspensión y reactivación de cuentas.
- Gestión de categorías, materiales, facultades, puntos de entrega e insignias.
- Revisión de denuncias (sancionar o desestimar), moderación de anuncios y suspensión automática de reincidentes.
- Resumen con totales del sistema y reportes en PDF (incidentes, transacciones y usuarios).

---

## Tecnologías

| Capa | Tecnología |
|---|---|
| Backend | Java 21, Maven multimódulo, Jakarta REST (JAX-RS), Jakarta CDI y Servlet |
| Servidor de aplicaciones | Eclipse GlassFish 8 |
| Base de datos | MySQL (esquema `reuse_db`, 26 tablas y procedimientos almacenados) |
| Acceso a datos | JDBC con `CallableStatement` y pool de conexiones HikariCP |
| Seguridad | Contraseñas con BCrypt; validación del ID token de Google con Nimbus JOSE + JWT |
| Integraciones | Jakarta Mail (envío de correos) |
| Reportes | JasperReports 7 (PDF) |
| Frontend | C# con Blazor Web App (.NET 10) y Bootstrap 5 |

---

## Arquitectura

El backend sigue una arquitectura por capas, y el frontend consume sus servicios REST:

```
Blazor (ReUseWeb)  ──HTTP/JSON──▶  reuse-rest  ──▶  reuse-negocio  ──▶  reuse-accesodatos  ──▶  MySQL
                                   (Resources,      (reglas de          (DAOs que llaman a
                                    DTOs, Mappers)   negocio, BL)        procedimientos)
```

| Módulo (`BackEnd/`) | Responsabilidad |
|---|---|
| `reuse-model` | Entidades del dominio y enums (`UsuarioPUCP`, `Anuncio`, `Oferta`, `Transaccion`, …) |
| `reuse-dbmanager` | `DBManager`: conexión a MySQL y pool de conexiones |
| `reuse-accesodatos` | DAOs y manejo de transacciones |
| `reuse-integraciones` | Validación del token de Google y envío de correos |
| `reuse-negocio` | Lógica de negocio (BL) y reglas de insignias con el patrón *Specification* |
| `reuse-rest` | API RESTful (`/api/v1`) empaquetada como `.war`, con manejo central de errores en JSON |
| `reuse-main` | Pruebas de consola de la capa de negocio |

---

## Estructura del repositorio

```
ReUse/
├── BackEnd/              Proyecto Java multimódulo (ver BackEnd/README.md)
├── FrontEnd/             Solución Blazor ReUseWeb (ver FrontEnd/README.md)
├── ScriptSQL/            reuse_schema.sql: crea la base, los procedimientos y datos de prueba
├── glassfish8/           Servidor GlassFish 8 que se usa en los laboratorios
├── Dependencias/         Repositorio Maven local entregado en el curso
└── AUDITORIA_LAB12.md    Revisión de código con hallazgos y mejoras pendientes
```

---

## Requisitos previos

- JDK 21 o superior (el `domain.xml` del GlassFish incluido apunta a un JDK 25; ajusta `java-home` si tu JDK está en otra ruta).
- Maven 3 o un IDE con soporte Maven (IntelliJ IDEA o NetBeans).
- MySQL 8.
- SDK de .NET 10 y una versión de Visual Studio compatible con .NET 10 (o solo la CLI `dotnet`).

---

## Cómo ejecutarlo

1. **Base de datos.** Ejecuta completo `ScriptSQL/reuse_schema.sql` en MySQL. Crea el esquema `reuse_db`, sus procedimientos almacenados y datos de prueba.

2. **Conexión.** En `BackEnd/reuse-dbmanager/src/main/resources/`, copia `db.properties.example` como `db.properties` y completa tus datos:

   ```properties
   servidor=<host>
   puerto=<puerto>
   esquema=reuse_db
   usuario=<usuario>
   password=<contraseña>
   ```

   `db.properties` está en `.gitignore`: no lo subas al repositorio.

3. **Correo (opcional).** Para enviar el código de recuperación de contraseña, copia `correo.properties.example` como `correo.properties` en `BackEnd/reuse-integraciones/src/main/resources/` y completa los datos SMTP. Sin este archivo, el código solo queda en el log del servidor.

4. **Compilar el backend.**

   ```bash
   cd BackEnd
   mvn clean install
   ```

   Se genera `reuse-rest/target/reuse-rest.war`.

5. **Desplegar.** Despliega `reuse-rest.war` en el GlassFish de la carpeta `glassfish8` (desde el IDE o copiándolo a `glassfish8/glassfish/domains/domain1/autodeploy`). Comprueba que responde:

   ```
   http://localhost:8080/reuse-rest/api/v1/categorias
   ```

6. **Frontend.** Abre `FrontEnd/ReUseWeb.sln` en Visual Studio y ejecuta con F5, o desde la terminal:

   ```bash
   dotnet run --project FrontEnd/ReUseWeb --launch-profile http
   ```

   La aplicación abre en `http://localhost:5180`. Si el backend usa otra URL, cámbiala en `FrontEnd/ReUseWeb/appsettings.json` → `RestApi:BaseUrl`.

Los usuarios de prueba que crea el script están descritos en `BackEnd/README.md`.

---

## Estado del proyecto

- Backend con los 18 requerimientos funcionales del alcance del curso integrados en la API REST.
- Frontend Blazor conectado a la API para la mayoría de pantallas.
- `AUDITORIA_LAB12.md` documenta mejoras pendientes. La más importante: la API REST todavía no autentica cada petición, así que el proyecto es académico y no está listo para producción.

---

## Equipo

Equipo **Erasmolovers** · Programación 3 (1INF30) · Pontificia Universidad Católica del Perú (PUCP), 2026-2.

| Integrante | GitHub |
|---|---|
| Andre Bardales | [@ABard11](https://github.com/ABard11) |
| Joao Evaristo | - |
| Ludwing Gonzales | - |
| Andrea Díaz | [@Andrea-cpy](https://github.com/Andrea-cpy) |
| Juan Antonio Gastelo | [@juan-gastelo](https://github.com/juan-gastelo) |
| Fabricio De La Cruz | [@elJamonxD](https://github.com/elJamonxD) |

Repositorio original: [Andrea-cpy/ReUse](https://github.com/Andrea-cpy/ReUse)
