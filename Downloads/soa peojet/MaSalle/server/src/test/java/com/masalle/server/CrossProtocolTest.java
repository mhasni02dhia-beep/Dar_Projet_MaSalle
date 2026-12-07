package com.masalle.server;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.masalle.model.Room;
import com.masalle.server.rest.RestServer;
import com.masalle.server.soap.SoapServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.w3c.dom.Document;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Interoperabilite : une reservation creee en SOAP doit etre visible en REST,
 * et inversement. Les deux services partagent le meme BookingService et la meme
 * base SQLite.
 */
class CrossProtocolTest {
    @TempDir
    static Path tempDir;

    private static TestServices services;
    private static RestServer restServer;
    private static SoapServer soapServer;
    private static String restBase;
    private static String soapEndpoint;
    private static HttpClient http;
    private static ObjectMapper mapper;

    @BeforeAll
    static void startBoth() throws Exception {
        services = TestServices.create(tempDir);
        int restPort = TestServices.freePort();
        int soapPort = TestServices.freePort();
        while (soapPort == restPort) {
            soapPort = TestServices.freePort();
        }
        restBase = "http://localhost:" + restPort + "/api";
        soapEndpoint = "http://localhost:" + soapPort + "/ws/reservation";
        restServer = new RestServer(services.roomService(), services.bookingService(),
                services.databaseManager(), restPort);
        soapServer = new SoapServer(services.bookingService(), soapEndpoint);
        restServer.start();
        soapServer.start();
        http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        mapper = new ObjectMapper();

        long deadline = System.currentTimeMillis() + 20_000;
        while (System.currentTimeMillis() < deadline) {
            try {
                boolean restUp = restGet("/health").statusCode() == 200;
                boolean soapUp = SoapTestSupport.get(soapEndpoint + "?wsdl").statusCode() == 200;
                if (restUp && soapUp) {
                    return;
                }
            } catch (Exception ignored) {
                // Attente du demarrage des deux serveurs.
            }
            Thread.sleep(200);
        }
        throw new IllegalStateException("Les serveurs REST et SOAP n'ont pas demarre");
    }

    @AfterAll
    static void stopBoth() {
        if (soapServer != null) {
            soapServer.stop();
        }
        if (restServer != null) {
            restServer.stop();
        }
    }

    @Test
    void soapBookingIsVisibleThroughRest() throws Exception {
        Room room = services.roomService().createRoom(TestServices.roomRequest("Salle croisee SOAP vers REST", 25));

        Document soapResponse = SoapTestSupport.parse(SoapTestSupport.post(soapEndpoint,
                SoapTestSupport.bookEnvelope(room.getId(), "Creee en SOAP", "Test croise", 20,
                        "2030-09-01T09:00", "2030-09-01T11:00")).body());
        assertTrue(SoapTestSupport.bool(soapResponse, "success"));
        long bookingId = SoapTestSupport.number(soapResponse, "bookingId");

        HttpResponse<String> restResponse = restGet("/bookings/" + bookingId);
        assertEquals(200, restResponse.statusCode());
        JsonNode json = mapper.readTree(restResponse.body());
        assertEquals("Creee en SOAP", json.get("title").asText());
        assertEquals(room.getName(), json.get("roomName").asText());
        assertEquals("CONFIRMED", json.get("status").asText());
    }

    @Test
    void restBookingBlocksSoapAvailability() throws Exception {
        Room room = services.roomService().createRoom(TestServices.roomRequest("Salle croisee REST vers SOAP", 25));

        String payload = """
                {"roomId":%d,"title":"Creee en REST","organizer":"Test croise","participants":12,
                 "startDateTime":"2030-09-02T09:00","endDateTime":"2030-09-02T11:00"}
                """.formatted(room.getId());
        HttpResponse<String> restResponse = restPost("/bookings", payload);
        assertEquals(201, restResponse.statusCode());

        Document availability = SoapTestSupport.parse(SoapTestSupport.post(soapEndpoint,
                SoapTestSupport.checkEnvelope(room.getId(), "2030-09-02T10:00", "2030-09-02T12:00")).body());
        assertFalse(SoapTestSupport.bool(availability, "available"));
        assertTrue(SoapTestSupport.text(availability, "message").contains("Creee en REST"));
    }

    @Test
    void soapCancellationIsVisibleThroughRestAndFreesSlot() throws Exception {
        Room room = services.roomService().createRoom(TestServices.roomRequest("Salle croisee annulation", 25));

        Document booked = SoapTestSupport.parse(SoapTestSupport.post(soapEndpoint,
                SoapTestSupport.bookEnvelope(room.getId(), "Annulee en SOAP", "Test croise", 10,
                        "2030-09-03T09:00", "2030-09-03T10:00")).body());
        long bookingId = SoapTestSupport.number(booked, "bookingId");

        Document cancelled = SoapTestSupport.parse(SoapTestSupport.post(soapEndpoint,
                SoapTestSupport.cancelEnvelope(bookingId)).body());
        assertTrue(SoapTestSupport.bool(cancelled, "success"));

        JsonNode fromRest = mapper.readTree(restGet("/bookings/" + bookingId).body());
        assertEquals("CANCELLED", fromRest.get("status").asText());

        Document availability = SoapTestSupport.parse(SoapTestSupport.post(soapEndpoint,
                SoapTestSupport.checkEnvelope(room.getId(), "2030-09-03T09:00", "2030-09-03T10:00")).body());
        assertTrue(SoapTestSupport.bool(availability, "available"));
    }

    private static HttpResponse<String> restGet(String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(restBase + path))
                .timeout(Duration.ofSeconds(15)).GET().build();
        return http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private static HttpResponse<String> restPost(String path, String json) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(restBase + path))
                .timeout(Duration.ofSeconds(15))
                .header("Content-Type", "application/json; charset=UTF-8")
                .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8))
                .build();
        return http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }
}
