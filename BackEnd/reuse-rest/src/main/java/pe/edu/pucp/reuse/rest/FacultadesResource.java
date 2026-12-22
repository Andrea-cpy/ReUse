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
import pe.edu.pucp.reuse.bl.CarreraBL;
import pe.edu.pucp.reuse.bl.FacultadBL;
import pe.edu.pucp.reuse.bl.impl.CarreraBLImpl;
import pe.edu.pucp.reuse.bl.impl.FacultadBLImpl;
import pe.edu.pucp.reuse.modelo.academico.Facultad;
import pe.edu.pucp.reuse.rest.dto.FacultadDTO;
import pe.edu.pucp.reuse.rest.mapper.AcademicoMapper;

/** Facultades y sus carreras: combos del registro y del perfil, y gestion del administrador (C18). */
@Path("/facultades")
@Produces("application/json")
@Consumes("application/json")
public class FacultadesResource {
    private final FacultadBL facultadBL;
    private final CarreraBL carreraBL;

    @Context
    private UriInfo uriInfo;

    public FacultadesResource() {
        facultadBL = new FacultadBLImpl();
        carreraBL = new CarreraBLImpl();
    }

    @GET
    public Response findAll() throws BLException {
        return Response.ok(AcademicoMapper.facultadesToDTOs(facultadBL.findAll())).build();
    }

    /** La facultad con sus carreras activas. */
    @GET
    @Path("/{id}")
    public Response findById(@PathParam("id") int id) throws BLException {
        Facultad facultad = facultadBL.findById(id);
        if (facultad == null || !facultad.isActivo()) {
            return Respuestas.noEncontrado("La facultad no existe o ya no está disponible.");
        }
        FacultadDTO dto = AcademicoMapper.toDTO(facultad);
        dto.setCarreras(AcademicoMapper.carrerasToDTOs(carreraBL.listarPorFacultad(id)));
        return Response.ok(dto).build();
    }

    @GET
    @Path("/{id}/carreras")
    public Response carreras(@PathParam("id") int idFacultad) throws BLException {
        return Response.ok(AcademicoMapper.carrerasToDTOs(carreraBL.listarPorFacultad(idFacultad))).build();
    }

    /** Registra la facultad junto con sus carreras (al menos una). */
    @POST
    public Response insert(FacultadDTO dto) throws BLException {
        if (dto == null) {
            return Respuestas.solicitudInvalida("Debes enviar los datos de la facultad.");
        }
        int id = facultadBL.insert(AcademicoMapper.toModelo(dto));
        URI uri = uriInfo.getAbsolutePathBuilder().path(String.valueOf(id)).build();
        return Response.created(uri).entity(AcademicoMapper.toDTO(facultadBL.findById(id))).build();
    }

    /** Cambia el nombre; las carreras se gestionan en /carreras. */
    @PUT
    @Path("/{id}")
    public Response update(@PathParam("id") int id, FacultadDTO dto) throws BLException {
        if (dto == null || id != dto.getIdFacultad()) {
            return Respuestas.solicitudInvalida("No se pudo guardar el cambio.");
        }
        facultadBL.update(AcademicoMapper.toModelo(dto));
        return Response.ok(AcademicoMapper.toDTO(facultadBL.findById(id))).build();
    }

    /** Deshabilita la facultad y sus carreras (la capa de negocio verifica que nadie las use). */
    @DELETE
    @Path("/{id}")
    public Response delete(@PathParam("id") int id) throws BLException {
        facultadBL.delete(id);
        return Response.noContent().build();
    }
}
