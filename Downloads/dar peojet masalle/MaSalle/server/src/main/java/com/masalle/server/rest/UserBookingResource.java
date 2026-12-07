package com.masalle.server.rest;

import com.masalle.dto.BookingRequest;
import com.masalle.model.Booking;
import com.masalle.server.security.AuthPrincipal;
import com.masalle.server.service.AuthService;
import com.masalle.server.service.BookingService;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;

import java.util.List;

/**
 * Reservations du compte connecte (espace USER).
 *
 * GET    /api/my/bookings       -> historique et demandes de l'utilisateur
 * POST   /api/my/bookings       -> cree une demande PENDING
 * GET    /api/my/bookings/{id}  -> detail d'une de ses reservations
 * DELETE /api/my/bookings/{id}  -> annule sa reservation (ligne conservee)
 *
 * Le user_id provient toujours du token Bearer, jamais du corps JSON : un
 * utilisateur ne peut donc pas reserver au nom d'un autre.
 */
@Path("/my/bookings")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class UserBookingResource {
    private final AuthService authService;
    private final BookingService bookingService;

    @jakarta.inject.Inject
    public UserBookingResource(AuthService authService, BookingService bookingService) {
        this.authService = authService;
        this.bookingService = bookingService;
    }

    @GET
    public List<Booking> list(@HeaderParam("Authorization") String authorizationHeader) {
        AuthPrincipal principal = AuthSupport.require(authService, authorizationHeader);
        return bookingService.getBookingsForUser(principal.userId());
    }

    @POST
    public Response create(@HeaderParam("Authorization") String authorizationHeader,
                           BookingRequest request, @Context UriInfo uriInfo) {
        AuthPrincipal principal = AuthSupport.require(authService, authorizationHeader);
        Booking created = bookingService.requestBooking(principal.userId(), request);
        return Response.created(uriInfo.getAbsolutePathBuilder()
                        .path(created.getId().toString()).build())
                .entity(created)
                .build();
    }

    @GET
    @Path("/{id}")
    public Booking get(@HeaderParam("Authorization") String authorizationHeader,
                       @PathParam("id") long id) {
        AuthPrincipal principal = AuthSupport.require(authService, authorizationHeader);
        return bookingService.getBookingForUser(principal.userId(), id);
    }

    @DELETE
    @Path("/{id}")
    public Booking cancel(@HeaderParam("Authorization") String authorizationHeader,
                          @PathParam("id") long id) {
        AuthPrincipal principal = AuthSupport.require(authService, authorizationHeader);
        return bookingService.cancelBookingAsUser(principal.userId(), id);
    }
}
