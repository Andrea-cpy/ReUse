package pe.edu.pucp.reuse.rest.error;

import java.util.Map;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

import jakarta.ws.rs.NotAcceptableException;
import jakarta.ws.rs.NotAllowedException;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.NotSupportedException;
import jakarta.ws.rs.ProcessingException;
import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;

/**
 * C12: cualquier error que no sea de negocio (BLExceptionMapper) ni un dato invalido
 * (EntradaInvalidaMapper) tambien responde {"error", "idSolicitud"} en espanol, en lugar de la
 * pagina HTML de GlassFish o un texto en ingles: ruta inexistente (404), metodo no permitido (405),
 * formato no soportado (415/406), JSON mal formado (400) o una falla inesperada (500).
 * El detalle tecnico solo va al log, con el idSolicitud para ubicarlo.
 */
@Provider
public class ErrorGeneralMapper implements ExceptionMapper<Exception> {
    private static final Logger LOG = Logger.getLogger(ErrorGeneralMapper.class.getName());
    private static final String FORMATO_INVALIDO = "El formato de los datos enviados no es válido.";

    @Override
    public Response toResponse(Exception ex) {
        String idSolicitud = UUID.randomUUID().toString();
        int estado;
        String mensaje;
        if (ex instanceof NotFoundException) {
            estado = 404;
            mensaje = "No se encontró lo que buscas.";
        } else if (ex instanceof NotAllowedException) {
            estado = 405;
            mensaje = "Esta operación no está permitida.";
        } else if (ex instanceof NotSupportedException || ex instanceof NotAcceptableException) {
            estado = ((WebApplicationException) ex).getResponse().getStatus();
            mensaje = FORMATO_INVALIDO;
        } else if (ex instanceof ProcessingException || esErrorDeJson(ex)) {
            estado = 400;
            mensaje = FORMATO_INVALIDO;
        } else if (ex instanceof WebApplicationException wae && wae.getResponse().getStatus() < 500) {
            estado = wae.getResponse().getStatus();
            mensaje = "No se pudo procesar la solicitud. Revisa los datos e inténtalo de nuevo.";
        } else {
            estado = 500;
            mensaje = "Ocurrió un error inesperado. Inténtalo de nuevo.";
        }
        LOG.log(estado >= 500 ? Level.SEVERE : Level.INFO, "[" + idSolicitud + "] " + ex, ex);
        return Response.status(estado)
                .type(MediaType.APPLICATION_JSON)
                .entity(Map.of("error", mensaje, "idSolicitud", idSolicitud))
                .build();
    }

    // JSON mal formado: la causa es una excepcion de JSON-B o del parser de JSON.
    private static boolean esErrorDeJson(Throwable ex) {
        for (Throwable t = ex; t != null; t = t.getCause()) {
            String clase = t.getClass().getName().toLowerCase();
            if (clase.contains("json")) {
                return true;
            }
            if (t.getCause() == t) {
                break;
            }
        }
        return false;
    }
}
