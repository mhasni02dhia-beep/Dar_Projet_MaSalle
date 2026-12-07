package com.masalle.server.rest;

import com.masalle.dto.StatusUpdateRequest;
import com.masalle.dto.StatsResponse;
import com.masalle.dto.RoomRequest;
import com.masalle.dto.UserAdminRequest;
import com.masalle.dto.UserView;
import com.masalle.model.Booking;
import com.masalle.model.BookingStatus;
import com.masalle.model.Role;
import com.masalle.model.Room;
import com.masalle.model.RoomStatus;
import com.masalle.server.security.AuthPrincipal;
import com.masalle.server.service.AuthService;
import com.masalle.server.service.BookingService;
import com.masalle.server.service.NotificationService;
import com.masalle.server.service.RoomService;
import com.masalle.server.service.UserService;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.PATCH;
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
 * Espace ADMIN : gestion globale des comptes, des salles et des reservations,
 * plus les statistiques. Chaque methode exige un token de role ADMIN verifie
 * cote serveur.
 *
 * GET    /api/admin/stats
 * GET    /api/admin/users
 * GET    /api/admin/users/{id}
 * POST   /api/admin/users
 * PUT    /api/admin/users/{id}
 * PATCH  /api/admin/users/{id}/status
 * DELETE /api/admin/users/{id}
 * GET    /api/admin/rooms
 * DELETE /api/admin/rooms/{id}
 * GET    /api/admin/bookings
 * PATCH  /api/admin/bookings/{id}/status
 */
@Path("/admin")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class AdminResource {
    private final AuthService authService;
    private final UserService userService;
    private final RoomService roomService;
    private final BookingService bookingService;
    private final NotificationService notificationService;

    @jakarta.inject.Inject
    public AdminResource(AuthService authService, UserService userService, RoomService roomService,
                         BookingService bookingService, NotificationService notificationService) {
        this.authService = authService;
        this.userService = userService;
        this.roomService = roomService;
        this.bookingService = bookingService;
        this.notificationService = notificationService;
    }

    @GET
    @Path("/stats")
    public StatsResponse stats(@HeaderParam("Authorization") String authorizationHeader) {
        admin(authorizationHeader);
        StatsResponse stats = new StatsResponse();
        List<UserView> users = userService.getAll();
        List<Room> rooms = roomService.getAllRooms();
        List<Booking> bookings = bookingService.getAllBookings();

        stats.setTotalUsers(users.size());
        stats.setUsers(users.stream().filter(u -> u.getRole() == Role.USER).count());
        stats.setOwners(users.stream().filter(u -> u.getRole() == Role.OWNER).count());
        stats.setAdmins(users.stream().filter(u -> u.getRole() == Role.ADMIN).count());
        stats.setTotalRooms(rooms.size());
        stats.setAvailableRooms(rooms.stream()
                .filter(r -> r.getStatus() == RoomStatus.AVAILABLE).count());
        stats.setTotalBookings(bookings.size());
        stats.setPendingRequests(count(bookings, BookingStatus.PENDING));
        stats.setAcceptedBookings(count(bookings, BookingStatus.ACCEPTED));
        stats.setRefusedBookings(count(bookings, BookingStatus.REFUSED));
        stats.setConfirmedBookings(count(bookings, BookingStatus.CONFIRMED));
        stats.setCancelledBookings(count(bookings, BookingStatus.CANCELLED));
        stats.setUnreadNotifications(notificationService.unreadCountAll());
        return stats;
    }

    @GET
    @Path("/users")
    public List<UserView> users(@HeaderParam("Authorization") String authorizationHeader) {
        admin(authorizationHeader);
        return userService.getAll();
    }

    @GET
    @Path("/users/{id}")
    public UserView user(@HeaderParam("Authorization") String authorizationHeader,
                         @PathParam("id") long id) {
        admin(authorizationHeader);
        return userService.get(id);
    }

    @POST
    @Path("/users")
    public Response createUser(@HeaderParam("Authorization") String authorizationHeader,
                               UserAdminRequest request, @Context UriInfo uriInfo) {
        admin(authorizationHeader);
        UserView created = userService.create(request);
        return Response.created(uriInfo.getAbsolutePathBuilder()
                        .path(created.getId().toString()).build())
                .entity(created)
                .build();
    }

    @PUT
    @Path("/users/{id}")
    public UserView updateUser(@HeaderParam("Authorization") String authorizationHeader,
                               @PathParam("id") long id, UserAdminRequest request) {
        AuthPrincipal principal = admin(authorizationHeader);
        return userService.update(principal.userId(), id, request);
    }

    @PATCH
    @Path("/users/{id}/status")
    public UserView updateUserStatus(@HeaderParam("Authorization") String authorizationHeader,
                                     @PathParam("id") long id, UserAdminRequest request) {
        AuthPrincipal principal = admin(authorizationHeader);
        return userService.updateStatus(principal.userId(), id,
                request == null ? null : request.getStatus());
    }

    @DELETE
    @Path("/users/{id}")
    public Response deleteUser(@HeaderParam("Authorization") String authorizationHeader,
                               @PathParam("id") long id) {
        AuthPrincipal principal = admin(authorizationHeader);
        userService.delete(principal.userId(), id);
        return Response.noContent().build();
    }

    @POST
    @Path("/rooms")
    public Response createRoom(@HeaderParam("Authorization") String authorizationHeader,
                               RoomRequest request, @Context UriInfo uriInfo) {
        AuthPrincipal principal = admin(authorizationHeader);
        if (request != null && request.getOwnerId() == null) {
            request.setOwnerId(principal.userId());
        }
        Room created = roomService.createRoom(request);
        return Response.created(uriInfo.getAbsolutePathBuilder()
                        .path(created.getId().toString()).build())
                .entity(created).build();
    }

    @PUT
    @Path("/rooms/{id}")
    public Room updateRoom(@HeaderParam("Authorization") String authorizationHeader,
                           @PathParam("id") long id, RoomRequest request) {
        admin(authorizationHeader);
        return roomService.updateRoom(id, request);
    }

    @GET
    @Path("/rooms")
    public List<Room> rooms(@HeaderParam("Authorization") String authorizationHeader) {
        admin(authorizationHeader);
        return roomService.getAllRooms();
    }

    @DELETE
    @Path("/rooms/{id}")
    public Response deleteRoom(@HeaderParam("Authorization") String authorizationHeader,
                               @PathParam("id") long id) {
        admin(authorizationHeader);
        roomService.deleteRoom(id);
        return Response.noContent().build();
    }

    @GET
    @Path("/bookings")
    public List<Booking> bookings(@HeaderParam("Authorization") String authorizationHeader) {
        admin(authorizationHeader);
        return bookingService.getAllBookings();
    }

    @PATCH
    @Path("/bookings/{id}/status")
    public Booking updateBookingStatus(@HeaderParam("Authorization") String authorizationHeader,
                                       @PathParam("id") long id, StatusUpdateRequest request) {
        AuthPrincipal principal = admin(authorizationHeader);
        return bookingService.adminSetStatus(principal.userId(), id, request);
    }

    private AuthPrincipal admin(String authorizationHeader) {
        return AuthSupport.requireRole(authService, authorizationHeader, Role.ADMIN);
    }

    private long count(List<Booking> bookings, BookingStatus status) {
        return bookings.stream().filter(b -> b.getStatus() == status).count();
    }
}
