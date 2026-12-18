package pe.edu.pucp.reuse.rest;

import java.net.URI;

import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;
import pe.edu.pucp.reuse.bl.BLException;
import pe.edu.pucp.reuse.bl.MaterialAcademicoBL;
import pe.edu.pucp.reuse.bl.impl.MaterialAcademicoBLImpl;
import pe.edu.pucp.reuse.modelo.catalogo.MaterialAcademico;
import pe.edu.pucp.reuse.rest.dto.MaterialAcademicoDTO;
import pe.edu.pucp.reuse.rest.mapper.MaterialAcademicoMapper;

/**
 * Materiales academicos: combo al publicar un anuncio y gestion del administrador (C02).
 * Un estudiante tambien puede registrar un material desde el formulario del anuncio.
 */
@Path("/materiales")
@Produces("application/json")
@Consumes("application/json")
public class MaterialesResource {
    private final MaterialAcademicoBL materialBL;

    @Context
    private UriInfo uriInfo;

    public MaterialesResource() {
        materialBL = new MaterialAcademicoBLImpl();
    }

    @GET
    public Response findAll() throws BLException {
        return Response.ok(MaterialAcademicoMapper.toDTOs(materialBL.findAll())).build();
    }

    @GET
    @Path("/{id}")
    public Response findById(@PathParam("id") int id) throws BLException {
        MaterialAcademico material = materialBL.findById(id);
        if (material == null || !material.isActivo()) {
            return Respuestas.noEncontrado("El material académico no existe o ya no está disponible.");
        }
        return Response.ok(MaterialAcademicoMapper.toDTO(material)).build();
    }

    @POST
    public Response insert(MaterialAcademicoDTO dto) throws BLException {
        if (dto == null) {
            return Respuestas.solicitudInvalida("Debes enviar los datos del material académico.");
        }
        int id = materialBL.insert(MaterialAcademicoMapper.toModelo(dto));
        URI uri = uriInfo.getAbsolutePathBuilder().path(String.valueOf(id)).build();
        return Response.created(uri).entity(MaterialAcademicoMapper.toDTO(materialBL.findById(id))).build();
    }

    @PUT
    @Path("/{id}")
    public Response update(@PathParam("id") int id, MaterialAcademicoDTO dto) throws BLException {
        if (dto == null || id != dto.getIdMaterial()) {
            return Respuestas.solicitudInvalida("No se pudo guardar el cambio.");
        }
        materialBL.update(MaterialAcademicoMapper.toModelo(dto));
        return Response.ok(MaterialAcademicoMapper.toDTO(materialBL.findById(id))).build();
    }

    /** La capa de negocio impide eliminar un material con anuncios o el ultimo de su categoria. */
    @DELETE
    @Path("/{id}")
    public Response delete(@PathParam("id") int id) throws BLException {
        materialBL.delete(id);
        return Response.noContent().build();
    }
}
