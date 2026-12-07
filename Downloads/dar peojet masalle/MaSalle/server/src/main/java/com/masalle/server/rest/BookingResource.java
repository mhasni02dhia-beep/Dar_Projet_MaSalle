package com.masalle.server.rest;

import com.masalle.dto.BookingRequest;
import com.masalle.model.Booking;
import com.masalle.server.service.BookingService;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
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
 * API REST des reservations.
 * GET    /api/bookings
 * GET    /api/bookings/{id}
 * POST   /api/bookings
 * DELETE /api/bookings/{id}  -> annulation logique (historique conserve)
 */
@Path("/bookings")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class BookingResource {
    private final BookingService bookingService;

    @jakarta.inject.Inject
    public BookingResource(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    @GET
    public List<Booking> listBookings() {
        return bookingService.getAllBookings();
    }

    @GET
    @Path("/{id}")
    public Booking getBooking(@PathParam("id") long id) {
        return bookingService.getBooking(id);
    }

    @POST
    public Response createBooking(BookingRequest request, @Context UriInfo uriInfo) {
        Booking created = bookingService.createBooking(request);
        return Response.created(uriInfo.getAbsolutePathBuilder().path(created.getId().toString()).build())
                .entity(created)
                .build();
    }

    /**
     * Annule la reservation. On renvoie 200 avec la reservation annulee afin que
     * le client puisse afficher cancelledAt ; la ligne n'est pas supprimee.
     */
    @DELETE
    @Path("/{id}")
    public Booking cancelBooking(@PathParam("id") long id) {
        return bookingService.cancelBooking(id);
    }
}
