package com.masalle.server;

import com.masalle.dto.RoomRequest;
import com.masalle.model.Booking;
import com.masalle.model.Room;
import com.masalle.model.RoomStatus;
import com.masalle.server.service.exception.ConflictException;
import com.masalle.server.service.exception.NotFoundException;
import com.masalle.server.service.exception.ValidationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests metier des salles : CRUD, unicite, capacite, historique.
 */
class RoomServiceTest {

    @Test
    void createReadUpdateAndDeleteRoom(@TempDir Path tempDir) {
        TestServices services = TestServices.create(tempDir);

        Room created = services.roomService().createRoom(TestServices.roomRequest("Salle Test CRUD", 25));
        assertNotNull(created.getId());
        assertEquals("Salle Test CRUD", services.roomService().getRoom(created.getId()).getName());

        RoomRequest update = TestServices.roomRequest("Salle Test CRUD v2", 40);
        update.setStatus(RoomStatus.OUT_OF_SERVICE);
        Room updated = services.roomService().updateRoom(created.getId(), update);
        assertEquals("Salle Test CRUD v2", updated.getName());
        assertEquals(40, updated.getCapacity());
        assertEquals(RoomStatus.OUT_OF_SERVICE, updated.getStatus());

        services.roomService().deleteRoom(created.getId());
        assertThrows(NotFoundException.class, () -> services.roomService().getRoom(created.getId()));
    }

    @Test
    void duplicateNameIsRejected(@TempDir Path tempDir) {
        TestServices services = TestServices.create(tempDir);
        services.roomService().createRoom(TestServices.roomRequest("Salle Unique", 10));

        ConflictException ex = assertThrows(ConflictException.class,
                () -> services.roomService().createRoom(TestServices.roomRequest("Salle Unique", 20)));
        assertTrue(ex.getMessage().contains("deja le nom"), ex.getMessage());
    }

    @Test
    void invalidCapacityIsRejected(@TempDir Path tempDir) {
        TestServices services = TestServices.create(tempDir);

        RoomRequest zero = TestServices.roomRequest("Salle zero", 0);
        assertThrows(ValidationException.class, () -> services.roomService().createRoom(zero));

        RoomRequest tooBig = TestServices.roomRequest("Salle geante", 1001);
        assertThrows(ValidationException.class, () -> services.roomService().createRoom(tooBig));

        RoomRequest missing = TestServices.roomRequest("Salle sans capacite", 10);
        missing.setCapacity(null);
        assertThrows(ValidationException.class, () -> services.roomService().createRoom(missing));
    }

    @Test
    void cannotReduceCapacityBelowConfirmedBooking(@TempDir Path tempDir) {
        TestServices services = TestServices.create(tempDir);
        Room room = services.roomService().createRoom(TestServices.roomRequest("Salle capacite", 30));
        Booking booking = services.bookingService().createBooking(TestServices.bookingRequest(
                room.getId(), "Cours 25 personnes", "2030-03-01T09:00", "2030-03-01T11:00", 25));

        assertEquals(25, booking.getParticipants());

        RoomRequest tooSmall = TestServices.roomRequest("Salle capacite", 10);
        ConflictException ex = assertThrows(ConflictException.class,
                () -> services.roomService().updateRoom(room.getId(), tooSmall));
        assertTrue(ex.getMessage().contains("Capacite insuffisante"), ex.getMessage());
    }

    @Test
    void deleteIsRefusedWhenBookingHistoryExistsEvenCancelled(@TempDir Path tempDir) {
        TestServices services = TestServices.create(tempDir);
        Room room = services.roomService().createRoom(TestServices.roomRequest("Salle historique", 15));
        Booking booking = services.bookingService().createBooking(TestServices.bookingRequest(
                room.getId(), "Reservation annulee", "2030-03-02T09:00", "2030-03-02T10:00", 10));
        services.bookingService().cancelBooking(booking.getId());

        ConflictException ex = assertThrows(ConflictException.class,
                () -> services.roomService().deleteRoom(room.getId()));
        assertTrue(ex.getMessage().contains("historique"), ex.getMessage());
        assertNotNull(services.roomService().getRoom(room.getId()));
    }
}
