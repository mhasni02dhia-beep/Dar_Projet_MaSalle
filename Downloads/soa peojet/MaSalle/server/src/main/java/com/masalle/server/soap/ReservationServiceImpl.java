package com.masalle.server.soap;

import com.masalle.dto.BookingRequest;
import com.masalle.model.Booking;
import com.masalle.server.service.Availability;
import com.masalle.server.service.BookingService;
import com.masalle.server.service.exception.ConflictException;
import com.masalle.server.service.exception.NotFoundException;
import com.masalle.server.service.exception.ValidationException;
import com.masalle.soap.dto.AvailabilityResult;
import com.masalle.soap.dto.BookingResult;
import com.masalle.soap.dto.OperationResult;
import jakarta.jws.WebService;

import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Implementation du service SOAP. Elle delegue entierement au meme
 * BookingService que l'API REST : une seule source de verite metier, une seule
 * base SQLite. On ne duplique donc pas les regles de chevauchement ou de capacite.
 */
@WebService(endpointInterface = "com.masalle.server.soap.ReservationService",
        serviceName = "ReservationService",
        portName = "ReservationServicePort",
        targetNamespace = ReservationService.NAMESPACE)
public class ReservationServiceImpl implements ReservationService {
    private static final Logger LOGGER = Logger.getLogger(ReservationServiceImpl.class.getName());

    private final BookingService bookingService;

    public ReservationServiceImpl(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    @Override
    public AvailabilityResult checkRoomAvailability(long roomId, String startDateTime, String endDateTime) {
        try {
            Availability availability = bookingService.checkAvailability(roomId, startDateTime, endDateTime);
            return new AvailabilityResult(availability.available(), availability.roomId(),
                    availability.roomName(), availability.capacity(), availability.message());
        } catch (NotFoundException | ValidationException ex) {
            return new AvailabilityResult(false, roomId, null, null, ex.getMessage());
        }
    }

    @Override
    public BookingResult bookRoom(long roomId, String title, String organizer, int participants,
                                  String startDateTime, String endDateTime) {
        try {
            BookingRequest request = new BookingRequest(roomId, title, organizer, participants,
                    startDateTime, endDateTime);
            Booking booking = bookingService.createBooking(request);

            BookingResult result = new BookingResult();
            result.setSuccess(true);
            result.setBookingId(booking.getId());
            result.setStatus(booking.getStatus().name());
            result.setRoomId(booking.getRoomId());
            result.setRoomName(booking.getRoomName());
            result.setTitle(booking.getTitle());
            result.setOrganizer(booking.getOrganizer());
            result.setParticipants(booking.getParticipants());
            result.setStartDateTime(booking.getStartDateTime());
            result.setEndDateTime(booking.getEndDateTime());
            result.setMessage("Reservation creee avec succes (id=" + booking.getId() + ").");
            return result;
        } catch (NotFoundException | ValidationException | ConflictException ex) {
            return BookingResult.failure(ex.getMessage());
        } catch (RuntimeException ex) {
            LOGGER.log(Level.SEVERE, "Erreur technique pendant bookRoom", ex);
            throw ex; // JAX-WS renvoie alors une SOAP Fault (erreur serveur).
        }
    }

    @Override
    public OperationResult cancelBooking(long bookingId) {
        try {
            Booking booking = bookingService.cancelBooking(bookingId);
            return new OperationResult(true, booking.getId(), booking.getStatus().name(),
                    "Reservation #" + booking.getId() + " annulee. L'historique est conserve.");
        } catch (NotFoundException | ValidationException | ConflictException ex) {
            return OperationResult.failure(ex.getMessage());
        } catch (RuntimeException ex) {
            LOGGER.log(Level.SEVERE, "Erreur technique pendant cancelBooking", ex);
            throw ex;
        }
    }
}
