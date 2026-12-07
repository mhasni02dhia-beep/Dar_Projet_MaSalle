package com.masalle.server;

import com.masalle.model.Booking;
import com.masalle.model.BookingStatus;
import com.masalle.model.Room;
import com.masalle.server.config.DatabaseManager;
import com.masalle.server.dao.BookingDao;
import com.masalle.server.dao.RoomDao;
import com.masalle.server.service.BookingService;
import com.masalle.server.service.RoomService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifie que les donnees survivent a un redemarrage complet de la couche
 * d'acces : on reconstruit DatabaseManager et les services sur le meme fichier.
 */
class PersistenceTest {

    @Test
    void roomsAndBookingsSurviveRestart(@TempDir Path tempDir) {
        Path databasePath = tempDir.resolve("masalle.db");

        DatabaseManager firstDatabase = new DatabaseManager(databasePath);
        firstDatabase.initialize();
        RoomService firstRoomService = new RoomService(new RoomDao(firstDatabase), new BookingDao(firstDatabase));
        BookingService firstBookingService = new BookingService(firstDatabase,
                new RoomDao(firstDatabase), new BookingDao(firstDatabase));

        Room room = firstRoomService.createRoom(TestServices.roomRequest("Salle persistante", 33));
        Booking booking = firstBookingService.createBooking(TestServices.bookingRequest(
                room.getId(), "Reservation persistante", "2030-06-01T09:00", "2030-06-01T11:00", 30));

        // Nouvelle instance : equivalent d'un arret puis redemarrage du serveur.
        DatabaseManager secondDatabase = new DatabaseManager(databasePath);
        secondDatabase.initialize();
        RoomDao secondRoomDao = new RoomDao(secondDatabase);
        BookingDao secondBookingDao = new BookingDao(secondDatabase);
        RoomService secondRoomService = new RoomService(secondRoomDao, secondBookingDao);
        BookingService secondBookingService = new BookingService(secondDatabase, secondRoomDao, secondBookingDao);

        Room reloadedRoom = secondRoomService.getRoom(room.getId());
        Booking reloadedBooking = secondBookingService.getBooking(booking.getId());

        assertEquals("Salle persistante", reloadedRoom.getName());
        assertEquals(33, reloadedRoom.getCapacity());
        assertEquals("Reservation persistante", reloadedBooking.getTitle());
        assertEquals(BookingStatus.CONFIRMED, reloadedBooking.getStatus());
        assertEquals(30, reloadedBooking.getParticipants());
        assertTrue(secondRoomService.getAllRooms().size() >= 4,
                "Les trois salles de demonstration et la salle creee doivent etre presentes");
    }

    @Test
    void cancellationSurvivesRestart(@TempDir Path tempDir) {
        Path databasePath = tempDir.resolve("masalle.db");
        TestServices first = TestServices.create(tempDir);
        Room room = first.roomService().createRoom(TestServices.roomRequest("Salle annulee persistante", 10));
        Booking booking = first.bookingService().createBooking(TestServices.bookingRequest(
                room.getId(), "A annuler", "2030-06-02T09:00", "2030-06-02T10:00", 5));
        first.bookingService().cancelBooking(booking.getId());

        DatabaseManager secondDatabase = new DatabaseManager(databasePath);
        secondDatabase.initialize();
        BookingDao bookingDao = new BookingDao(secondDatabase);
        BookingService bookingService = new BookingService(secondDatabase, new RoomDao(secondDatabase), bookingDao);

        Booking reloaded = bookingService.getBooking(booking.getId());
        assertEquals(BookingStatus.CANCELLED, reloaded.getStatus());
        assertTrue(reloaded.getCancelledAt() != null && !reloaded.getCancelledAt().isBlank());
    }
}
