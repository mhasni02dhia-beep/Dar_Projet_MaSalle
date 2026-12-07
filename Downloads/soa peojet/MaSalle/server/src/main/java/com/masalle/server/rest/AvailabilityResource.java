package com.masalle.server.rest;

import com.masalle.server.service.Availability;
import com.masalle.server.service.BookingService;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;

/**
 * Disponibilite d'une salle pour un creneau, reutilisant BookingService :
 * calendrier, conflits, capacite-independant, statut et validation. Le statut
 * horaire renvoie available=true/false avec un message explicite. Aucune
 * reservation n'est creee par cette sonde.
 */
@Path("/rooms/{id}/availability")
@Produces(MediaType.APPLICATION_JSON)
public class AvailabilityResource {
    private final BookingService bookingService;

    @Inject
    public AvailabilityResource(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    @GET
    public Availability check(@PathParam("id") long id,
                              @QueryParam("startDateTime") String startDateTime,
                              @QueryParam("endDateTime") String endDateTime) {
        return bookingService.checkAvailability(id, startDateTime, endDateTime);
    }
}
