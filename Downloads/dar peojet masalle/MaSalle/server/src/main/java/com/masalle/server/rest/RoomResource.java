package com.masalle.server.rest;

import com.masalle.dto.RoomRequest;
import com.masalle.model.Room;
import com.masalle.server.service.RoomService;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;

import java.util.List;

/**
 * API REST des salles.
 * GET    /api/rooms
 * GET    /api/rooms/{id}
 * POST   /api/rooms
 * PUT    /api/rooms/{id}
 * DELETE /api/rooms/{id}
 */
@Path("/rooms")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class RoomResource {
    private final RoomService roomService;

    @jakarta.inject.Inject
    public RoomResource(RoomService roomService) {
        this.roomService = roomService;
    }

    @GET
    public List<Room> listRooms() {
        return roomService.getAllRooms();
    }

    @GET
    @Path("/{id}")
    public Room getRoom(@PathParam("id") long id) {
        return roomService.getRoom(id);
    }

    @POST
    public Response createRoom(RoomRequest request, @Context UriInfo uriInfo) {
        Room created = roomService.createRoom(request);
        return Response.created(uriInfo.getAbsolutePathBuilder().path(created.getId().toString()).build())
                .entity(created)
                .build();
    }

    @PUT
    @Path("/{id}")
    public Room updateRoom(@PathParam("id") long id, RoomRequest request) {
        return roomService.updateRoom(id, request);
    }

    @DELETE
    @Path("/{id}")
    public Response deleteRoom(@PathParam("id") long id) {
        roomService.deleteRoom(id);
        return Response.noContent().build();
    }
}
