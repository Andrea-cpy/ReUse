package pe.edu.pucp.reuse.reportes;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.logging.Logger;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.FilterConfig;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.annotation.WebFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * C1: los reportes solo atienden al servidor de ReUseWeb. Antes, cualquiera que llegara al puerto 8080
 * podia descargar el PDF con todos los usuarios con solo poner ?administrador= con el id de un
 * administrador.
 * <p>
 * Ahora cada peticion debe traer la cabecera X-ReUse-Clave con la clave compartida del servicio.
 * La clave se configura fuera del repositorio: variable de entorno REUSE_API_CLAVE o propiedad
 * de la JVM -Dreuse.api.clave (ver BackEnd/README.md); es la misma clave de reuse-rest.
 * ReUseWeb la envia desde HttpUtils.
 * Si el servidor no tiene clave configurada, los reportes no atienden a nadie (falla cerrada).
 */
@WebFilter(filterName = "FiltroClaveServicio", urlPatterns = "/*")
public class FiltroClaveServicio implements Filter {
    public static final String CABECERA = "X-ReUse-Clave";
    static final String VARIABLE_ENTORNO = "REUSE_API_CLAVE";
    static final String PROPIEDAD_JVM = "reuse.api.clave";
    static final int LARGO_MINIMO = 32;

    private static final Logger LOG = Logger.getLogger(FiltroClaveServicio.class.getName());

    private byte[] clave;

    @Override
    public void init(FilterConfig config) {
        clave = leerClave();
        if (clave == null) {
            LOG.severe("No hay clave del servicio: configura " + VARIABLE_ENTORNO + " o -D" + PROPIEDAD_JVM
                    + " con al menos " + LARGO_MINIMO + " caracteres. Los reportes rechazaran todas las peticiones.");
        }
    }

    @Override
    public void doFilter(ServletRequest req, ServletResponse res, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest solicitud = (HttpServletRequest) req;
        HttpServletResponse respuesta = (HttpServletResponse) res;
        if (clave == null) {
            responder(respuesta, HttpServletResponse.SC_SERVICE_UNAVAILABLE,
                    "El servidor de ReUse no está configurado. Inténtalo de nuevo más tarde.");
            return;
        }
        if (!esValida(solicitud.getHeader(CABECERA), clave)) {
            responder(respuesta, HttpServletResponse.SC_UNAUTHORIZED,
                    "No tienes permiso para usar este servicio.");
            return;
        }
        chain.doFilter(req, res);
    }

    /** Variable de entorno primero; si no, propiedad de la JVM. Una clave corta cuenta como ausente. */
    static byte[] leerClave() {
        String texto = System.getenv(VARIABLE_ENTORNO);
        if (texto == null || texto.isBlank()) {
            texto = System.getProperty(PROPIEDAD_JVM);
        }
        if (texto == null || texto.trim().length() < LARGO_MINIMO) {
            return null;
        }
        return texto.trim().getBytes(StandardCharsets.UTF_8);
    }

    /** MessageDigest.isEqual compara en tiempo constante: el tiempo de respuesta no revela la clave. */
    static boolean esValida(String recibida, byte[] esperada) {
        if (recibida == null || esperada == null) {
            return false;
        }
        return MessageDigest.isEqual(recibida.trim().getBytes(StandardCharsets.UTF_8), esperada);
    }

    private static void responder(HttpServletResponse respuesta, int estado, String mensaje) throws IOException {
        respuesta.setStatus(estado);
        respuesta.setContentType("application/json;charset=UTF-8");
        respuesta.getWriter().write("{\"error\": \"" + mensaje + "\"}");
    }
}
