package com.masalle.server;

import com.masalle.dto.BookingRequest;
import com.masalle.model.Booking;
import com.masalle.model.BookingStatus;
import com.masalle.model.Room;
import com.masalle.model.RoomStatus;
import com.masalle.server.service.Availability;
import com.masalle.server.service.exception.ConflictException;
import com.masalle.server.service.exception.NotFoundException;
import com.masalle.server.service.exception.ValidationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests du coeur metier : creation, chevauchement, capacite, annulation et
 * disponibilite. Ces regles sont partagees par REST et SOAP.
 */
class BookingServiceTest {

    @Test
    void createBookingNormalizesDatesAndFillsRoom(@TempDir Path tempDir) {
        TestServices services = TestServices.create(tempDir);
        Room room = services.roomService().createRoom(TestServices.roomRequest("Salle creation", 20));

        Booking booking = services.bookingService().createBooking(TestServices.bookingRequest(
                room.getId(), "Cours SOA", "2030-04-01T09:00", "2030-04-01T10:30", 18));

        assertNotNull(booking.getId());
        assertEquals(BookingStatus.CONFIRMED, booking.getStatus());
        assertEquals("2030-04-01T09:00:00", booking.getStartDateTime());
        assertEquals("2030-04-01T10:30:00", booking.getEndDateTime());
        assertEquals(room.getName(), booking.getRoomName());
        assertEquals(1, services.bookingService().getAllBookings().size());
    }

    @Test
    void overlappingBookingIsRejected(@TempDir Path tempDir) {
        TestServices services = TestServices.create(tempDir);
        Room room = services.roomService().createRoom(TestServices.roomRequest("Salle conflit", 20));
        services.bookingService().createBooking(TestServices.bookingRequest(
                room.getId(), "Premiere", "2030-04-02T09:00", "2030-04-02T11:00", 10));

        ConflictException ex = assertThrows(ConflictException.class,
                () -> services.bookingService().createBooking(TestServices.bookingRequest(
                        room.getId(), "Deuxieme", "2030-04-02T10:00", "2030-04-02T12:00", 10)));
        assertTrue(ex.getMessage().contains("Chevauchement"), ex.getMessage());
        assertEquals(1, services.bookingService().getAllBookings().size(),
                "La reservation en conflit ne doit pas etre inseree");
    }

    @Test
    void adjacentBookingsAreAllowed(@TempDir Path tempDir) {
        TestServices services = TestServices.create(tempDir);
        Room room = services.roomService().createRoom(TestServices.roomRequest("Salle adjacente", 20));
        services.bookingService().createBooking(TestServices.bookingRequest(
                room.getId(), "Matin", "2030-04-03T09:00", "2030-04-03T10:00", 10));

        Booking second = services.bookingService().createBooking(TestServices.bookingRequest(
                room.getId(), "Suite", "2030-04-03T10:00", "2030-04-03T11:00", 10));

        assertNotNull(second.getId(), "Deux creneaux qui se touchent ne se chevauchent pas");
        assertEquals(2, services.bookingService().getAllBookings().size());
    }

    @Test
    void capacityExceededIsRejected(@TempDir Path tempDir) {
        TestServices services = TestServices.create(tempDir);
        Room room = services.roomService().createRoom(TestServices.roomRequest("Petite salle", 12));

        ValidationException ex = assertThrows(ValidationException.class,
                () -> services.bookingService().createBooking(TestServices.bookingRequest(
                        room.getId(), "Trop de monde", "2030-04-04T09:00", "2030-04-04T10:00", 13)));
        assertTrue(ex.getMessage().contains("Capacite depassee"), ex.getMessage());
    }

    @Test
    void outOfServiceRoomCannotBeBooked(@TempDir Path tempDir) {
        TestServices services = TestServices.create(tempDir);
        Room room = services.roomService().createRoom(TestServices.roomRequest("Salle fermee", 20));
        var update = TestServices.roomRequest("Salle fermee", 20);
        update.setStatus(RoomStatus.OUT_OF_SERVICE);
        services.roomService().updateRoom(room.getId(), update);

        ConflictException ex = assertThrows(ConflictException.class,
                () -> services.bookingService().createBooking(TestServices.bookingRequest(
                        room.getId(), "Cours", "2030-04-05T09:00", "2030-04-05T10:00", 10)));
        assertTrue(ex.getMessage().contains("hors service"), ex.getMessage());

        Availability availability = services.bookingService()
                .checkAvailability(room.getId(), "2030-04-05T09:00", "2030-04-05T10:00");
        assertFalse(availability.available());
    }

    @Test
    void cancellationKeepsHistoryAndFreesTheSlot(@TempDir Path tempDir) {
        TestServices services = TestServices.create(tempDir);
        Room room = services.roomService().createRoom(TestServices.roomRequest("Salle annulation", 20));
        Booking booking = services.bookingService().createBooking(TestServices.bookingRequest(
                room.getId(), "A annuler", "2030-04-06T09:00", "2030-04-06T10:00", 10));

        Booking cancelled = services.bookingService().cancelBooking(booking.getId());
        assertEquals(BookingStatus.CANCELLED, cancelled.getStatus());
        assertNotNull(cancelled.getCancelledAt());

        List<Booking> bookings = services.bookingService().getAllBookings();
        assertEquals(1, bookings.size(), "L'annulation ne supprime pas la ligne");
        assertEquals(BookingStatus.CANCELLED, bookings.get(0).getStatus());

        assertThrows(ConflictException.class,
                () -> services.bookingService().cancelBooking(booking.getId()),
                "Une seconde annulation est un conflit");

        Booking replacement = services.bookingService().createBooking(TestServices.bookingRequest(
                room.getId(), "Remplacement", "2030-04-06T09:00", "2030-04-06T10:00", 10));
        assertNotNull(replacement.getId(), "Un creneau annule redevient disponible");
        assertEquals(2, services.bookingService().getAllBookings().size());
    }

    @Test
    void availabilityReflectsExistingBookings(@TempDir Path tempDir) {
        TestServices services = TestServices.create(tempDir);
        Room room = services.roomService().createRoom(TestServices.roomRequest("Salle dispo", 20));

        Availability before = services.bookingService()
                .checkAvailability(room.getId(), "2030-04-07T09:00", "2030-04-07T10:00");
        assertTrue(before.available());
        assertTrue(before.message().contains("disponible"));

        services.bookingService().createBooking(TestServices.bookingRequest(
                room.getId(), "Cours", "2030-04-07T09:00", "2030-04-07T10:00", 10));

        Availability after = services.bookingService()
                .checkAvailability(room.getId(), "2030-04-07T09:30", "2030-04-07T10:30");
        assertFalse(after.available());
        assertTrue(after.message().contains("indisponible"), after.message());
    }

    @Test
    void invalidDatesAndUnknownRoomAreRejected(@TempDir Path tempDir) {
        TestServices services = TestServices.create(tempDir);
        Room room = services.roomService().createRoom(TestServices.roomRequest("Salle validation", 20));

        BookingRequest reversed = TestServices.bookingRequest(
                room.getId(), "Invalide", "2030-04-08T11:00", "2030-04-08T09:00", 10);
        assertThrows(ValidationException.class, () -> services.bookingService().createBooking(reversed));

        BookingRequest malformed = TestServices.bookingRequest(
                room.getId(), "Invalide", "demain", "2030-04-08T11:00", 10);
        assertThrows(ValidationException.class, () -> services.bookingService().createBooking(malformed));

        BookingRequest missingTitle = TestServices.bookingRequest(
                room.getId(), " ", "2030-04-08T09:00", "2030-04-08T10:00", 10);
        assertThrows(ValidationException.class, () -> services.bookingService().createBooking(missingTitle));

        BookingRequest unknownRoom = TestServices.bookingRequest(
                9999, "Invalide", "2030-04-08T09:00", "2030-04-08T10:00", 10);
        assertThrows(NotFoundException.class, () -> services.bookingService().createBooking(unknownRoom));

        assertThrows(NotFoundException.class, () -> services.bookingService().getBooking(9999));
    }
}
