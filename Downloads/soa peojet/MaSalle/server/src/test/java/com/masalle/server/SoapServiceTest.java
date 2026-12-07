package com.masalle.server;

import com.masalle.model.BookingStatus;
import com.masalle.model.Room;
import com.masalle.server.soap.SoapServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.w3c.dom.Document;

import java.net.http.HttpResponse;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests SOAP reels : publication JAX-WS, WSDL, enveloppes XML et operations
 * checkRoomAvailability / bookRoom / cancelBooking.
 */
class SoapServiceTest {
    @TempDir
    static Path tempDir;

    private static TestServices services;
    private static SoapServer server;
    private static String endpoint;

    @BeforeAll
    static void startServer() throws Exception {
        services = TestServices.create(tempDir);
        int port = TestServices.freePort();
        endpoint = "http://localhost:" + port + "/ws/reservation";
        server = new SoapServer(services.bookingService(), endpoint);
        server.start();

        long deadline = System.currentTimeMillis() + 20_000;
        while (System.currentTimeMillis() < deadline) {
            try {
                HttpResponse<String> wsdl = SoapTestSupport.get(endpoint + "?wsdl");
                if (wsdl.statusCode() == 200 && wsdl.body().contains("ReservationService")) {
                    return;
                }
            } catch (Exception ignored) {
                // Attente du deploiement JAX-WS.
            }
            Thread.sleep(200);
        }
        throw new IllegalStateException("Le service SOAP n'a pas demarre");
    }

    @AfterAll
    static void stopServer() {
        if (server != null) {
            server.stop();
        }
    }

    @Test
    void wsdlExposesTheThreeOperations() throws Exception {
        HttpResponse<String> response = SoapTestSupport.get(endpoint + "?wsdl");
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("ReservationService"));
        assertTrue(response.body().contains("checkRoomAvailability"));
        assertTrue(response.body().contains("bookRoom"));
        assertTrue(response.body().contains("cancelBooking"));
    }

    @Test
    void checkAvailabilityReturnsRoomInformation() throws Exception {
        HttpResponse<String> response = SoapTestSupport.post(endpoint,
                SoapTestSupport.checkEnvelope(1, "2030-08-01T09:00", "2030-08-01T10:00"));
        assertEquals(200, response.statusCode());
        Document document = SoapTestSupport.parse(response.body());
        assertTrue(SoapTestSupport.bool(document, "available"));
        assertEquals("Amphi A", SoapTestSupport.text(document, "roomName"));
        assertEquals(120, SoapTestSupport.number(document, "capacity"));
    }

    @Test
    void bookRoomCreatesBookingInSqlite() throws Exception {
        Room room = services.roomService().createRoom(TestServices.roomRequest("Salle SOAP creation", 40));

        HttpResponse<String> response = SoapTestSupport.post(endpoint,
                SoapTestSupport.bookEnvelope(room.getId(), "Cours via SOAP", "Pr SOAP", 25,
                        "2030-08-02T09:00", "2030-08-02T11:00"));
        assertEquals(200, response.statusCode());
        Document document = SoapTestSupport.parse(response.body());

        assertTrue(SoapTestSupport.bool(document, "success"));
        assertEquals("CONFIRMED", SoapTestSupport.text(document, "status"));
        long bookingId = SoapTestSupport.number(document, "bookingId");
        assertTrue(bookingId > 0);

        var booking = services.bookingService().getBooking(bookingId);
        assertEquals("Cours via SOAP", booking.getTitle());
        assertEquals(BookingStatus.CONFIRMED, booking.getStatus());
        assertEquals("2030-08-02T09:00:00", booking.getStartDateTime());
    }

    @Test
    void overlappingBookingReturnsBusinessFailure() throws Exception {
        Room room = services.roomService().createRoom(TestServices.roomRequest("Salle SOAP conflit", 30));

        assertEquals(200, SoapTestSupport.post(endpoint,
                SoapTestSupport.bookEnvelope(room.getId(), "Premier SOAP", "Test", 10,
                        "2030-08-03T09:00", "2030-08-03T11:00")).statusCode());

        HttpResponse<String> second = SoapTestSupport.post(endpoint,
                SoapTestSupport.bookEnvelope(room.getId(), "Deuxieme SOAP", "Test", 10,
                        "2030-08-03T10:00", "2030-08-03T12:00"));
        assertEquals(200, second.statusCode());
        Document document = SoapTestSupport.parse(second.body());
        assertFalse(SoapTestSupport.bool(document, "success"));
        assertTrue(SoapTestSupport.text(document, "message").contains("Chevauchement"));
    }

    @Test
    void capacityExceededReturnsBusinessFailure() throws Exception {
        Room room = services.roomService().createRoom(TestServices.roomRequest("Salle SOAP capacite", 8));

        Document document = SoapTestSupport.parse(SoapTestSupport.post(endpoint,
                SoapTestSupport.bookEnvelope(room.getId(), "Trop de monde", "Test", 9,
                        "2030-08-04T09:00", "2030-08-04T10:00")).body());
        assertFalse(SoapTestSupport.bool(document, "success"));
        assertTrue(SoapTestSupport.text(document, "message").contains("Capacite depassee"));
    }

    @Test
    void cancelBookingKeepsHistory() throws Exception {
        Room room = services.roomService().createRoom(TestServices.roomRequest("Salle SOAP annulation", 20));
        long bookingId = services.bookingService().createBooking(TestServices.bookingRequest(
                room.getId(), "A annuler SOAP", "2030-08-05T09:00", "2030-08-05T10:00", 5)).getId();

        Document document = SoapTestSupport.parse(SoapTestSupport.post(endpoint,
                SoapTestSupport.cancelEnvelope(bookingId)).body());
        assertTrue(SoapTestSupport.bool(document, "success"));
        assertEquals("CANCELLED", SoapTestSupport.text(document, "status"));

        var booking = services.bookingService().getBooking(bookingId);
        assertEquals(BookingStatus.CANCELLED, booking.getStatus());
        assertNotNull(booking.getCancelledAt());

        Document second = SoapTestSupport.parse(SoapTestSupport.post(endpoint,
                SoapTestSupport.cancelEnvelope(bookingId)).body());
        assertFalse(SoapTestSupport.bool(second, "success"));
    }

    @Test
    void availabilityForUnknownRoomReturnsFalse() throws Exception {
        Document document = SoapTestSupport.parse(SoapTestSupport.post(endpoint,
                SoapTestSupport.checkEnvelope(9999, "2030-08-06T09:00", "2030-08-06T10:00")).body());
        assertFalse(SoapTestSupport.bool(document, "available"));
        assertTrue(SoapTestSupport.text(document, "message").contains("introuvable"));
    }
}
