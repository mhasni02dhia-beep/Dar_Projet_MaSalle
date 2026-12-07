package com.masalle.client.api;

import com.masalle.dto.BookingRequest;
import com.masalle.model.BookingStatus;
import com.masalle.model.Room;
import com.masalle.client.ClientTestSupport;
import com.masalle.server.soap.SoapServer;
import com.masalle.soap.dto.AvailabilityResult;
import com.masalle.soap.dto.BookingResult;
import com.masalle.soap.dto.OperationResult;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests du client SOAP SAAJ utilise par JavaFX. Le service JAX-WS est publie
 * reellement et interroge en HTTP.
 */
class SoapClientTest {
    @TempDir
    static Path tempDir;

    private static ClientTestSupport services;
    private static SoapServer server;
    private static SoapClient client;

    @BeforeAll
    static void startServer() {
        services = ClientTestSupport.create(tempDir);
        int port = ClientTestSupport.freePort();
        String endpoint = "http://localhost:" + port + "/ws/reservation";
        server = new SoapServer(services.bookingService(), endpoint);
        server.start();
        client = new SoapClient(endpoint);
    }

    @AfterAll
    static void stopServer() {
        if (server != null) {
            server.stop();
        }
    }

    @Test
    void availabilityBookingAndCancellationOverSoap() {
        assertTrue(client.isUp());

        AvailabilityResult available = client.checkAvailability(1,
                "2030-11-01T09:00", "2030-11-01T10:00");
        assertTrue(available.isAvailable());
        assertEquals("Amphi A", available.getRoomName());

        BookingRequest request = new BookingRequest(1L, "Reservation client SOAP",
                "Etudiant SOAP", 30, "2030-11-02T09:00", "2030-11-02T11:00");
        BookingResult booking = client.bookRoom(request);
        assertTrue(booking.isSuccess());
        assertNotNull(booking.getBookingId());
        assertEquals("CONFIRMED", booking.getStatus());

        OperationResult cancellation = client.cancelBooking(booking.getBookingId());
        assertTrue(cancellation.isSuccess());
        assertEquals("CANCELLED", cancellation.getStatus());

        AvailabilityResult afterCancellation = client.checkAvailability(1,
                "2030-11-02T09:00", "2030-11-02T11:00");
        assertTrue(afterCancellation.isAvailable(), "Le creneau annule doit redevenir libre");
    }

    @Test
    void capacityFailureReturnsSuccessFalse() {
        Room room = services.roomService().createRoom(ClientTestSupport.roomRequest("Salle client SOAP", 6));
        BookingRequest request = new BookingRequest(room.getId(), "Trop de monde",
                "Etudiant SOAP", 7, "2030-11-03T09:00", "2030-11-03T10:00");

        BookingResult result = client.bookRoom(request);
        assertFalse(result.isSuccess());
        assertTrue(result.getMessage().contains("Capacite depassee"));
        assertEquals(0, services.bookingService().getBookingsForRoom(room.getId()).stream()
                .filter(b -> b.getStatus() == BookingStatus.CONFIRMED)
                .count());
    }
}
