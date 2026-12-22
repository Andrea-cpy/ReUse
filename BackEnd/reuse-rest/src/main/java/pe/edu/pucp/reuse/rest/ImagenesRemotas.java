package pe.edu.pucp.reuse.rest;

import java.io.IOException;
import java.io.InputStream;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Locale;

import pe.edu.pucp.reuse.bl.BLException;
import pe.edu.pucp.reuse.integraciones.CertificadosJdk;
import pe.edu.pucp.reuse.modelo.catalogo.Anuncio;
import pe.edu.pucp.reuse.modelo.catalogo.ImagenProducto;

/**
 * RF-02: el vendedor indica las fotos de su anuncio como URLs. La tabla imagen_producto
 * guarda tambien el peso y el formato reales, asi que aqui se descarga cada imagen para
 * conocerlos. Las reglas (maximo 5, 5 MB, jpg/png/webp) las valida la capa de negocio.
 * <p>
 * C11: dentro de GlassFish el almacen de confianza por defecto (domain1/config/cacerts.p12)
 * solo trae los certificados del propio servidor, asi que toda descarga https fallaba.
 * El cliente usa las autoridades raiz del JDK (CertificadosJdk), igual que el correo y Google.
 * <p>
 * C2 (SSRF): el servidor ya no descarga cualquier direccion. Antes se podia pedir una "foto" en
 * http://localhost:4848 (consola de GlassFish) o en http://169.254.169.254 (credenciales de AWS en
 * EC2), o pasar por una redireccion hacia la red interna. Ahora solo se aceptan http/https en los
 * puertos 80 y 443, a hosts que resuelven a direcciones publicas; las redirecciones se siguen a mano
 * (maximo 3) y cada salto se valida igual.
 */
final class ImagenesRemotas {
    static final String MENSAJE_IMAGEN_NO_VALIDA =
            "No se pudo obtener la imagen. Usa un enlace directo a una imagen JPG, PNG o WEBP de hasta 5 MB.";

    // Se lee un byte mas del limite de la capa de negocio para que ella rechace las imagenes muy pesadas.
    private static final long LIMITE_LECTURA = 5L * 1024 * 1024 + 1;
    private static final int MAXIMO_REDIRECCIONES = 3;
    // C2: las redirecciones no se siguen solas; una podria apuntar a la red interna.
    private static final HttpClient CLIENTE = HttpClient.newBuilder()
            .sslContext(CertificadosJdk.contextoSsl())
            .connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    private ImagenesRemotas() {
    }

    /** Agrega al anuncio una ImagenProducto por cada URL, con su peso y formato reales. */
    static void agregar(Anuncio anuncio, List<String> urls) throws BLException {
        agregar(anuncio, urls, List.of());
    }

    /**
     * Igual que agregar, pero las URLs que ya estaban guardadas (al editar) reutilizan su peso y
     * formato sin volver a descargarse.
     * L12-01: las guardadas se conservan con su id; el orden de la lista es el orden de las fotos
     * (la primera es la portada).
     */
    static void agregar(Anuncio anuncio, List<String> urls, List<ImagenProducto> guardadas) throws BLException {
        if (urls == null) {
            return;
        }
        for (String texto : urls) {
            if (texto == null || texto.isBlank()) {
                continue;
            }
            String url = texto.trim();
            ImagenProducto guardada = buscar(guardadas, url);
            anuncio.agregarImagen(guardada != null ? guardada : descargar(url));
        }
    }

    private static ImagenProducto buscar(List<ImagenProducto> guardadas, String url) {
        for (ImagenProducto imagen : guardadas) {
            if (url.equals(imagen.getUrl())) {
                return imagen;
            }
        }
        return null;
    }

    private static ImagenProducto descargar(String url) throws BLException {
        URI destino;
        try {
            destino = URI.create(url);
        } catch (IllegalArgumentException e) {
            throw new BLException(MENSAJE_IMAGEN_NO_VALIDA);
        }
        HttpResponse<InputStream> respuesta = pedir(destino);
        for (int saltos = 0; esRedireccion(respuesta.statusCode()); saltos++) {
            String siguiente = respuesta.headers().firstValue("Location").orElse(null);
            cerrar(respuesta);
            if (saltos >= MAXIMO_REDIRECCIONES || siguiente == null) {
                throw new BLException(MENSAJE_IMAGEN_NO_VALIDA);
            }
            try {
                destino = destino.resolve(siguiente);
            } catch (IllegalArgumentException e) {
                throw new BLException(MENSAJE_IMAGEN_NO_VALIDA);
            }
            respuesta = pedir(destino);
        }
        String tipo = respuesta.headers().firstValue("Content-Type").orElse("");
        if (respuesta.statusCode() != 200 || !tipo.toLowerCase(Locale.ROOT).startsWith("image/")) {
            cerrar(respuesta);
            throw new BLException(MENSAJE_IMAGEN_NO_VALIDA);
        }
        long peso;
        try (InputStream cuerpo = respuesta.body()) {
            peso = cuerpo.readNBytes((int) LIMITE_LECTURA).length;
        } catch (IOException e) {
            throw new BLException(MENSAJE_IMAGEN_NO_VALIDA);
        }
        ImagenProducto imagen = new ImagenProducto();
        imagen.setUrl(url);
        imagen.setPesoBytes(peso);
        imagen.setFormato(formato(tipo, url));
        return imagen;
    }

    /** Valida el destino (C2) y hace un solo GET, sin seguir redirecciones. */
    private static HttpResponse<InputStream> pedir(URI destino) throws BLException {
        validarDestino(destino);
        try {
            HttpRequest solicitud = HttpRequest.newBuilder(destino)
                    .timeout(Duration.ofSeconds(10))
                    // Algunos servidores rechazan las descargas sin un agente identificable.
                    .header("User-Agent", "ReUse/1.0 (marketplace academico PUCP)")
                    .header("Accept", "image/*")
                    .GET()
                    .build();
            return CLIENTE.send(solicitud, HttpResponse.BodyHandlers.ofInputStream());
        } catch (IllegalArgumentException | IOException e) {
            throw new BLException(MENSAJE_IMAGEN_NO_VALIDA);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BLException(MENSAJE_IMAGEN_NO_VALIDA);
        }
    }

    private static boolean esRedireccion(int estado) {
        return estado == 301 || estado == 302 || estado == 303 || estado == 307 || estado == 308;
    }

    /**
     * C2: solo http/https, sin usuario en la URL, en el puerto por defecto (80 o 443), y un host cuyas
     * direcciones sean todas publicas. El mensaje es siempre el mismo, para que la API no sirva para
     * explorar la red interna.
     */
    static void validarDestino(URI destino) throws BLException {
        String esquema = destino.getScheme() == null ? "" : destino.getScheme().toLowerCase(Locale.ROOT);
        if (!esquema.equals("http") && !esquema.equals("https")) {
            throw new BLException(MENSAJE_IMAGEN_NO_VALIDA);
        }
        String host = destino.getHost();
        if (host == null || host.isBlank() || destino.getRawUserInfo() != null) {
            throw new BLException(MENSAJE_IMAGEN_NO_VALIDA);
        }
        int puerto = destino.getPort();
        if (puerto != -1 && puerto != 80 && puerto != 443) {
            throw new BLException(MENSAJE_IMAGEN_NO_VALIDA);
        }
        InetAddress[] direcciones;
        try {
            direcciones = InetAddress.getAllByName(host);
        } catch (UnknownHostException | SecurityException e) {
            throw new BLException(MENSAJE_IMAGEN_NO_VALIDA);
        }
        for (InetAddress direccion : direcciones) {
            if (esDireccionInterna(direccion)) {
                throw new BLException(MENSAJE_IMAGEN_NO_VALIDA);
            }
        }
    }

    /** Direcciones que no son de internet: propia maquina, red privada, red de la nube, multicast... */
    static boolean esDireccionInterna(InetAddress direccion) {
        if (direccion.isAnyLocalAddress() || direccion.isLoopbackAddress() || direccion.isLinkLocalAddress()
                || direccion.isSiteLocalAddress() || direccion.isMulticastAddress()) {
            return true; // 0.0.0.0, 127/8, 169.254/16 (metadatos de AWS), 10/8, 172.16/12, 192.168/16, ::1, fe80::/10
        }
        byte[] b = direccion.getAddress();
        if (direccion instanceof Inet4Address) {
            int x = b[0] & 0xFF;
            int y = b[1] & 0xFF;
            return x == 0                                   // 0.0.0.0/8
                    || (x == 100 && y >= 64 && y <= 127)    // 100.64.0.0/10 (NAT del proveedor)
                    || (x == 192 && y == 0 && (b[2] & 0xFF) == 0) // 192.0.0.0/24
                    || (x == 198 && (y == 18 || y == 19))   // 198.18.0.0/15 (pruebas de red)
                    || x >= 240;                            // 240.0.0.0/4 y 255.255.255.255
        }
        if (direccion instanceof Inet6Address) {
            if ((b[0] & 0xFE) == 0xFC) {
                return true; // fc00::/7 (red privada IPv6)
            }
            if (esIPv4Incrustada(b)) {
                try {
                    // ::ffff:a.b.c.d o 64:ff9b::a.b.c.d: se valida la IPv4 que lleva dentro.
                    return esDireccionInterna(InetAddress.getByAddress(new byte[] {b[12], b[13], b[14], b[15]}));
                } catch (UnknownHostException e) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean esIPv4Incrustada(byte[] b) {
        boolean mapeada = true;   // ::ffff:0:0/96
        for (int i = 0; i < 10; i++) {
            mapeada &= b[i] == 0;
        }
        mapeada &= (b[10] & 0xFF) == 0xFF && (b[11] & 0xFF) == 0xFF;
        boolean nat64 = (b[0] & 0xFF) == 0x00 && (b[1] & 0xFF) == 0x64 && (b[2] & 0xFF) == 0xFF
                && (b[3] & 0xFF) == 0x9B;   // 64:ff9b::/96
        for (int i = 4; nat64 && i < 12; i++) {
            nat64 = b[i] == 0;
        }
        return mapeada || nat64;
    }

    private static void cerrar(HttpResponse<InputStream> respuesta) {
        try {
            respuesta.body().close();
        } catch (IOException ignored) {
            // La respuesta se descarta de todos modos.
        }
    }

    /** jpg, png, webp... segun el Content-Type; si no es claro, segun la extension de la URL. */
    private static String formato(String tipo, String url) {
        String subtipo = tipo.toLowerCase(Locale.ROOT).replace("image/", "").split(";")[0].trim();
        if (subtipo.equals("jpeg") || subtipo.equals("pjpeg")) {
            return "jpg";
        }
        if (!subtipo.isEmpty()) {
            return subtipo;
        }
        String ruta = URI.create(url).getPath();
        int punto = ruta == null ? -1 : ruta.lastIndexOf('.');
        return punto < 0 ? "" : ruta.substring(punto + 1).toLowerCase(Locale.ROOT);
    }
}
