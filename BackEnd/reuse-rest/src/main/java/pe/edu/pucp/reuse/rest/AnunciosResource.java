package pe.edu.pucp.reuse.rest;

import java.net.URI;
import java.util.List;

import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import pe.edu.pucp.reuse.bl.AnuncioBL;
import pe.edu.pucp.reuse.bl.BLException;
import pe.edu.pucp.reuse.bl.ImagenProductoBL;
import pe.edu.pucp.reuse.bl.MaterialAcademicoBL;
import pe.edu.pucp.reuse.bl.OfertaBL;
import pe.edu.pucp.reuse.bl.impl.AnuncioBLImpl;
import pe.edu.pucp.reuse.bl.impl.ImagenProductoBLImpl;
import pe.edu.pucp.reuse.bl.impl.MaterialAcademicoBLImpl;
import pe.edu.pucp.reuse.bl.impl.OfertaBLImpl;
import pe.edu.pucp.reuse.modelo.catalogo.Anuncio;
import pe.edu.pucp.reuse.modelo.catalogo.MaterialAcademico;
import pe.edu.pucp.reuse.modelo.enums.CondicionMaterial;
import pe.edu.pucp.reuse.rest.dto.AnuncioDTO;
import pe.edu.pucp.reuse.rest.mapper.AnuncioMapper;
import pe.edu.pucp.reuse.rest.mapper.OfertaMapper;

/** RF-02: publicar, buscar con filtros, editar, archivar y eliminar anuncios. */
@Path("/anuncios")
@Produces("application/json")
@Consumes("application/json")
public class AnunciosResource {
    private final AnuncioBL anuncioBL;
    private final MaterialAcademicoBL materialBL;
    private final OfertaBL ofertaBL;
    private final ImagenProductoBL imagenBL;

    @Context
    private UriInfo uriInfo;

    public AnunciosResource() {
        anuncioBL = new AnuncioBLImpl();
        materialBL = new MaterialAcademicoBLImpl();
        ofertaBL = new OfertaBLImpl();
        imagenBL = new ImagenProductoBLImpl();
    }

    /**
     * Con ?vendedor=ID devuelve los anuncios de ese vendedor (cualquier estado).
     * Sin vendedor es el catalogo: solo DISPONIBLE, con filtros opcionales
     * texto, categoria, condicion, precioMin, precioMax, calificacionMin (1-5, reputacion del vendedor, C20),
     * nombreVendedor (C20) y excluirUsuario (el que busca; tambien
     * oculta los anuncios de usuarios con los que tiene un bloqueo activo, RF-10).
     * Con ?todos=true devuelve todos los anuncios en cualquier estado (moderacion, RF-14).
     */
    @GET
    public Response findAll(@QueryParam("vendedor") int idVendedor,
                            @QueryParam("texto") String texto,
                            @QueryParam("categoria") int idCategoria,
                            @QueryParam("condicion") String condicion,
                            @QueryParam("precioMin") Double precioMin,
                            @QueryParam("precioMax") Double precioMax,
                            @QueryParam("calificacionMin") int calificacionMinima,
                            @QueryParam("nombreVendedor") String nombreVendedor,
                            @QueryParam("excluirUsuario") int idUsuarioExcluido,
                            @QueryParam("todos") boolean todos,
                            @QueryParam("usuario") int idUsuario) throws BLException {
        List<Anuncio> anuncios;
        if (todos) {
            // RF-14: bandeja de moderacion del administrador (todos los estados).
            anuncios = anuncioBL.listarTodos();
        } else if (idVendedor > 0) {
            // Los ARCHIVADOS solo los ve el propio vendedor o un administrador (?usuario= de la sesion).
            anuncios = anuncioBL.listarPorVendedor(idVendedor, idUsuario);
        } else {
            CondicionMaterial filtroCondicion = condicion == null || condicion.isBlank()
                    ? null : CondicionMaterial.valueOf(condicion);
            anuncios = anuncioBL.buscar(texto, idCategoria, filtroCondicion, precioMin, precioMax,
                    calificacionMinima, nombreVendedor, idUsuarioExcluido);
        }
        return Response.ok(AnuncioMapper.toDTOs(anuncios)).build();
    }

    /**
     * Detalle para el usuario de la sesion (?usuario=ID). Un anuncio ARCHIVADO solo lo ven su vendedor
     * y los administradores: para el resto responde 404, como si no existiera.
     */
    @GET
    @Path("/{id}")
    public Response findById(@PathParam("id") int id, @QueryParam("usuario") int idUsuario) throws BLException {
        Anuncio anuncio = anuncioBL.obtenerVisible(id, idUsuario);
        if (anuncio == null) {
            return Respuestas.noEncontrado("El anuncio no está disponible");
        }
        return conMaterial(anuncio);
    }

    // Respuesta despues de una accion del vendedor o del administrador (archivar, republicar, moderar).
    private Response respuesta(int id) throws BLException {
        Anuncio anuncio = anuncioBL.findById(id);
        if (anuncio == null || !anuncio.isActivo()) {
            return Respuestas.noEncontrado("El anuncio no está disponible");
        }
        return conMaterial(anuncio);
    }

    private Response conMaterial(Anuncio anuncio) throws BLException {
        // El anuncio trae solo id y titulo del material: se completa con su categoria.
        MaterialAcademico material = materialBL.findById(anuncio.getMaterialAcademico().getIdMaterial());
        if (material != null) {
            anuncio.setMaterialAcademico(material);
        }
        return Response.ok(AnuncioMapper.toDTO(anuncio)).build();
    }

    /** Publica el anuncio con sus fotos (URLs en 'imagenes'); anuncio e imagenes se guardan en una sola transaccion. */
    @POST
    public Response insert(AnuncioDTO anuncioDTO) throws BLException {
        if (anuncioDTO == null) {
            return Respuestas.solicitudInvalida("Debe enviar los datos del anuncio");
        }
        Anuncio anuncio = AnuncioMapper.toModelo(anuncioDTO);
        ImagenesRemotas.agregar(anuncio, anuncioDTO.getImagenes());
        int id = anuncioBL.insert(anuncio);
        URI uri = uriInfo.getAbsolutePathBuilder().path(String.valueOf(id)).build();
        return Response.created(uri).entity(AnuncioMapper.toDTO(anuncioBL.findById(id))).build();
    }

    @PUT
    @Path("/{id}")
    public Response update(@PathParam("id") int id, AnuncioDTO anuncioDTO) throws BLException {
        if (anuncioDTO == null || id != anuncioDTO.getIdAnuncio()) {
            return Respuestas.solicitudInvalida("No se pudo guardar el cambio.");
        }
        // C11: 'imagenes' trae la lista completa de fotos; las que ya estaban guardadas no se vuelven a descargar.
        Anuncio anuncio = AnuncioMapper.toModelo(anuncioDTO);
        ImagenesRemotas.agregar(anuncio, anuncioDTO.getImagenes(), imagenBL.listarPorAnuncio(id));
        anuncioBL.update(anuncio);
        return Response.ok(AnuncioMapper.toDTO(anuncioBL.findById(id))).build();
    }

    /** Solo si el anuncio no tiene transacciones asociadas (lo valida la capa de negocio). */
    @DELETE
    @Path("/{id}")
    public Response delete(@PathParam("id") int id) throws BLException {
        anuncioBL.delete(id);
        return Response.noContent().build();
    }

    /** El vendedor retira su anuncio del catalogo (DISPONIBLE -> ARCHIVADO). */
    @PUT
    @Path("/{id}/archivar")
    public Response archivar(@PathParam("id") int id, @QueryParam("vendedor") int idVendedor) throws BLException {
        anuncioBL.archivar(id, idVendedor);
        return respuesta(id);
    }

    /** El vendedor vuelve a publicar su anuncio (ARCHIVADO -> DISPONIBLE). */
    @PUT
    @Path("/{id}/republicar")
    public Response republicar(@PathParam("id") int id, @QueryParam("vendedor") int idVendedor) throws BLException {
        anuncioBL.republicar(id, idVendedor);
        return respuesta(id);
    }

    /** RF-14 (administrador): ?accion=OBSERVAR | HABILITAR | ARCHIVAR. Se avisa al vendedor. */
    @PUT
    @Path("/{id}/moderar")
    public Response moderar(@PathParam("id") int id, @QueryParam("accion") String accion) throws BLException {
        anuncioBL.moderar(id, accion);
        return respuesta(id);
    }

    /** RF-17: ofertas recibidas por el anuncio (vista del vendedor). */
    @GET
    @Path("/{id}/ofertas")
    public Response ofertas(@PathParam("id") int id) throws BLException {
        return Response.ok(OfertaMapper.toDTOs(ofertaBL.listarPorAnuncio(id))).build();
    }
}
