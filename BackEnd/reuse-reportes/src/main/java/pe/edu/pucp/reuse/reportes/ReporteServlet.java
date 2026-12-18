package pe.edu.pucp.reuse.reportes;

import java.awt.Image;
import java.io.ByteArrayOutputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.logging.Level;
import java.util.logging.Logger;

import javax.imageio.ImageIO;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import net.sf.jasperreports.engine.JRException;
import net.sf.jasperreports.engine.JRParameter;
import net.sf.jasperreports.engine.JasperExportManager;
import net.sf.jasperreports.engine.JasperFillManager;
import net.sf.jasperreports.engine.JasperPrint;
import pe.edu.pucp.reuse.dao.AdministradorDAO;
import pe.edu.pucp.reuse.dao.impl.AdministradorDAOImpl;
import pe.edu.pucp.reuse.db.DBManager;
import pe.edu.pucp.reuse.modelo.HoraPeru;
import pe.edu.pucp.reuse.modelo.usuarios.AdministradorPUCP;

/**
 * C07: base comun de los servlets de reportes (estandar del curso, sesion 22).
 * Cada subclase lee y valida sus filtros de la query string; esta clase agrega el logo, quien lo
 * genero (?administrador=ID) y la fecha, llena el .jasper con la conexion de DBManager (el .jrxml
 * llama al procedimiento almacenado) y devuelve el PDF.
 */
public abstract class ReporteServlet extends HttpServlet {
    private static final Logger LOG = Logger.getLogger(ReporteServlet.class.getName());
    private static final String NOMBRE_LOGO = "imagenes/reuse-logo.png";
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final ZoneId ZONA = HoraPeru.ZONA_PERU;

    static {
        // Los reportes se generan en el servidor, sin pantalla.
        System.setProperty("java.awt.headless", "true");
    }

    /** Ruta del .jasper en el classpath, p. ej. "reportes/Reporte_Transacciones.jasper". */
    protected abstract String nombreReporte();

    /** Nombre del archivo PDF sin extension. */
    protected abstract String nombreArchivo();

    /**
     * Valida los filtros de la solicitud, los agrega a 'parametros' (null = sin filtro) y
     * devuelve la descripcion en texto legible de cada filtro aplicado.
     */
    protected abstract List<String> leerFiltros(HttpServletRequest request, Map<String, Object> parametros)
            throws FiltroInvalidoException, SQLException;

    protected void processRequest(HttpServletRequest request, HttpServletResponse response) throws IOException {
        Map<String, Object> parametros = new HashMap<>();
        try {
            List<String> filtros = leerFiltros(request, parametros);
            parametros.put("filtros", filtros.isEmpty() ? "Sin filtros (todos los registros)" : String.join(" · ", filtros));
            parametros.put("generado_por", nombreAdministrador(request.getParameter("administrador")));
        } catch (FiltroInvalidoException ex) {
            response.sendError(HttpServletResponse.SC_BAD_REQUEST, ex.getMessage());
            return;
        } catch (SQLException ex) {
            LOG.log(Level.SEVERE, "No se pudieron validar los filtros del reporte " + nombreArchivo(), ex);
            response.sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "No se pudo generar el reporte.");
            return;
        }
        parametros.put("fecha_generacion", LocalDateTime.now(ZONA).format(FECHA_HORA));
        // P-01: las fechas del reporte se formatean en hora de Peru aunque GlassFish este en UTC.
        parametros.put(JRParameter.REPORT_TIME_ZONE, TimeZone.getTimeZone(ZONA));
        parametros.put(JRParameter.REPORT_LOCALE, Locale.forLanguageTag("es-PE"));
        parametros.put("logo", leerLogo());

        try (InputStream reporte = getClass().getClassLoader().getResourceAsStream(nombreReporte());
             Connection conn = DBManager.getInstance().getConnection()) {
            if (reporte == null) {
                throw new FileNotFoundException("No se encontro el reporte: " + nombreReporte());
            }
            JasperPrint jp = JasperFillManager.fillReport(reporte, parametros, conn);
            // Se arma en memoria para poder responder un error si algo falla a mitad del llenado.
            ByteArrayOutputStream pdf = new ByteArrayOutputStream();
            JasperExportManager.exportReportToPdfStream(jp, pdf);
            response.setContentType("application/pdf");
            response.setHeader("Content-Disposition", "inline; filename=\"" + nombreArchivo() + "-"
                    + LocalDate.now(ZONA).format(DateTimeFormatter.BASIC_ISO_DATE) + ".pdf\"");
            response.setContentLength(pdf.size());
            pdf.writeTo(response.getOutputStream());
        } catch (SQLException | JRException | IOException ex) {
            LOG.log(Level.SEVERE, "No se pudo generar el reporte " + nombreArchivo(), ex);
            response.sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "No se pudo generar el reporte.");
        }
    }

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        processRequest(request, response);
    }

    // ---------------------------------------------------------------- utilitarios de filtros

    /**
     * Valor de un filtro de lista: null si viene vacio (sin filtro); si no esta entre los
     * permitidos (clave = valor que espera el procedimiento, valor = texto legible) se rechaza.
     */
    protected static String opcion(String valor, Map<String, String> permitidos, String etiqueta,
                                   List<String> filtros) throws FiltroInvalidoException {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        String clave = valor.trim().toUpperCase();
        if (!permitidos.containsKey(clave)) {
            throw new FiltroInvalidoException("El filtro «" + etiqueta + "» no tiene un valor válido.");
        }
        filtros.add(etiqueta + ": " + permitidos.get(clave));
        return clave;
    }

    /** Rango de fechas (yyyy-MM-dd); cada extremo es opcional. Pone fecha_inicio y fecha_fin. */
    protected static void rangoFechas(HttpServletRequest request, Map<String, Object> parametros,
                                      String etiqueta, List<String> filtros) throws FiltroInvalidoException {
        LocalDate desde = fecha(request.getParameter("desde"));
        LocalDate hasta = fecha(request.getParameter("hasta"));
        if (desde != null && hasta != null && desde.isAfter(hasta)) {
            throw new FiltroInvalidoException("La fecha «desde» no puede ser posterior a la fecha «hasta».");
        }
        // P-01: LocalDate viaja tal cual al procedimiento (java.sql.Date se convertiria con la zona del reporte).
        parametros.put("fecha_inicio", desde);
        parametros.put("fecha_fin", hasta);
        if (desde != null && hasta != null) {
            filtros.add(etiqueta + " del " + desde.format(FECHA) + " al " + hasta.format(FECHA));
        } else if (desde != null) {
            filtros.add(etiqueta + " desde el " + desde.format(FECHA));
        } else if (hasta != null) {
            filtros.add(etiqueta + " hasta el " + hasta.format(FECHA));
        }
    }

    /** Lista de filtros vacia que cada subclase va llenando. */
    protected static List<String> nuevosFiltros() {
        return new ArrayList<>();
    }

    private static LocalDate fecha(String valor) throws FiltroInvalidoException {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(valor.trim());
        } catch (DateTimeParseException ex) {
            throw new FiltroInvalidoException("Las fechas del reporte no tienen un formato válido.");
        }
    }

    // Solo un administrador activo genera reportes; su nombre aparece en el PDF.
    private static String nombreAdministrador(String valor) throws FiltroInvalidoException, SQLException {
        int idAdministrador;
        try {
            idAdministrador = Integer.parseInt(valor == null ? "" : valor.trim());
        } catch (NumberFormatException ex) {
            throw new FiltroInvalidoException("Solo un administrador puede generar este reporte.");
        }
        AdministradorDAO administradorDAO = new AdministradorDAOImpl();
        AdministradorPUCP administrador = administradorDAO.findById(idAdministrador);
        if (administrador == null || !administrador.isActivo()) {
            throw new FiltroInvalidoException("Solo un administrador puede generar este reporte.");
        }
        return administrador.getNombreCompleto();
    }

    private Image leerLogo() throws IOException {
        try (InputStream logo = getClass().getClassLoader().getResourceAsStream(NOMBRE_LOGO)) {
            return logo == null ? null : ImageIO.read(logo);
        }
    }

    /** Filtro con un valor que no se acepta: se responde 400 con el mensaje. */
    protected static class FiltroInvalidoException extends Exception {
        public FiltroInvalidoException(String mensaje) {
            super(mensaje);
        }
    }
}
