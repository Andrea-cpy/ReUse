package pe.edu.pucp.reuse.reportes;

import java.util.List;
import java.util.Map;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;

/**
 * C07 / RF-15: historial de transacciones con sus montos.
 * GET /reportes/transacciones?estado=EN_NEGOCIACION|CITA_CONFIRMADA|COMPLETADA|CANCELADA
 * &amp;desde=yyyy-MM-dd&amp;hasta=yyyy-MM-dd&amp;administrador=ID (filtros vacios = todos).
 * Datos: call reporte_transacciones($P{estado}, $P{fecha_inicio}, $P{fecha_fin}).
 */
@WebServlet(name = "ReporteTransacciones", urlPatterns = {"/reportes/transacciones"})
public class ReporteTransacciones extends ReporteServlet {
    private static final Map<String, String> ESTADOS = Map.of(
            "EN_NEGOCIACION", "En negociación",
            "CITA_CONFIRMADA", "Cita confirmada",
            "COMPLETADA", "Completada",
            "CANCELADA", "Cancelada");

    @Override
    protected String nombreReporte() {
        return "reportes/Reporte_Transacciones.jasper";
    }

    @Override
    protected String nombreArchivo() {
        return "reuse-transacciones";
    }

    @Override
    protected List<String> leerFiltros(HttpServletRequest request, Map<String, Object> parametros)
            throws FiltroInvalidoException {
        List<String> filtros = nuevosFiltros();
        parametros.put("estado", opcion(request.getParameter("estado"), ESTADOS, "Estado", filtros));
        rangoFechas(request, parametros, "Iniciadas", filtros);
        return filtros;
    }
}
