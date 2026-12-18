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
import pe.edu.pucp.reuse.bl.impl.CarreraBLImpl;
import pe.edu.pucp.reuse.modelo.academico.Carrera;
import pe.edu.pucp.reuse.rest.dto.CarreraDTO;
import pe.edu.pucp.reuse.rest.mapper.AcademicoMapper;

/** C18: carreras de las facultades (administrador). */
@Path("/carreras")
@Produces("application/json")
@Consumes("application/json")
public class CarrerasResource {
    private final CarreraBL carreraBL;

    @Context
    private UriInfo uriInfo;

    public CarrerasResource() {
        carreraBL = new CarreraBLImpl();
    }

    /** Todas las carreras activas, con su facultad. */
    @GET
    public Response findAll() throws BLException {
        return Response.ok(AcademicoMapper.carrerasToDTOs(carreraBL.findAll())).build();
    }

    @GET
    @Path("/{id}")
    public Response findById(@PathParam("id") int id) throws BLException {
        Carrera carrera = carreraBL.findById(id);
        if (carrera == null || !carrera.isActivo()) {
            return Respuestas.noEncontrado("La carrera no existe o ya no está disponible.");
        }
        return Response.ok(AcademicoMapper.toDTO(carrera)).build();
    }

    @POST
    public Response insert(CarreraDTO dto) throws BLException {
        if (dto == null) {
            return Respuestas.solicitudInvalida("Debes enviar los datos de la carrera.");
        }
        int id = carreraBL.insert(AcademicoMapper.toModelo(dto));
        URI uri = uriInfo.getAbsolutePathBuilder().path(String.valueOf(id)).build();
        return Response.created(uri).entity(AcademicoMapper.toDTO(carreraBL.findById(id))).build();
    }

    @PUT
    @Path("/{id}")
    public Response update(@PathParam("id") int id, CarreraDTO dto) throws BLException {
        if (dto == null || id != dto.getIdCarrera()) {
            return Respuestas.solicitudInvalida("No se pudo guardar el cambio.");
        }
        carreraBL.update(AcademicoMapper.toModelo(dto));
        return Response.ok(AcademicoMapper.toDTO(carreraBL.findById(id))).build();
    }

    /** La capa de negocio impide eliminar la ultima carrera de una facultad o una carrera en uso. */
    @DELETE
    @Path("/{id}")
    public Response delete(@PathParam("id") int id) throws BLException {
        carreraBL.delete(id);
        return Response.noContent().build();
    }
}
