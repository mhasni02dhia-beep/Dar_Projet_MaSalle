package com.masalle.server.rest;

import com.masalle.dto.DecisionRequest;
import com.masalle.dto.RoomRequest;
import com.masalle.model.Booking;
import com.masalle.model.Role;
import com.masalle.model.Room;
import com.masalle.server.security.AuthPrincipal;
import com.masalle.server.service.AuthService;
import com.masalle.server.service.BookingService;
import com.masalle.server.service.RoomService;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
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
 * Espace OWNER : un proprietaire ne voit et ne modifie que ses propres salles
 * et les demandes qui les concernent.
 *
 * GET    /api/owner/rooms
 * POST   /api/owner/rooms
 * PUT    /api/owner/rooms/{id}
 * DELETE /api/owner/rooms/{id}
 * GET    /api/owner/requests              -> demandes PENDING de ses salles
 * GET    /api/owner/bookings              -> toutes les reservations de ses salles
 * POST   /api/owner/requests/{id}/accept  -> acceptation (creneau verifie)
 * POST   /api/owner/requests/{id}/refuse  -> refus
 *
 * Toutes les operations sont filtrees par owner_id issu du token : un OWNER ne
 * peut jamais agir sur la salle d'un autre proprietaire.
 */
@Path("/owner")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class OwnerResource {
    private final AuthService authService;
    private final RoomService roomService;
    private final BookingService bookingService;

    @jakarta.inject.Inject
    public OwnerResource(AuthService authService, RoomService roomService,
                         BookingService bookingService) {
        this.authService = authService;
        this.roomService = roomService;
        this.bookingService = bookingService;
    }

    @GET
    @Path("/rooms")
    public List<Room> rooms(@HeaderParam("Authorization") String authorizationHeader) {
        AuthPrincipal principal = owner(authorizationHeader);
        return roomService.getRoomsForOwner(principal.userId());
    }

    @POST
    @Path("/rooms")
    public Response createRoom(@HeaderParam("Authorization") String authorizationHeader,
                               RoomRequest request, @Context UriInfo uriInfo) {
        AuthPrincipal principal = owner(authorizationHeader);
        Room created = roomService.createRoomForOwner(principal.userId(), request);
        return Response.created(uriInfo.getAbsolutePathBuilder()
                        .path(created.getId().toString()).build())
                .entity(created)
                .build();
    }

    @PUT
    @Path("/rooms/{id}")
    public Room updateRoom(@HeaderParam("Authorization") String authorizationHeader,
                           @PathParam("id") long id, RoomRequest request) {
        AuthPrincipal principal = owner(authorizationHeader);
        return roomService.updateRoomForOwner(principal.userId(), id, request);
    }

    @DELETE
    @Path("/rooms/{id}")
    public Response deleteRoom(@HeaderParam("Authorization") String authorizationHeader,
                               @PathParam("id") long id) {
        AuthPrincipal principal = owner(authorizationHeader);
        roomService.deleteRoomForOwner(principal.userId(), id);
        return Response.noContent().build();
    }

    @GET
    @Path("/requests")
    public List<Booking> requests(@HeaderParam("Authorization") String authorizationHeader) {
        AuthPrincipal principal = owner(authorizationHeader);
        return bookingService.getRequestsForOwner(principal.userId());
    }

    @GET
    @Path("/bookings")
    public List<Booking> bookings(@HeaderParam("Authorization") String authorizationHeader) {
        AuthPrincipal principal = owner(authorizationHeader);
        return bookingService.getBookingsForOwner(principal.userId());
    }

    @POST
    @Path("/requests/{id}/accept")
    public Booking accept(@HeaderParam("Authorization") String authorizationHeader,
                          @PathParam("id") long id, DecisionRequest request) {
        AuthPrincipal principal = owner(authorizationHeader);
        return bookingService.acceptRequest(principal.userId(), id,
                request == null ? null : request.getComment());
    }

    @POST
    @Path("/requests/{id}/refuse")
    public Booking refuse(@HeaderParam("Authorization") String authorizationHeader,
                          @PathParam("id") long id, DecisionRequest request) {
        AuthPrincipal principal = owner(authorizationHeader);
        return bookingService.refuseRequest(principal.userId(), id,
                request == null ? null : request.getComment());
    }

    private AuthPrincipal owner(String authorizationHeader) {
        return AuthSupport.requireRole(authService, authorizationHeader, Role.OWNER);
    }
}
