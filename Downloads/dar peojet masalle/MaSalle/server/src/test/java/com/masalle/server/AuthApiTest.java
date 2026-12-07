package com.masalle.server;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.masalle.dto.LoginRequest;
import com.masalle.dto.RegisterRequest;
import com.masalle.model.Role;
import com.masalle.server.config.DatabaseManager;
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
 * Tests HTTP reels des espaces authentifies : USER, OWNER et ADMIN.
 *
 * On demarre Jersey sur un port libre et on envoie de vraies requetes HTTP.
 * Les comptes de demonstration sont crees par DatabaseManager avec des mots de
 * passe haches : aucun mot de passe n'est ecrit en clair dans la base.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class AuthApiTest {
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
                if (send("GET", "/health", null, null).status() == 200) {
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
    void demoLoginReturnsTokenAndProfile() throws Exception {
        String token = login(DatabaseManager.DEMO_USER_EMAIL, DatabaseManager.DEMO_USER_PASSWORD);
        assertNotNull(token);
        assertFalse(token.isBlank());

        ApiResponse me = send("GET", "/auth/me", null, token);
        assertEquals(200, me.status());
        JsonNode json = mapper.readTree(me.body());
        assertEquals(DatabaseManager.DEMO_USER_EMAIL, json.get("email").asText());
        assertEquals("USER", json.get("role").asText());

        assertEquals(401, send("GET", "/auth/me", null, null).status());
        assertEquals(401, send("POST", "/auth/login",
                mapper.writeValueAsString(new LoginRequest(DatabaseManager.DEMO_USER_EMAIL, "mauvais")),
                null).status());
    }

    @Test
    @Order(2)
    void registrationCannotSelfPromoteToAdmin() throws Exception {
        RegisterRequest admin = registerRequest("Tricheur", "Admin", "tricheur@test.local", Role.ADMIN);
        ApiResponse forbidden = send("POST", "/auth/register",
                mapper.writeValueAsString(admin), null);
        assertEquals(403, forbidden.status(), forbidden.body());

        RegisterRequest user = registerRequest("Nouveau", "Compte", "inscrit@test.local", Role.USER);
        ApiResponse created = send("POST", "/auth/register",
                mapper.writeValueAsString(user), null);
        assertEquals(201, created.status(), created.body());
        JsonNode json = mapper.readTree(created.body());
        assertFalse(json.get("token").asText().isBlank());
        assertEquals("USER", json.get("user").get("role").asText());

        ApiResponse duplicate = send("POST", "/auth/register",
                mapper.writeValueAsString(user), null);
        assertEquals(400, duplicate.status(), duplicate.body());
    }

    @Test
    @Order(3)
    void legacyRoomsRemainOpenWithoutToken() throws Exception {
        ApiResponse rooms = send("GET", "/rooms", null, null);
        assertEquals(200, rooms.status());
        assertTrue(mapper.readTree(rooms.body()).size() >= 3);
    }

    @Test
    @Order(4)
    void userRequestIsAcceptedByOwnerAndNotifiesBothParties() throws Exception {
        String userToken = login(DatabaseManager.DEMO_USER_EMAIL, DatabaseManager.DEMO_USER_PASSWORD);
        String ownerToken = login(DatabaseManager.DEMO_OWNER_EMAIL, DatabaseManager.DEMO_OWNER_PASSWORD);

        ApiResponse ownerRooms = send("GET", "/owner/rooms", null, ownerToken);
        assertEquals(200, ownerRooms.status(), ownerRooms.body());
        JsonNode rooms = mapper.readTree(ownerRooms.body());
        assertTrue(rooms.size() >= 1, "Le proprietaire de demonstration doit posseder des salles");
        long roomId = rooms.get(0).get("id").asLong();

        ApiResponse request = send("POST", "/my/bookings",
                mapper.writeValueAsString(TestServices.bookingRequest(roomId,
                        "Demande authentifiee", "2031-03-01T09:00", "2031-03-01T10:00", 6)),
                userToken);
        assertEquals(201, request.status(), request.body());
        JsonNode booking = mapper.readTree(request.body());
        long bookingId = booking.get("id").asLong();
        assertEquals("PENDING", booking.get("status").asText());

        ApiResponse requests = send("GET", "/owner/requests", null, ownerToken);
        assertEquals(200, requests.status());
        assertTrue(requests.body().contains("\"id\":" + bookingId));

        ApiResponse accepted = send("POST", "/owner/requests/" + bookingId + "/accept",
                "{\"comment\":\"Creneau valide\"}", ownerToken);
        assertEquals(200, accepted.status(), accepted.body());
        JsonNode decided = mapper.readTree(accepted.body());
        assertEquals("ACCEPTED", decided.get("status").asText());
        assertFalse(decided.get("decidedAt").isNull());

        ApiResponse mine = send("GET", "/my/bookings", null, userToken);
        assertEquals(200, mine.status());
        assertTrue(mine.body().contains("\"status\":\"ACCEPTED\""));

        ApiResponse userNotifications = send("GET", "/notifications", null, userToken);
        assertEquals(200, userNotifications.status());
        assertTrue(mapper.readTree(userNotifications.body()).size() >= 1);

        ApiResponse ownerNotifications = send("GET", "/notifications", null, ownerToken);
        assertEquals(200, ownerNotifications.status());
        assertTrue(mapper.readTree(ownerNotifications.body()).size() >= 1);

        ApiResponse unread = send("GET", "/notifications/unread-count", null, userToken);
        assertEquals(200, unread.status());
        assertTrue(mapper.readTree(unread.body()).get("unread").asLong() >= 1);

        ApiResponse marked = send("POST", "/notifications/read-all", null, userToken);
        assertEquals(200, marked.status());
        assertEquals(0, mapper.readTree(marked.body()).get("unread").asLong());
    }

    @Test
    @Order(5)
    void rolesAreIsolatedOnProtectedEndpoints() throws Exception {
        String userToken = login(DatabaseManager.DEMO_USER_EMAIL, DatabaseManager.DEMO_USER_PASSWORD);
        String ownerToken = login(DatabaseManager.DEMO_OWNER_EMAIL, DatabaseManager.DEMO_OWNER_PASSWORD);
        String adminToken = login(DatabaseManager.DEMO_ADMIN_EMAIL, DatabaseManager.DEMO_ADMIN_PASSWORD);

        assertEquals(403, send("GET", "/owner/rooms", null, userToken).status());
        assertEquals(403, send("GET", "/admin/users", null, userToken).status());
        assertEquals(403, send("GET", "/admin/stats", null, ownerToken).status());
        assertEquals(403, send("GET", "/owner/rooms", null, adminToken).status());
        assertEquals(401, send("GET", "/my/bookings", null, null).status());

        ApiResponse stats = send("GET", "/admin/stats", null, adminToken);
        assertEquals(200, stats.status(), stats.body());
        JsonNode json = mapper.readTree(stats.body());
        assertTrue(json.get("totalUsers").asLong() >= 3);
        assertTrue(json.get("totalRooms").asLong() >= 3);

        ApiResponse users = send("GET", "/admin/users", null, adminToken);
        assertEquals(200, users.status());
        assertTrue(mapper.readTree(users.body()).size() >= 3);
    }

    @Test
    @Order(6)
    void adminCanCreateAndDisableAnAccount() throws Exception {
        String adminToken = login(DatabaseManager.DEMO_ADMIN_EMAIL, DatabaseManager.DEMO_ADMIN_PASSWORD);

        String payload = """
                {"firstName":"Cree","lastName":"ParAdmin","email":"admin-cree@test.local",
                 "password":"Secret123!","role":"OWNER","status":"ACTIVE"}
                """;
        ApiResponse created = send("POST", "/admin/users", payload, adminToken);
        assertEquals(201, created.status(), created.body());
        long userId = mapper.readTree(created.body()).get("id").asLong();

        ApiResponse disabled = send("PATCH", "/admin/users/" + userId + "/status",
                "{\"status\":\"DISABLED\"}", adminToken);
        assertEquals(200, disabled.status(), disabled.body());
        assertEquals("DISABLED", mapper.readTree(disabled.body()).get("status").asText());

        ApiResponse loginDisabled = send("POST", "/auth/login",
                mapper.writeValueAsString(new LoginRequest("admin-cree@test.local", "Secret123!")),
                null);
        assertEquals(403, loginDisabled.status(), loginDisabled.body());

        assertEquals(204, send("DELETE", "/admin/users/" + userId, null, adminToken).status());
    }

    // ------------------------------------------------------------------
    // Outils
    // ------------------------------------------------------------------

    private static String login(String email, String password) throws Exception {
        ApiResponse response = send("POST", "/auth/login",
                mapper.writeValueAsString(new LoginRequest(email, password)), null);
        assertEquals(200, response.status(), response.body());
        return mapper.readTree(response.body()).get("token").asText();
    }

    private static RegisterRequest registerRequest(String firstName, String lastName,
                                                   String email, Role role) {
        RegisterRequest request = new RegisterRequest();
        request.setFirstName(firstName);
        request.setLastName(lastName);
        request.setEmail(email);
        request.setPassword("Secret123!");
        request.setPhone("0600000000");
        request.setRole(role);
        return request;
    }

    private static ApiResponse send(String method, String path, String body, String token)
            throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(base + path))
                .timeout(Duration.ofSeconds(15));
        if (token != null && !token.isBlank()) {
            builder.header("Authorization", "Bearer " + token);
        }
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
