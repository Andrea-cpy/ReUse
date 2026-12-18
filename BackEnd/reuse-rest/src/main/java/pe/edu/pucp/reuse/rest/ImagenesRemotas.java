package pe.edu.pucp.reuse.rest;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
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
 */
final class ImagenesRemotas {
    static final String MENSAJE_IMAGEN_NO_VALIDA =
            "No se pudo obtener la imagen. Usa un enlace directo a una imagen JPG, PNG o WEBP de hasta 5 MB.";

    // Se lee un byte mas del limite de la capa de negocio para que ella rechace las imagenes muy pesadas.
    private static final long LIMITE_LECTURA = 5L * 1024 * 1024 + 1;
    private static final HttpClient CLIENTE = HttpClient.newBuilder()
            .sslContext(CertificadosJdk.contextoSsl())
            .connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NORMAL)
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
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            throw new BLException(MENSAJE_IMAGEN_NO_VALIDA);
        }
        HttpResponse<InputStream> respuesta;
        try {
            HttpRequest solicitud = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(10))
                    // Algunos servidores rechazan las descargas sin un agente identificable.
                    .header("User-Agent", "ReUse/1.0 (marketplace academico PUCP)")
                    .header("Accept", "image/*")
                    .GET()
                    .build();
            respuesta = CLIENTE.send(solicitud, HttpResponse.BodyHandlers.ofInputStream());
        } catch (IllegalArgumentException | IOException e) {
            throw new BLException(MENSAJE_IMAGEN_NO_VALIDA);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BLException(MENSAJE_IMAGEN_NO_VALIDA);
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
