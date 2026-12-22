package pe.edu.pucp.reuse.rest;

import java.net.URI;
import java.util.List;

import jakarta.ws.rs.Consumes;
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
import pe.edu.pucp.reuse.bl.BLException;
import pe.edu.pucp.reuse.bl.CanalChatBL;
import pe.edu.pucp.reuse.bl.CitaEntregaBL;
import pe.edu.pucp.reuse.bl.MensajeBL;
import pe.edu.pucp.reuse.bl.TransaccionBL;
import pe.edu.pucp.reuse.bl.impl.CanalChatBLImpl;
import pe.edu.pucp.reuse.bl.impl.CitaEntregaBLImpl;
import pe.edu.pucp.reuse.bl.impl.MensajeBLImpl;
import pe.edu.pucp.reuse.bl.impl.TransaccionBLImpl;
import pe.edu.pucp.reuse.modelo.mensajeria.CanalChat;
import pe.edu.pucp.reuse.modelo.transacciones.Transaccion;
import pe.edu.pucp.reuse.rest.dto.CanalChatDTO;
import pe.edu.pucp.reuse.rest.dto.CitaEntregaDTO;
import pe.edu.pucp.reuse.rest.dto.MensajeDTO;
import pe.edu.pucp.reuse.rest.dto.TransaccionDTO;
import pe.edu.pucp.reuse.rest.mapper.ChatMapper;
import pe.edu.pucp.reuse.rest.mapper.CitaEntregaMapper;
import pe.edu.pucp.reuse.rest.mapper.TransaccionMapper;

/**
 * RF-09: el comprador solicita un chat por un anuncio; el vendedor lo acepta o rechaza.
 * RF-08: una vez aceptado, ambos intercambian mensajes. RF-16: respuestas rapidas.
 */
@Path("/chats")
@Produces("application/json")
@Consumes("application/json")
public class ChatsResource {
    private final CanalChatBL chatBL;
    private final MensajeBL mensajeBL;
    private final TransaccionBL transaccionBL;
    private final CitaEntregaBL citaBL;

    @Context
    private UriInfo uriInfo;

    public ChatsResource() {
        chatBL = new CanalChatBLImpl();
        mensajeBL = new MensajeBLImpl();
        transaccionBL = new TransaccionBLImpl();
        citaBL = new CitaEntregaBLImpl();
    }

    @GET
    public Response listarPorUsuario(@QueryParam("usuario") int idUsuario) throws BLException {
        if (idUsuario <= 0) {
            return Respuestas.solicitudInvalida("Debe indicar el usuario");
        }
        List<CanalChatDTO> dtos = ChatMapper.chatsToDTOs(chatBL.listarPorUsuario(idUsuario));
        NombresUsuario nombres = new NombresUsuario();
        for (CanalChatDTO dto : dtos) {
            completarNombres(dto, nombres);
        }
        return Response.ok(dtos).build();
    }

    @GET
    @Path("/{id}")
    public Response findById(@PathParam("id") int id) throws BLException {
        CanalChat chat = chatBL.findById(id);
        if (chat == null) {
            return Respuestas.noEncontrado("El chat no existe o ya no está disponible");
        }
        CanalChatDTO dto = ChatMapper.toDTO(chat);
        completarNombres(dto, new NombresUsuario());
        return Response.ok(dto).build();
    }

    /** Solicitud de chat: {idAnuncio, idComprador}. Queda PENDIENTE hasta que el vendedor responda. */
    @POST
    public Response solicitar(CanalChatDTO chatDTO) throws BLException {
        if (chatDTO == null) {
            return Respuestas.solicitudInvalida("Debe enviar el anuncio y el comprador");
        }
        int id = chatBL.insert(ChatMapper.toModelo(chatDTO));
        URI uri = uriInfo.getAbsolutePathBuilder().path(String.valueOf(id)).build();
        return Response.created(uri).entity(ChatMapper.toDTO(chatBL.findById(id))).build();
    }

    @PUT
    @Path("/{id}/aceptar")
    public Response aceptar(@PathParam("id") int id) throws BLException {
        chatBL.aceptarSolicitud(id);
        return findById(id);
    }

    @PUT
    @Path("/{id}/rechazar")
    public Response rechazar(@PathParam("id") int id) throws BLException {
        chatBL.rechazarSolicitud(id);
        return findById(id);
    }

    @PUT
    @Path("/{id}/cerrar")
    public Response cerrar(@PathParam("id") int id) throws BLException {
        chatBL.cerrar(id);
        return findById(id);
    }

    /** C03: transaccion del anuncio y comprador del chat (la que esta en curso o la ultima); 404 si no hay. */
    @GET
    @Path("/{id}/transaccion")
    public Response transaccion(@PathParam("id") int id) throws BLException {
        Transaccion transaccion = transaccionBL.buscarPorChat(id);
        if (transaccion == null) {
            return Respuestas.noEncontrado("Esta conversación todavía no tiene una transacción.");
        }
        TransaccionDTO dto = TransaccionMapper.toDTO(transaccion);
        dto.setNombreVendedor(new NombresUsuario().de(dto.getIdVendedor()));
        return Response.ok(dto).build();
    }

    /**
     * C03 "Planear cita": {idPuntoEntrega, fechaHora} de quien la propone (?usuario=ID). Propone o
     * renegocia la cita de la transaccion del chat y deja un mensaje automatico en el chat.
     */
    @POST
    @Path("/{id}/cita")
    public Response planearCita(@PathParam("id") int id, @QueryParam("usuario") int idUsuario,
            CitaEntregaDTO citaDTO) throws BLException {
        if (citaDTO == null) {
            return Respuestas.solicitudInvalida("Indica el punto de entrega y la fecha y hora de la cita.");
        }
        int idCita = citaBL.planearDesdeChat(id, idUsuario, CitaEntregaMapper.toModelo(citaDTO));
        return Response.status(Response.Status.CREATED).entity(CitaEntregaMapper.toDTO(citaBL.findById(idCita))).build();
    }

    @GET
    @Path("/{id}/mensajes")
    public Response mensajes(@PathParam("id") int id) throws BLException {
        List<MensajeDTO> dtos = ChatMapper.mensajesToDTOs(mensajeBL.listarPorChat(id));
        NombresUsuario nombres = new NombresUsuario();
        for (MensajeDTO dto : dtos) {
            if (dto.getNombreEmisor() == null) {
                dto.setNombreEmisor(nombres.de(dto.getIdEmisor()));
            }
        }
        return Response.ok(dtos).build();
    }

    /** Mensaje libre: {contenido, idEmisor}. La BL valida que el chat este ACTIVO y que el emisor participe. */
    @POST
    @Path("/{id}/mensajes")
    public Response enviar(@PathParam("id") int id, MensajeDTO mensajeDTO) throws BLException {
        if (mensajeDTO == null) {
            return Respuestas.solicitudInvalida("Debe enviar el contenido y el emisor");
        }
        int idMensaje = mensajeBL.insert(ChatMapper.toModelo(mensajeDTO, id));
        return Response.status(Response.Status.CREATED).entity(ChatMapper.toDTO(mensajeBL.findById(idMensaje))).build();
    }

    /** Envia una respuesta rapida guardada del emisor (?emisor=ID). */
    @POST
    @Path("/{id}/respuestas-rapidas/{idRespuesta}")
    public Response enviarRespuestaRapida(@PathParam("id") int id, @PathParam("idRespuesta") int idRespuesta,
            @QueryParam("emisor") int idEmisor) throws BLException {
        int idMensaje = mensajeBL.enviarRespuestaRapida(id, idEmisor, idRespuesta);
        return Response.status(Response.Status.CREATED).entity(ChatMapper.toDTO(mensajeBL.findById(idMensaje))).build();
    }

    private static void completarNombres(CanalChatDTO dto, NombresUsuario nombres) throws BLException {
        if (dto.getNombreComprador() == null) {
            dto.setNombreComprador(nombres.de(dto.getIdComprador()));
        }
        dto.setNombreVendedor(nombres.de(dto.getIdVendedor()));
    }
}
