package pe.edu.pucp.reuse.bl.impl;

import java.sql.SQLException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import pe.edu.pucp.reuse.bl.AnuncioBL;
import pe.edu.pucp.reuse.bl.BLException;
import pe.edu.pucp.reuse.dao.AdministradorDAO;
import pe.edu.pucp.reuse.dao.BloqueoDAO;
import pe.edu.pucp.reuse.dao.CanalChatDAO;
import pe.edu.pucp.reuse.dao.ImagenProductoDAO;
import pe.edu.pucp.reuse.dao.MaterialAcademicoDAO;
import pe.edu.pucp.reuse.dao.OfertaDAO;
import pe.edu.pucp.reuse.dao.impl.AdministradorDAOImpl;
import pe.edu.pucp.reuse.dao.impl.BloqueoDAOImpl;
import pe.edu.pucp.reuse.dao.impl.CanalChatDAOImpl;
import pe.edu.pucp.reuse.dao.impl.ImagenProductoDAOImpl;
import pe.edu.pucp.reuse.dao.impl.MaterialAcademicoDAOImpl;
import pe.edu.pucp.reuse.dao.impl.OfertaDAOImpl;
import pe.edu.pucp.reuse.dao.transacciones.TransactionsManager;
import pe.edu.pucp.reuse.modelo.catalogo.Anuncio;
import pe.edu.pucp.reuse.modelo.catalogo.ImagenProducto;
import pe.edu.pucp.reuse.modelo.catalogo.MaterialAcademico;
import pe.edu.pucp.reuse.modelo.enums.CondicionMaterial;
import pe.edu.pucp.reuse.modelo.enums.EstadoAnuncio;
import pe.edu.pucp.reuse.modelo.enums.EstadoBloqueo;
import pe.edu.pucp.reuse.modelo.enums.EstadoCanalChat;
import pe.edu.pucp.reuse.modelo.enums.EstadoOferta;
import pe.edu.pucp.reuse.modelo.enums.EstadoTransaccion;
import pe.edu.pucp.reuse.modelo.enums.TipoNotificacion;
import pe.edu.pucp.reuse.modelo.mensajeria.CanalChat;
import pe.edu.pucp.reuse.modelo.moderacion.Bloqueo;
import pe.edu.pucp.reuse.modelo.transacciones.Oferta;
import pe.edu.pucp.reuse.modelo.transacciones.Transaccion;
import pe.edu.pucp.reuse.modelo.usuarios.AdministradorPUCP;
import pe.edu.pucp.reuse.modelo.usuarios.UsuarioPUCP;

public class AnuncioBLImpl extends BaseBLImpl implements AnuncioBL {

    private static final double PRECIO_MINIMO_EXCLUSIVO = 0;
    private static final double PRECIO_MAXIMO_EXCLUSIVO = 10000;

    private final ImagenProductoDAO imagenDAO = new ImagenProductoDAOImpl();
    private final MaterialAcademicoDAO materialDAO = new MaterialAcademicoDAOImpl();
    private final BloqueoDAO bloqueoDAO = new BloqueoDAOImpl();
    private final AdministradorDAO administradorDAO = new AdministradorDAOImpl();
    private final OfertaDAO ofertaDAO = new OfertaDAOImpl();
    private final CanalChatDAO chatDAO = new CanalChatDAOImpl();

    /**
     * RF-14: el administrador modera un anuncio sin borrarlo. Cada accion solo procede desde
     * los estados indicados; la BD cambia el estado solo si sigue siendo el esperado.
     */
    @Override
    public void moderar(int idAnuncio, String accion) throws BLException {
        Anuncio anuncio = buscarAnuncio(idAnuncio);
        EstadoAnuncio actual = anuncio.getEstado();
        EstadoAnuncio nuevo;
        String aviso;
        switch (accion == null ? "" : accion.trim().toUpperCase()) {
            case "OBSERVAR" -> {
                if (actual != EstadoAnuncio.DISPONIBLE) {
                    throw new BLException("Solo se puede observar un anuncio disponible (estado actual: " + texto(actual) + ")");
                }
                nuevo = EstadoAnuncio.OBSERVADO;
                aviso = "Tu anuncio '" + anuncio.getTitulo() + "' quedó en observación mientras moderación lo revisa.";
            }
            case "HABILITAR" -> {
                if (actual != EstadoAnuncio.OBSERVADO) {
                    throw new BLException("Solo se puede habilitar un anuncio observado (estado actual: " + texto(actual) + ")");
                }
                nuevo = EstadoAnuncio.DISPONIBLE;
                aviso = "Tu anuncio '" + anuncio.getTitulo() + "' fue revisado y vuelve a estar disponible.";
            }
            case "ARCHIVAR" -> {
                if (actual != EstadoAnuncio.DISPONIBLE && actual != EstadoAnuncio.OBSERVADO) {
                    throw new BLException("Solo se puede archivar un anuncio disponible u observado (estado actual: "
                            + texto(actual) + ")");
                }
                nuevo = EstadoAnuncio.ARCHIVADO;
                aviso = "Tu anuncio '" + anuncio.getTitulo() + "' fue archivado por moderación.";
            }
            default -> throw new BLException("La acción de moderación no es válida.");
        }
        if (nuevo == EstadoAnuncio.ARCHIVADO) {
            archivarConLimpieza(anuncio, actual);
        } else {
            try {
                if (anuncioDAO.cambiarEstado(idAnuncio, actual, nuevo) == 0) {
                    throw new BLException("El anuncio cambió de estado mientras se moderaba; vuelve a intentarlo");
                }
            } catch (SQLException e) {
                throw new BLException("No se pudo moderar el anuncio", e);
            }
        }
        new Notificador().avisar(anuncio.getVendedor().getIdUsuario(), TipoNotificacion.CAMBIO_ESTADO_ANUNCIO, aviso);
    }

    // RF-10: vendedores con los que el usuario tiene un bloqueo ACTIVO (en cualquier sentido).
    private Set<Integer> usuariosBloqueadosCon(int idUsuario) throws BLException {
        Set<Integer> bloqueados = new HashSet<>();
        if (idUsuario <= 0) {
            return bloqueados;
        }
        try {
            for (Bloqueo bloqueo : bloqueoDAO.findAll()) {
                if (!bloqueo.isActivo() || bloqueo.getEstado() != EstadoBloqueo.ACTIVO
                        || bloqueo.getBloqueador() == null || bloqueo.getBloqueado() == null) {
                    continue;
                }
                if (bloqueo.getBloqueador().getIdUsuario() == idUsuario) {
                    bloqueados.add(bloqueo.getBloqueado().getIdUsuario());
                } else if (bloqueo.getBloqueado().getIdUsuario() == idUsuario) {
                    bloqueados.add(bloqueo.getBloqueador().getIdUsuario());
                }
            }
        } catch (SQLException e) {
            throw new BLException("No se pudieron verificar los bloqueos del usuario", e);
        }
        return bloqueados;
    }

    /**
     * Registra el anuncio y todas sus imagenes en una sola transaccion: si
     * alguna imagen falla al guardarse, se hace rollback y el anuncio tampoco
     * queda registrado.
     */
    @Override
    public int insert(Anuncio anuncio) throws BLException {
        validarDatos(anuncio);
        validarImagenes(anuncio);
        anuncio.setEstado(EstadoAnuncio.DISPONIBLE);

        TransactionsManager.iniciar();
        try {
            int idAnuncio = anuncioDAO.insert(anuncio);
            int orden = 1;
            for (ImagenProducto imagen : anuncio.getImagenes()) {
                imagen.setOrden(orden++);
                imagenDAO.insert(imagen);
            }
            TransactionsManager.commit();
            return idAnuncio;
        } catch (SQLException | RuntimeException e) {
            if (TransactionsManager.activa()) {
                TransactionsManager.rollback();
            }
            throw new BLException("No se pudo registrar el anuncio con sus imágenes. Inténtalo de nuevo.", e);
        }
    }

    // El estado no se edita aqui: cambia solo con las operaciones de negocio
    // (confirmar cita, confirmar entrega, moderacion).
    // C11: las imagenes del anuncio se reemplazan por las recibidas, junto con el anuncio.
    // L12-01: las que ya estaban guardadas (idImagen > 0) se conservan sin volver a descargarse, con el orden de la lista
    // (la primera es la portada); las que no vienen se eliminan y las nuevas se registran.
    @Override
    public int update(Anuncio anuncio) throws BLException {
        validarDatos(anuncio);
        validarImagenes(anuncio);
        Anuncio actual = buscarAnuncio(anuncio.getIdAnuncio());
        if (actual.getVendedor().getIdUsuario() != anuncio.getVendedor().getIdUsuario()) {
            throw new BLException("No se puede cambiar el vendedor de un anuncio");
        }
        if (actual.getEstado() == EstadoAnuncio.VENDIDO || actual.getEstado() == EstadoAnuncio.ARCHIVADO) {
            throw new BLException("No se puede editar un anuncio " + texto(actual.getEstado()));
        }
        anuncio.setEstado(actual.getEstado());
        // L12-01: solo se pueden conservar fotos que ya son de este anuncio.
        Set<Integer> idsGuardadas = new HashSet<>();
        for (ImagenProducto guardada : actual.getImagenes()) {
            idsGuardadas.add(guardada.getIdImagen());
        }
        for (ImagenProducto imagen : anuncio.getImagenes()) {
            if (imagen.getIdImagen() > 0 && !idsGuardadas.contains(imagen.getIdImagen())) {
                throw new BLException("Una de las fotos ya no está disponible. Vuelve a cargar la página.");
            }
        }

        TransactionsManager.iniciar();
        try {
            int filas = anuncioDAO.update(anuncio);
            Set<Integer> conservadas = new HashSet<>();
            int orden = 1;
            for (ImagenProducto imagen : anuncio.getImagenes()) {
                imagen.setOrden(orden++);
                if (imagen.getIdImagen() > 0) {
                    imagenDAO.update(imagen);
                } else {
                    imagenDAO.insert(imagen);
                }
                conservadas.add(imagen.getIdImagen());
            }
            for (ImagenProducto guardada : imagenDAO.listarPorAnuncio(anuncio.getIdAnuncio())) {
                if (!conservadas.contains(guardada.getIdImagen())) {
                    imagenDAO.delete(guardada.getIdImagen());
                }
            }
            TransactionsManager.commit();
            return filas;
        } catch (SQLException | RuntimeException e) {
            if (TransactionsManager.activa()) {
                TransactionsManager.rollback();
            }
            throw new BLException("No se pudo actualizar el anuncio con sus imágenes. Inténtalo de nuevo.", e);
        }
    }

    private static void validarImagenes(Anuncio anuncio) throws BLException {
        if (anuncio.getImagenes().size() > ImagenProductoBLImpl.MAXIMO_IMAGENES_POR_ANUNCIO) {
            throw new BLException("Un anuncio puede tener como máximo "
                    + ImagenProductoBLImpl.MAXIMO_IMAGENES_POR_ANUNCIO + " imágenes");
        }
        for (ImagenProducto imagen : anuncio.getImagenes()) {
            ImagenProductoBLImpl.validarImagen(imagen);
        }
    }

    // Solo se eliminan anuncios sin transacciones; se eliminan tambien sus imagenes.
    @Override
    public int delete(int idAnuncio) throws BLException {
        buscarAnuncio(idAnuncio);
        try {
            if (anuncioDAO.contarTransacciones(idAnuncio) > 0) {
                throw new BLException("No se puede eliminar un anuncio que tiene transacciones");
            }
        } catch (SQLException e) {
            throw new BLException("No se pudieron verificar las transacciones del anuncio", e);
        }

        TransactionsManager.iniciar();
        try {
            imagenDAO.eliminarPorAnuncio(idAnuncio);
            int filas = anuncioDAO.delete(idAnuncio);
            TransactionsManager.commit();
            return filas;
        } catch (SQLException | RuntimeException e) {
            if (TransactionsManager.activa()) {
                TransactionsManager.rollback();
            }
            throw new BLException("No se pudo eliminar el anuncio", e);
        }
    }

    @Override
    public Anuncio findById(int idAnuncio) throws BLException {
        try {
            return anuncioDAO.findById(idAnuncio);
        } catch (SQLException e) {
            throw new BLException("No se pudo recuperar el anuncio", e);
        }
    }

    @Override
    public ArrayList<Anuncio> findAll() throws BLException {
        try {
            return anuncioDAO.findAll();
        } catch (SQLException e) {
            throw new BLException("No se pudieron listar los anuncios", e);
        }
    }


    @Override
    public ArrayList<Anuncio> listarTodos() throws BLException {
        Map<Integer, MaterialAcademico> materiales = materialesPorId();
        ArrayList<Anuncio> resultado = findAll();
        for (Anuncio anuncio : resultado) {
            MaterialAcademico material = anuncio.getMaterialAcademico() == null ? null
                    : materiales.get(anuncio.getMaterialAcademico().getIdMaterial());
            if (material != null) {
                anuncio.setMaterialAcademico(material);
            }
        }
        return resultado;
    }

    @Override
    public ArrayList<Anuncio> listarPorVendedor(int idVendedor, int idSolicitante) throws BLException {
        boolean verArchivados = puedeVerArchivados(idVendedor, idSolicitante);
        ArrayList<Anuncio> resultado = new ArrayList<>();
        for (Anuncio anuncio : findAll()) {
            if (anuncio.getVendedor() != null && anuncio.getVendedor().getIdUsuario() == idVendedor
                    && (verArchivados || anuncio.getEstado() != EstadoAnuncio.ARCHIVADO)) {
                resultado.add(anuncio);
            }
        }
        return resultado;
    }

    @Override
    public Anuncio obtenerVisible(int idAnuncio, int idSolicitante) throws BLException {
        Anuncio anuncio = findById(idAnuncio);
        if (anuncio == null || !anuncio.isActivo()) {
            return null;
        }
        if (anuncio.getEstado() == EstadoAnuncio.ARCHIVADO
                && !puedeVerArchivados(anuncio.getVendedor().getIdUsuario(), idSolicitante)) {
            return null;
        }
        return anuncio;
    }

    // Un anuncio ARCHIVADO solo lo ven su vendedor y los administradores; para el resto no existe.
    private boolean puedeVerArchivados(int idVendedor, int idSolicitante) throws BLException {
        if (idSolicitante <= 0) {
            return false;
        }
        if (idSolicitante == idVendedor) {
            return true;
        }
        try {
            AdministradorPUCP administrador = administradorDAO.findById(idSolicitante);
            return administrador != null && administrador.isActivo();
        } catch (SQLException e) {
            throw new BLException("No se pudo verificar el usuario", e);
        }
    }

    @Override
    public ArrayList<Anuncio> buscar(String texto, int idCategoria, CondicionMaterial condicion,
                                     Double precioMinimo, Double precioMaximo, int calificacionMinima,
                                     String nombreVendedor, int idUsuarioExcluido)
            throws BLException {
        if (precioMinimo != null && precioMaximo != null && precioMinimo > precioMaximo) {
            throw new BLException("El precio mínimo no puede ser mayor que el precio máximo");
        }
        if (calificacionMinima < 0 || calificacionMinima > 5) {
            throw new BLException("La calificación mínima del vendedor debe estar entre 1 y 5 estrellas.");
        }
        Map<Integer, MaterialAcademico> materiales = materialesPorId();
        String textoBuscado = texto == null ? "" : texto.trim().toLowerCase();
        String vendedorBuscado = sinTildes(nombreVendedor);
        // C20: la reputacion del vendedor no viene en el listado de anuncios; solo se carga si se filtra por ella.
        Map<Integer, Double> reputaciones = calificacionMinima > 0 ? reputacionesDeVendedores() : Map.of();
        // RF-10: el bloqueo es bidireccional, ninguno ve los anuncios del otro.
        Set<Integer> bloqueados = usuariosBloqueadosCon(idUsuarioExcluido);
        ArrayList<Anuncio> resultado = new ArrayList<>();
        for (Anuncio anuncio : findAll()) {
            if (anuncio.getEstado() != EstadoAnuncio.DISPONIBLE) {
                continue;
            }
            if (idUsuarioExcluido > 0 && anuncio.getVendedor().getIdUsuario() == idUsuarioExcluido) {
                continue;
            }
            if (bloqueados.contains(anuncio.getVendedor().getIdUsuario())) {
                continue;
            }
            // El listado solo trae id y titulo del material: se completa con su categoria.
            MaterialAcademico material = materiales.get(anuncio.getMaterialAcademico().getIdMaterial());
            if (material != null) {
                anuncio.setMaterialAcademico(material);
            }
            if (!textoBuscado.isEmpty() && !contieneTexto(anuncio, textoBuscado)) {
                continue;
            }
            if (idCategoria > 0 && (material == null || material.getCategoria() == null
                    || material.getCategoria().getIdCategoria() != idCategoria)) {
                continue;
            }
            if (condicion != null && anuncio.getCondicion() != condicion) {
                continue;
            }
            if (calificacionMinima > 0
                    && reputaciones.getOrDefault(anuncio.getVendedor().getIdUsuario(), 0.0) < calificacionMinima) {
                continue;
            }
            if (!vendedorBuscado.isEmpty() && !sinTildes(anuncio.getVendedor().getNombres() + " "
                    + anuncio.getVendedor().getApellidos()).contains(vendedorBuscado)) {
                continue;
            }
            if (precioMinimo != null && anuncio.getPrecio() < precioMinimo) {
                continue;
            }
            if (precioMaximo != null && anuncio.getPrecio() > precioMaximo) {
                continue;
            }
            resultado.add(anuncio);
        }
        return resultado;
    }

    @Override
    public void archivar(int idAnuncio, int idVendedor) throws BLException {
        cambiarEstadoPropio(idAnuncio, idVendedor, EstadoAnuncio.DISPONIBLE, EstadoAnuncio.ARCHIVADO);
    }

    @Override
    public void republicar(int idAnuncio, int idVendedor) throws BLException {
        cambiarEstadoPropio(idAnuncio, idVendedor, EstadoAnuncio.ARCHIVADO, EstadoAnuncio.DISPONIBLE);
    }

    private void cambiarEstadoPropio(int idAnuncio, int idVendedor, EstadoAnuncio desde, EstadoAnuncio hacia)
            throws BLException {
        Anuncio anuncio = findById(idAnuncio);
        if (anuncio == null || !anuncio.isActivo()) {
            throw new BLException("El anuncio no existe o ya no está disponible");
        }
        if (anuncio.getVendedor().getIdUsuario() != idVendedor) {
            throw new BLException("Solo el vendedor puede cambiar el estado de su anuncio");
        }
        if (anuncio.getEstado() != desde) {
            throw new BLException("El anuncio debe estar " + texto(desde) + " (estado actual: " + texto(anuncio.getEstado()) + ")");
        }
        if (hacia == EstadoAnuncio.ARCHIVADO) {
            archivarConLimpieza(anuncio, desde);
            return;
        }
        try {
            if (anuncioDAO.cambiarEstado(idAnuncio, desde, hacia) == 0) {
                throw new BLException("El anuncio cambió de estado mientras se procesaba; inténtalo de nuevo");
            }
        } catch (SQLException e) {
            throw new BLException("No se pudo cambiar el estado del anuncio", e);
        }
    }

    // ---------------------------------------------------------------- archivar

    /**
     * Archiva el anuncio (vendedor o moderacion). No procede con una negociacion en curso; en la
     * misma transaccion rechaza las ofertas pendientes y cierra los chats abiertos, y despues avisa
     * a los compradores afectados.
     */
    private void archivarConLimpieza(Anuncio anuncio, EstadoAnuncio desde) throws BLException {
        validarSinNegociacion(anuncio.getIdAnuncio());
        Limpieza limpieza;
        TransactionsManager.iniciar();
        try {
            if (anuncioDAO.cambiarEstado(anuncio.getIdAnuncio(), desde, EstadoAnuncio.ARCHIVADO) == 0) {
                throw new BLException("El anuncio cambió de estado mientras se procesaba; inténtalo de nuevo");
            }
            limpieza = limpiarAlArchivar(anuncio.getIdAnuncio());
            TransactionsManager.commit();
        } catch (BLException e) {
            TransactionsManager.rollback();
            throw e;
        } catch (SQLException | RuntimeException e) {
            if (TransactionsManager.activa()) {
                TransactionsManager.rollback();
            }
            throw new BLException("No se pudo archivar el anuncio. Inténtalo de nuevo.", e);
        }
        limpieza.avisar(anuncio.getTitulo());
    }

    /** Antes de archivar: el anuncio no puede tener una transaccion en negociacion o con cita confirmada. */
    void validarSinNegociacion(int idAnuncio) throws BLException {
        try {
            for (Transaccion transaccion : transaccionDAO.listarPorAnuncio(idAnuncio)) {
                if (transaccion.isActivo() && (transaccion.getEstado() == EstadoTransaccion.EN_NEGOCIACION
                        || transaccion.getEstado() == EstadoTransaccion.CITA_CONFIRMADA)) {
                    throw new BLException("Primero cancela la negociación en curso: el anuncio tiene una transacción abierta.");
                }
            }
        } catch (SQLException e) {
            throw new BLException("No se pudieron verificar las negociaciones del anuncio", e);
        }
    }

    /**
     * Dentro de la transaccion que archiva el anuncio: rechaza sus ofertas PENDIENTE o CONTRAOFERTADA
     * y cierra sus chats PENDIENTE o ACTIVO. Devuelve a quienes hay que avisar.
     */
    Limpieza limpiarAlArchivar(int idAnuncio) throws SQLException {
        Limpieza limpieza = new Limpieza();
        for (Oferta oferta : ofertaDAO.listarPorAnuncio(idAnuncio)) {
            if (oferta.isActivo() && (oferta.getEstado() == EstadoOferta.PENDIENTE
                    || oferta.getEstado() == EstadoOferta.CONTRAOFERTADA)) {
                ofertaDAO.cambiarEstado(oferta.getIdOferta(), EstadoOferta.RECHAZADA);
                limpieza.conOferta.add(oferta.getComprador().getIdUsuario());
            }
        }
        for (CanalChat chat : chatDAO.findAll()) {
            if (chat.isActivo() && chat.getAnuncio() != null && chat.getAnuncio().getIdAnuncio() == idAnuncio
                    && (chat.getEstado() == EstadoCanalChat.PENDIENTE || chat.getEstado() == EstadoCanalChat.ACTIVO)) {
                chatDAO.cerrar(chat.getIdChat(), EstadoCanalChat.CERRADO);
                limpieza.conChat.add(chat.getComprador().getIdUsuario());
            }
        }
        return limpieza;
    }

    /** Compradores con ofertas rechazadas o chats cerrados al archivar un anuncio. */
    static final class Limpieza {
        private final Set<Integer> conOferta = new HashSet<>();
        private final Set<Integer> conChat = new HashSet<>();

        /** Se llama despues del commit: un aviso por comprador. */
        void avisar(String titulo) {
            Set<Integer> compradores = new HashSet<>(conOferta);
            compradores.addAll(conChat);
            Notificador notificador = new Notificador();
            for (int idComprador : compradores) {
                String detalle = conOferta.contains(idComprador) && conChat.contains(idComprador)
                        ? "tu oferta quedó rechazada y la conversación se cerró."
                        : conOferta.contains(idComprador) ? "tu oferta quedó rechazada." : "la conversación se cerró.";
                notificador.avisar(idComprador, TipoNotificacion.CAMBIO_ESTADO_ANUNCIO,
                        "El anuncio «" + titulo + "» ya no está disponible: " + detalle);
            }
        }
    }

    private Map<Integer, MaterialAcademico> materialesPorId() throws BLException {
        Map<Integer, MaterialAcademico> materiales = new HashMap<>();
        try {
            for (MaterialAcademico material : materialDAO.findAll()) {
                materiales.put(material.getIdMaterial(), material);
            }
        } catch (SQLException e) {
            throw new BLException("No se pudieron listar los materiales académicos", e);
        }
        return materiales;
    }

    // C20: reputacion como vendedor (0 a 5) de cada usuario.
    private Map<Integer, Double> reputacionesDeVendedores() throws BLException {
        Map<Integer, Double> reputaciones = new HashMap<>();
        try {
            for (UsuarioPUCP usuario : usuarioDAO.findAll()) {
                reputaciones.put(usuario.getIdUsuario(), usuario.getReputacionVendedor());
            }
        } catch (SQLException e) {
            throw new BLException("No se pudo verificar la reputación de los vendedores", e);
        }
        return reputaciones;
    }

    // C20: minusculas y sin tildes, para comparar nombres ("Díaz" coincide con "diaz"). null -> "".
    private static String sinTildes(String texto) {
        if (texto == null) {
            return "";
        }
        return Normalizer.normalize(texto.trim(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);
    }

    private static boolean contieneTexto(Anuncio anuncio, String texto) {
        return contiene(anuncio.getTitulo(), texto) || contiene(anuncio.getDescripcion(), texto)
                || (anuncio.getMaterialAcademico() != null && contiene(anuncio.getMaterialAcademico().getTitulo(), texto));
    }

    private static boolean contiene(String valor, String texto) {
        return valor != null && valor.toLowerCase().contains(texto);
    }

    private void validarDatos(Anuncio anuncio) throws BLException {
        if (anuncio == null) {
            throw new BLException("El anuncio no puede ser nulo");
        }
        validarTexto(anuncio.getTitulo(), "El título del anuncio es obligatorio");
        validarLongitudMaxima(anuncio.getTitulo(), 150, "El título del anuncio");
        validarTexto(anuncio.getDescripcion(), "La descripción del anuncio es obligatoria");
        // P-05: mismo maximo que el formulario (la columna es TEXT).
        validarLongitudMaxima(anuncio.getDescripcion(), 2000, "La descripción del anuncio");
        // C13: 0 < precio < 10 000 soles (mismo rango que chk_anuncio_precio).
        if (anuncio.getPrecio() <= PRECIO_MINIMO_EXCLUSIVO || anuncio.getPrecio() >= PRECIO_MAXIMO_EXCLUSIVO) {
            throw new BLException("El precio debe ser mayor que S/ 0 y menor que S/ 10 000.");
        }
        if (anuncio.getCondicion() == null) {
            throw new BLException("La condición del material es obligatoria");
        }
        // Solo publica un usuario con la cuenta ACTIVA (verificada y no suspendida).
        buscarUsuarioHabilitado(anuncio.getVendedor(), "vendedor");
        if (anuncio.getMaterialAcademico() == null) {
            throw new BLException("El anuncio debe indicar el material académico");
        }
        try {
            MaterialAcademico material = materialDAO.findById(anuncio.getMaterialAcademico().getIdMaterial());
            if (material == null || !material.isActivo()) {
                throw new BLException("El material académico no existe o ya no está disponible");
            }
        } catch (SQLException e) {
            throw new BLException("No se pudo verificar el material académico", e);
        }
    }
}
