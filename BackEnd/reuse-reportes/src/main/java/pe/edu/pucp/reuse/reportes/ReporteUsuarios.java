package pe.edu.pucp.reuse.reportes;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import pe.edu.pucp.reuse.dao.FacultadDAO;
import pe.edu.pucp.reuse.dao.impl.FacultadDAOImpl;
import pe.edu.pucp.reuse.modelo.academico.Facultad;
import pe.edu.pucp.reuse.modelo.moderacion.ReglaReincidencia;

/**
 * C07 / RF-13 / RF-18: reputacion, reportes recibidos y sanciones de los estudiantes.
 * GET /reportes/usuarios?estado=ACTIVA|SUSPENDIDA|PENDIENTE_VERIFICACION&amp;facultad=ID
 * &amp;administrador=ID (filtros vacios = todos).
 * Datos: call reporte_usuarios($P{estado_cuenta}, $P{id_facultad}, $P{dias_ventana}).
 */
@WebServlet(name = "ReporteUsuarios", urlPatterns = {"/reportes/usuarios"})
public class ReporteUsuarios extends ReporteServlet {
    private static final Map<String, String> ESTADOS = Map.of(
            "ACTIVA", "Activa",
            "SUSPENDIDA", "Suspendida",
            "PENDIENTE_VERIFICACION", "Pendiente de verificación");

    @Override
    protected String nombreReporte() {
        return "reportes/Reporte_Usuarios.jasper";
    }

    @Override
    protected String nombreArchivo() {
        return "reuse-usuarios";
    }

    @Override
    protected List<String> leerFiltros(HttpServletRequest request, Map<String, Object> parametros)
            throws FiltroInvalidoException, SQLException {
        List<String> filtros = nuevosFiltros();
        parametros.put("estado_cuenta", opcion(request.getParameter("estado"), ESTADOS, "Estado de cuenta", filtros));
        parametros.put("id_facultad", facultad(request.getParameter("facultad"), filtros));
        // L12-07: el mismo umbral de RF-13 que aplica la capa de negocio (ReglaReincidencia).
        parametros.put("sanciones_para_suspender", ReglaReincidencia.SANCIONES_PARA_SUSPENDER);
        parametros.put("dias_ventana", ReglaReincidencia.DIAS_VENTANA);
        return filtros;
    }

    // Solo se acepta el id de una facultad activa; en el PDF se muestra su nombre.
    private static Integer facultad(String valor, List<String> filtros) throws FiltroInvalidoException, SQLException {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        int idFacultad;
        try {
            idFacultad = Integer.parseInt(valor.trim());
        } catch (NumberFormatException ex) {
            throw new FiltroInvalidoException("El filtro «Facultad» no tiene un valor válido.");
        }
        FacultadDAO facultadDAO = new FacultadDAOImpl();
        Facultad facultad = facultadDAO.findById(idFacultad);
        if (facultad == null || !facultad.isActivo()) {
            throw new FiltroInvalidoException("El filtro «Facultad» no tiene un valor válido.");
        }
        filtros.add("Facultad: " + facultad.getNombre());
        return idFacultad;
    }
}
