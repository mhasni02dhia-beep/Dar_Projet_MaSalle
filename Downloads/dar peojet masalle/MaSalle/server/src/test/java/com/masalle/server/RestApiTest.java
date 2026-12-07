package com.masalle.server;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.masalle.dto.RoomRequest;
import com.masalle.server.rest.RestServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.io.TempDir;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests HTTP reels de l'API REST (Jersey + JDK HttpServer).
 * Aucun mock : on demarre le serveur sur un port libre et on utilise HttpClient.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class RestApiTest {
    @TempDir
    static Path tempDir;

    private static TestServices services;
    private static RestServer server;
    private static HttpClient http;
    private static ObjectMapper mapper;
    private static String base;

    @BeforeAll
    static void startServer() throws Exception {
        services = TestServices.create(tempDir);
        int port = TestServices.freePort();
        server = new RestServer(services.roomService(), services.bookingService(),
                services.databaseManager(), port);
        server.start();
        base = "http://localhost:" + port + "/api";
        http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        mapper = new ObjectMapper();

        long deadline = System.currentTimeMillis() + 15_000;
        while (System.currentTimeMillis() < deadline) {
            try {
                ApiResponse health = send("GET", "/health", null);
                if (health.status() == 200) {
                    return;
                }
            } catch (Exception ignored) {
                // Le serveur peut mettre quelques millisecondes a demarrer.
            }
            Thread.sleep(150);
        }
        throw new IllegalStateException("Le serveur REST n'a pas demarre");
    }

    @AfterAll
    static void stopServer() {
        if (server != null) {
            server.stop();
        }
    }

    @Test
    @Order(1)
    void healthEndpointReturnsUpAndSqliteOk() throws Exception {
        ApiResponse response = send("GET", "/health", null);
        assertEquals(200, response.status());
        JsonNode json = mapper.readTree(response.body());
        assertEquals("UP", json.get("status").asText());
        assertTrue(json.get("database").asText().contains("SQLite OK"));
    }

    @Test
    @Order(2)
    void roomsCrudReturns200And201And204() throws Exception {
        ApiResponse list = send("GET", "/rooms", null);
        assertEquals(200, list.status());
        assertTrue(mapper.readTree(list.body()).size() >= 3);

        RoomRequest request = TestServices.roomRequest("Salle REST CRUD", 22);
        ApiResponse created = send("POST", "/rooms", mapper.writeValueAsString(request));
        assertEquals(201, created.status());
        JsonNode createdJson = mapper.readTree(created.body());
        long id = createdJson.get("id").asLong();
        assertTrue(id > 0);

        ApiResponse read = send("GET", "/rooms/" + id, null);
        assertEquals(200, read.status());
        assertEquals("Salle REST CRUD", mapper.readTree(read.body()).get("name").asText());

        request.setName("Salle REST CRUD modifiee");
        request.setCapacity(30);
        ApiResponse updated = send("PUT", "/rooms/" + id, mapper.writeValueAsString(request));
        assertEquals(200, updated.status());
        assertEquals(30, mapper.readTree(updated.body()).get("capacity").asInt());

        ApiResponse deleted = send("DELETE", "/rooms/" + id, null);
        assertEquals(204, deleted.status());
        assertEquals(404, send("GET", "/rooms/" + id, null).status());
    }

    @Test
    @Order(3)
    void invalidAndDuplicateRoomsReturn400And409() throws Exception {
        RoomRequest invalid = TestServices.roomRequest("", 0);
        ApiResponse bad = send("POST", "/rooms", mapper.writeValueAsString(invalid));
        assertEquals(400, bad.status());
        assertEquals("VALIDATION_ERROR", mapper.readTree(bad.body()).get("error").asText());

        RoomRequest first = TestServices.roomRequest("Salle REST unique", 10);
        assertEquals(201, send("POST", "/rooms", mapper.writeValueAsString(first)).status());
        ApiResponse duplicate = send("POST", "/rooms", mapper.writeValueAsString(first));
        assertEquals(409, duplicate.status());
        assertEquals("CONFLICT", mapper.readTree(duplicate.body()).get("error").asText());
    }

    @Test
    @Order(4)
    void bookingLifecycleCancellationAndHistory() throws Exception {
        long roomId = createRoom("Salle REST cycle", 20);

        String payload = bookingJson(roomId, "Reservation REST", "2030-07-01T09:00",
                "2030-07-01T10:00", 12);
        ApiResponse created = send("POST", "/bookings", payload);
        assertEquals(201, created.status());
        JsonNode booking = mapper.readTree(created.body());
        long bookingId = booking.get("id").asLong();
        assertEquals("CONFIRMED", booking.get("status").asText());

        ApiResponse list = send("GET", "/bookings", null);
        assertEquals(200, list.status());
        assertTrue(list.body().contains("\"id\":" + bookingId));

        ApiResponse cancel = send("DELETE", "/bookings/" + bookingId, null);
        assertEquals(200, cancel.status());
        JsonNode cancelled = mapper.readTree(cancel.body());
        assertEquals("CANCELLED", cancelled.get("status").asText());
        assertFalse(cancelled.get("cancelledAt").isNull());

        ApiResponse read = send("GET", "/bookings/" + bookingId, null);
        assertEquals(200, read.status());
        assertEquals("CANCELLED", mapper.readTree(read.body()).get("status").asText());

        assertEquals(409, send("DELETE", "/bookings/" + bookingId, null).status(),
                "Une seconde annulation doit renvoyer 409");

        assertEquals(409, send("DELETE", "/rooms/" + roomId, null).status(),
                "Une salle avec historique ne peut pas etre supprimee");
    }

    @Test
    @Order(5)
    void conflictCapacityAndUnknownResourcesReturnExpectedStatuses() throws Exception {
        long roomId = createRoom("Salle REST regles", 10);

        assertEquals(201, send("POST", "/bookings",
                bookingJson(roomId, "Premier", "2030-07-02T09:00", "2030-07-02T11:00", 5)).status());

        ApiResponse conflict = send("POST", "/bookings",
                bookingJson(roomId, "Conflit", "2030-07-02T10:00", "2030-07-02T12:00", 5));
        assertEquals(409, conflict.status());
        assertTrue(conflict.body().contains("Chevauchement"));

        ApiResponse capacity = send("POST", "/bookings",
                bookingJson(roomId, "Trop de monde", "2030-07-03T09:00", "2030-07-03T10:00", 11));
        assertEquals(400, capacity.status());
        assertTrue(capacity.body().contains("Capacite depassee"));

        ApiResponse invalidDate = send("POST", "/bookings",
                bookingJson(roomId, "Date invalide", "2030-07-04T11:00", "2030-07-04T09:00", 5));
        assertEquals(400, invalidDate.status());

        assertEquals(404, send("POST", "/bookings",
                bookingJson(9999, "Salle inconnue", "2030-07-05T09:00", "2030-07-05T10:00", 5)).status());
        assertEquals(404, send("GET", "/bookings/99999", null).status());
    }

    @Test
    @Order(6)
    void bookingCreatedByServiceIsVisibleThroughRest() throws Exception {
        long roomId = createRoom("Salle REST lecture", 15);
        var booking = services.bookingService().createBooking(TestServices.bookingRequest(
                roomId, "Creee cote service", "2030-07-06T09:00", "2030-07-06T10:00", 8));

        ApiResponse read = send("GET", "/bookings/" + booking.getId(), null);
        assertEquals(200, read.status());
        assertEquals("Creee cote service", mapper.readTree(read.body()).get("title").asText());
    }

    private long createRoom(String name, int capacity) throws Exception {
        ApiResponse response = send("POST", "/rooms",
                mapper.writeValueAsString(TestServices.roomRequest(name, capacity)));
        assertEquals(201, response.status(), response.body());
        return mapper.readTree(response.body()).get("id").asLong();
    }

    private String bookingJson(long roomId, String title, String start, String end, int participants) {
        return """
                {"roomId":%d,"title":"%s","organizer":"Test REST","participants":%d,
                 "startDateTime":"%s","endDateTime":"%s"}
                """.formatted(roomId, title, participants, start, end);
    }

    private static ApiResponse send(String method, String path, String body) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(base + path))
                .timeout(Duration.ofSeconds(15));
        if (body == null) {
            builder.method(method, HttpRequest.BodyPublishers.noBody());
        } else {
            builder.header("Content-Type", "application/json; charset=UTF-8")
                    .method(method, HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
        }
        HttpResponse<String> response = http.send(builder.build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        return new ApiResponse(response.statusCode(), response.body());
    }

    private record ApiResponse(int status, String body) {
    }
}
