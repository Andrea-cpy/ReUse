package pe.edu.pucp.reuse.reportes;

import java.util.List;
import java.util.Map;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;

/**
 * C07 / RF-04: denuncias de usuarios y de anuncios.
 * GET /reportes/incidentes?tipo=USUARIO|ANUNCIO&amp;estado=PENDIENTE|SANCIONADO|DESESTIMADO
 * &amp;desde=yyyy-MM-dd&amp;hasta=yyyy-MM-dd&amp;administrador=ID (filtros vacios = todos).
 * Datos: call reporte_incidentes($P{tipo}, $P{estado_revision}, $P{fecha_inicio}, $P{fecha_fin}).
 */
@WebServlet(name = "ReporteIncidentes", urlPatterns = {"/reportes/incidentes"})
public class ReporteIncidentes extends ReporteServlet {
    private static final Map<String, String> TIPOS = Map.of(
            "USUARIO", "Usuario",
            "ANUNCIO", "Anuncio");
    private static final Map<String, String> ESTADOS = Map.of(
            "PENDIENTE", "Pendiente",
            "SANCIONADO", "Sancionado",
            "DESESTIMADO", "Desestimado");

    @Override
    protected String nombreReporte() {
        return "reportes/Reporte_Incidentes.jasper";
    }

    @Override
    protected String nombreArchivo() {
        return "reuse-incidentes";
    }

    @Override
    protected List<String> leerFiltros(HttpServletRequest request, Map<String, Object> parametros)
            throws FiltroInvalidoException {
        List<String> filtros = nuevosFiltros();
        parametros.put("tipo", opcion(request.getParameter("tipo"), TIPOS, "Tipo", filtros));
        parametros.put("estado_revision", opcion(request.getParameter("estado"), ESTADOS, "Estado de revisión", filtros));
        rangoFechas(request, parametros, "Registrados", filtros);
        return filtros;
    }
}
