package com.masalle.client.api;

import com.masalle.dto.AuthResponse;
import com.masalle.dto.BookingRequest;
import com.masalle.dto.LoginRequest;
import com.masalle.dto.RoomRequest;
import com.masalle.dto.UserView;
import com.masalle.model.Booking;
import com.masalle.model.BookingStatus;
import com.masalle.model.Room;
import com.masalle.model.RoomStatus;
import com.masalle.model.RoomType;
import com.masalle.client.ClientTestSupport;
import com.masalle.server.config.DatabaseManager;
import com.masalle.server.rest.RestServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests du client REST utilise par JavaFX. On demarre un vrai serveur Jersey
 * sur un port libre : aucune couche n'est simulee.
 */
class RestClientTest {
    @TempDir
    static Path tempDir;

    private static RestServer server;
    private static RestClient client;

    @BeforeAll
    static void startServer() {
        ClientTestSupport services = ClientTestSupport.create(tempDir);
        int port = ClientTestSupport.freePort();
        server = new RestServer(services.roomService(), services.bookingService(),
                services.databaseManager(), port);
        server.start();
        client = new RestClient("http://localhost:" + port + "/api");
    }

    @AfterAll
    static void stopServer() {
        if (server != null) {
            server.stop();
        }
    }

    @Test
    void healthAndRoomCrudWork() {
        assertTrue("UP".equals(client.health().getStatus()));
        assertTrue(client.getRooms().size() >= 3);

        RoomRequest request = request("Salle client REST", 18);
        Room created = client.createRoom(request);
        assertNotNull(created.getId());
        assertEquals("Salle client REST", client.getRoom(created.getId()).getName());

        request.setCapacity(25);
        Room updated = client.updateRoom(created.getId(), request);
        assertEquals(25, updated.getCapacity());

        client.deleteRoom(created.getId());
        ApiException notFound = assertThrows(ApiException.class, () -> client.getRoom(created.getId()));
        assertEquals(404, notFound.getStatus());
    }

    @Test
    void duplicateRoomReturns409() {
        RoomRequest request = request("Salle client unique", 10);
        client.createRoom(request);
        ApiException conflict = assertThrows(ApiException.class, () -> client.createRoom(request));
        assertEquals(409, conflict.getStatus());
        assertTrue(conflict.getMessage().contains("deja le nom"));
    }

    @Test
    void bookingConflictCapacityAndCancellation() {
        Room room = client.createRoom(request("Salle client reservations", 12));

        BookingRequest booking = new BookingRequest(room.getId(), "Reservation client",
                "Etudiant", 10, "2030-10-01T09:00", "2030-10-01T11:00");
        Booking created = client.createBooking(booking);
        assertNotNull(created.getId());
        assertEquals(BookingStatus.CONFIRMED, created.getStatus());

        BookingRequest overlap = new BookingRequest(room.getId(), "Conflit client",
                "Etudiant", 10, "2030-10-01T10:00", "2030-10-01T12:00");
        ApiException conflict = assertThrows(ApiException.class, () -> client.createBooking(overlap));
        assertEquals(409, conflict.getStatus());

        BookingRequest tooMany = new BookingRequest(room.getId(), "Trop de monde",
                "Etudiant", 13, "2030-10-02T09:00", "2030-10-02T10:00");
        ApiException capacity = assertThrows(ApiException.class, () -> client.createBooking(tooMany));
        assertEquals(400, capacity.getStatus());

        Booking cancelled = client.cancelBooking(created.getId());
        assertEquals(BookingStatus.CANCELLED, cancelled.getStatus());
        assertNotNull(cancelled.getCancelledAt());
        assertTrue(client.getBookings().stream().anyMatch(b -> b.getId().equals(created.getId())
                && b.getStatus() == BookingStatus.CANCELLED));
    }

    @Test
    void loginReturnsTokenAndProtectedProfile() {
        AuthResponse auth = client.login(new LoginRequest(
                DatabaseManager.DEMO_ADMIN_EMAIL, DatabaseManager.DEMO_ADMIN_PASSWORD));
        assertNotNull(auth);
        assertNotNull(auth.getToken());
        assertTrue(client.isAuthenticated());
        assertEquals("ADMIN", auth.getUser().getRole().name());

        UserView profile = client.me();
        assertEquals(DatabaseManager.DEMO_ADMIN_EMAIL, profile.getEmail());
        assertEquals("ADMIN", profile.getRole().name());
        assertTrue(client.getUsers().size() >= 3);

        client.logout();
        assertFalse(client.isAuthenticated());
        ApiException unauthorized = assertThrows(ApiException.class, client::me);
        assertEquals(401, unauthorized.getStatus());
    }

    @Test
    void chatUsersIgnoreAdditionalPublicProperties() {
        AuthResponse auth = client.login(new LoginRequest(
                DatabaseManager.DEMO_ADMIN_EMAIL, DatabaseManager.DEMO_ADMIN_PASSWORD));
        assertNotNull(auth);
        try {
            java.util.List<com.masalle.model.User> users = client.getChatUsers();
            assertTrue(users.size() >= 2);
            assertTrue(users.stream().anyMatch(u ->
                    u.getId() != null && u.getEmail() != null && u.getFirstName() != null));
        } finally {
            client.logout();
        }
    }

    private RoomRequest request(String name, int capacity) {
        RoomRequest request = new RoomRequest();
        request.setName(name);
        request.setRoomType(RoomType.MEETING_ROOM);
        request.setLocation("Batiment client");
        request.setEquipment("Ecran");
        request.setStatus(RoomStatus.AVAILABLE);
        request.setCapacity(capacity);
        return request;
    }
}
