package pe.edu.pucp.reuse.bl.impl;

import java.sql.SQLException;
import java.util.Locale;
import java.util.Map;

import pe.edu.pucp.reuse.bl.BLException;
import pe.edu.pucp.reuse.dao.AnuncioDAO;
import pe.edu.pucp.reuse.dao.TransaccionDAO;
import pe.edu.pucp.reuse.dao.UsuarioDAO;
import pe.edu.pucp.reuse.dao.impl.AnuncioDAOImpl;
import pe.edu.pucp.reuse.dao.impl.TransaccionDAOImpl;
import pe.edu.pucp.reuse.dao.impl.UsuarioDAOImpl;
import pe.edu.pucp.reuse.modelo.catalogo.Anuncio;
import pe.edu.pucp.reuse.modelo.enums.EstadoCuenta;
import pe.edu.pucp.reuse.modelo.transacciones.Transaccion;
import pe.edu.pucp.reuse.modelo.usuarios.UsuarioPUCP;

/**
 * Consultas de validacion que comparten varias clases de negocio: verificar
 * que un usuario, anuncio o transaccion referenciado exista y este activo.
 */
abstract class BaseBLImpl {

    protected final UsuarioDAO usuarioDAO = new UsuarioDAOImpl();
    protected final AnuncioDAO anuncioDAO = new AnuncioDAOImpl();
    protected final TransaccionDAO transaccionDAO = new TransaccionDAOImpl();

    // C12: valores de enum que llevan tilde al mostrarse; el resto se arma a partir de su nombre.
    private static final Map<String, String> TEXTOS_ENUM = Map.of(
            "EN_NEGOCIACION", "en negociación",
            "PENDIENTE_VERIFICACION", "pendiente de verificación",
            "NO_SE_PRESENTO_A_LA_CITA", "no se presentó a la cita",
            "INFORMACION_FALSA", "información falsa",
            "LEIDA", "leída",
            "NO_LEIDA", "no leída",
            "CALIFICACION_PROMEDIO", "calificación promedio",
            "MODERACION", "moderación");

    /** C12: estado, motivo o tipo en texto legible para los mensajes ("EN_NEGOCIACION" -> "en negociación"). */
    protected static String texto(Enum<?> valor) {
        if (valor == null) {
            return "";
        }
        String conTilde = TEXTOS_ENUM.get(valor.name());
        return conTilde != null ? conTilde : valor.name().toLowerCase(Locale.ROOT).replace('_', ' ');
    }

    protected static void validarTexto(String valor, String mensaje) throws BLException {
        if (valor == null || valor.isBlank()) {
            throw new BLException(mensaje);
        }
    }

    /** P-05: largo permitido de la descripcion de un reporte (de usuario o de anuncio). */
    protected static final int DESCRIPCION_REPORTE_MINIMO = 10;
    protected static final int DESCRIPCION_REPORTE_MAXIMO = 500;

    /**
     * P-05: descripcion obligatoria de un reporte, sin espacios sobrantes, entre 10 y 500 caracteres.
     * Devuelve el texto limpio (se conservan los saltos de linea, pero no mas de una linea en blanco).
     */
    protected static String validarDescripcionReporte(String descripcion) throws BLException {
        validarTexto(descripcion, "Describe lo ocurrido en el reporte.");
        String limpia = descripcion.trim()
                .replaceAll("[ \\t]+", " ")
                .replaceAll(" ?\\R ?", "\n")
                .replaceAll("\n{3,}", "\n\n");
        if (limpia.length() < DESCRIPCION_REPORTE_MINIMO) {
            throw new BLException("La descripción del reporte debe tener al menos " + DESCRIPCION_REPORTE_MINIMO
                    + " caracteres: cuenta qué ocurrió.");
        }
        if (limpia.length() > DESCRIPCION_REPORTE_MAXIMO) {
            throw new BLException("La descripción del reporte puede tener hasta " + DESCRIPCION_REPORTE_MAXIMO
                    + " caracteres (tiene " + limpia.length() + ").");
        }
        return limpia;
    }

    protected static void validarLongitudMaxima(String valor, int maximo, String campo) throws BLException {
        if (valor != null && valor.length() > maximo) {
            throw new BLException(campo + " no puede superar " + maximo + " caracteres");
        }
    }

    // Usuario existente y no eliminado (borrado logico).
    protected UsuarioPUCP buscarUsuario(int idUsuario, String rol) throws BLException {
        UsuarioPUCP usuario;
        try {
            usuario = usuarioDAO.findById(idUsuario);
        } catch (SQLException e) {
            throw new BLException("No se pudo verificar el " + rol, e);
        }
        if (usuario == null || !usuario.isActivo()) {
            throw new BLException("El " + rol + " no existe o ya no está disponible");
        }
        return usuario;
    }

    protected UsuarioPUCP buscarUsuario(UsuarioPUCP referencia, String rol) throws BLException {
        if (referencia == null) {
            throw new BLException("Debe indicar el " + rol);
        }
        return buscarUsuario(referencia.getIdUsuario(), rol);
    }

    // Ademas de existir, la cuenta debe estar ACTIVA (verificada y no suspendida).
    protected UsuarioPUCP buscarUsuarioHabilitado(int idUsuario, String rol) throws BLException {
        UsuarioPUCP usuario = buscarUsuario(idUsuario, rol);
        if (usuario.getEstadoCuenta() != EstadoCuenta.ACTIVA) {
            throw new BLException("La cuenta del " + rol + " no está activa.");
        }
        return usuario;
    }

    protected UsuarioPUCP buscarUsuarioHabilitado(UsuarioPUCP referencia, String rol) throws BLException {
        if (referencia == null) {
            throw new BLException("Debe indicar el " + rol);
        }
        return buscarUsuarioHabilitado(referencia.getIdUsuario(), rol);
    }

    protected Anuncio buscarAnuncio(int idAnuncio) throws BLException {
        Anuncio anuncio;
        try {
            anuncio = anuncioDAO.findById(idAnuncio);
        } catch (SQLException e) {
            throw new BLException("No se pudo verificar el anuncio", e);
        }
        if (anuncio == null || !anuncio.isActivo()) {
            throw new BLException("El anuncio no existe o ya no está disponible");
        }
        return anuncio;
    }

    protected Anuncio buscarAnuncio(Anuncio referencia) throws BLException {
        if (referencia == null) {
            throw new BLException("Debe indicar el anuncio");
        }
        return buscarAnuncio(referencia.getIdAnuncio());
    }

    protected Transaccion buscarTransaccion(int idTransaccion) throws BLException {
        Transaccion transaccion;
        try {
            transaccion = transaccionDAO.findById(idTransaccion);
        } catch (SQLException e) {
            throw new BLException("No se pudo verificar la transacción", e);
        }
        if (transaccion == null || !transaccion.isActivo()) {
            throw new BLException("La transacción no existe o ya no está disponible");
        }
        return transaccion;
    }

    /**
     * L12-02: true si el anuncio de la transaccion esta RESERVADO para ella: su cita esta confirmada
     * (CITA_CONFIRMADA) o se reprogramo despues de confirmarse (EN_NEGOCIACION con el anuncio RESERVADO
     * y ninguna otra transaccion del anuncio con cita confirmada).
     */
    protected boolean anuncioReservadoPor(Transaccion transaccion) throws SQLException {
        if (transaccion.getEstado() == pe.edu.pucp.reuse.modelo.enums.EstadoTransaccion.CITA_CONFIRMADA) {
            return true;
        }
        if (transaccion.getEstado() != pe.edu.pucp.reuse.modelo.enums.EstadoTransaccion.EN_NEGOCIACION) {
            return false;
        }
        int idAnuncio = transaccion.getAnuncio().getIdAnuncio();
        Anuncio anuncio = anuncioDAO.findById(idAnuncio);
        if (anuncio == null || anuncio.getEstado() != pe.edu.pucp.reuse.modelo.enums.EstadoAnuncio.RESERVADO) {
            return false;
        }
        for (Transaccion otra : transaccionDAO.listarPorAnuncio(idAnuncio)) {
            if (otra.getIdTransaccion() != transaccion.getIdTransaccion() && otra.isActivo()
                    && otra.getEstado() == pe.edu.pucp.reuse.modelo.enums.EstadoTransaccion.CITA_CONFIRMADA) {
                return false;
            }
        }
        return true;
    }

    // El vendedor no se guarda en la transaccion: se obtiene navegando por el anuncio.
    protected static int idVendedor(Transaccion transaccion) {
        return transaccion.getAnuncio().getVendedor().getIdUsuario();
    }
}
