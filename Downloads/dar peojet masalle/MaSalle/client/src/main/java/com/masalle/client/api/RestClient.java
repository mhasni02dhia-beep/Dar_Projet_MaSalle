package com.masalle.client.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.masalle.config.AppConfig;
import com.masalle.dto.AuthResponse;
import com.masalle.dto.BookingRequest;
import com.masalle.dto.ChangePasswordRequest;
import com.masalle.dto.DecisionRequest;
import com.masalle.dto.ErrorResponse;
import com.masalle.dto.HealthResponse;
import com.masalle.dto.LoginRequest;
import com.masalle.dto.RegisterRequest;
import com.masalle.dto.RoomRequest;
import com.masalle.dto.StatsResponse;
import com.masalle.dto.StatusUpdateRequest;
import com.masalle.dto.UnreadCountResponse;
import com.masalle.dto.UpdateProfileRequest;
import com.masalle.dto.UserAdminRequest;
import com.masalle.dto.UserView;
import com.masalle.model.Booking;
import com.masalle.model.Notification;
import com.masalle.model.Room;
import jakarta.ws.rs.client.Client;
import jakarta.ws.rs.client.ClientBuilder;
import jakarta.ws.rs.client.Entity;
import jakarta.ws.rs.client.Invocation;
import jakarta.ws.rs.client.WebTarget;
import jakarta.ws.rs.core.GenericType;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import org.glassfish.jersey.client.ClientProperties;
import org.glassfish.jersey.jackson.JacksonFeature;

import java.util.List;

/**
 * Client REST utilise par JavaFX. Il appelle reellement http://localhost:8080/api.
 * Il ne contient aucune regle metier : le serveur reste l'autorite.
 *
 * Le token Bearer renvoye au login est memorise ici et ajoute a chaque requete.
 * Les routes legacy (/rooms, /bookings) restent accessibles sans token.
 */
public class RestClient {
    private static final GenericType<List<Room>> ROOM_LIST = new GenericType<>() {
    };
    private static final GenericType<List<Booking>> BOOKING_LIST = new GenericType<>() {
    };
    private static final GenericType<List<UserView>> USER_LIST = new GenericType<>() {
    };
    private static final GenericType<List<Notification>> NOTIFICATION_LIST = new GenericType<>() {
    };
    private static final GenericType<List<com.masalle.chat.ChatConversation>> CHAT_CONVERSATION_LIST = new GenericType<>() {
    };
    private static final GenericType<List<com.masalle.chat.ChatMessage>> CHAT_MESSAGE_LIST = new GenericType<>() {
    };
    private static final GenericType<List<com.masalle.model.User>> CHAT_USER_LIST = new GenericType<>() {
    };

    private final Client client;
    private final String baseUri;
    private final ObjectMapper errorMapper = new ObjectMapper();
    private String token;

    public RestClient() {
        this(AppConfig.restBaseUri());
    }

    public RestClient(String baseUri) {
        this.baseUri = baseUri.endsWith("/") ? baseUri.substring(0, baseUri.length() - 1) : baseUri;
        this.client = ClientBuilder.newClient()
                .register(JacksonFeature.class)
                .property(ClientProperties.CONNECT_TIMEOUT, 4000)
                .property(ClientProperties.READ_TIMEOUT, 10000);
    }

    public String getBaseUri() {
        return baseUri;
    }

    public String getToken() {
        return token;
    }

    public void setToken(String token) {
        this.token = token;
    }

    public boolean isAuthenticated() {
        return token != null && !token.isBlank();
    }

    private WebTarget target(String path) {
        return client.target(baseUri).path(path);
    }

    private Invocation.Builder request(String path) {
        Invocation.Builder builder = target(path).request(MediaType.APPLICATION_JSON_TYPE);
        if (token != null && !token.isBlank()) {
            builder.header("Authorization", "Bearer " + token);
        }
        return builder;
    }

    // ------------------------------------------------------------------
    // Sante et salles (legacy)
    // ------------------------------------------------------------------

    public HealthResponse health() {
        try (Response response = request("health").get()) {
            return read(response, HealthResponse.class);
        }
    }

    public List<Room> getRooms() {
        try (Response response = request("rooms").get()) {
            return read(response, ROOM_LIST);
        }
    }

    public Room getRoom(long id) {
        try (Response response = request("rooms/" + id).get()) {
            return read(response, Room.class);
        }
    }

    public Room createRoom(RoomRequest request) {
        try (Response response = request("rooms")
                .post(Entity.entity(request, MediaType.APPLICATION_JSON_TYPE))) {
            return read(response, Room.class);
        }
    }

    public Room updateRoom(long id, RoomRequest request) {
        try (Response response = request("rooms/" + id)
                .put(Entity.entity(request, MediaType.APPLICATION_JSON_TYPE))) {
            return read(response, Room.class);
        }
    }

    public void deleteRoom(long id) {
        try (Response response = request("rooms/" + id).delete()) {
            ensureSuccess(response);
        }
    }

    // ------------------------------------------------------------------
    // Reservations (legacy)
    // ------------------------------------------------------------------

    public List<Booking> getBookings() {
        try (Response response = request("bookings").get()) {
            return read(response, BOOKING_LIST);
        }
    }

    public Booking getBooking(long id) {
        try (Response response = request("bookings/" + id).get()) {
            return read(response, Booking.class);
        }
    }

    public Booking createBooking(BookingRequest request) {
        try (Response response = request("bookings")
                .post(Entity.entity(request, MediaType.APPLICATION_JSON_TYPE))) {
            return read(response, Booking.class);
        }
    }

    /** DELETE /api/bookings/{id} : annule mais conserve l'historique. */
    public Booking cancelBooking(long id) {
        try (Response response = request("bookings/" + id).delete()) {
            return read(response, Booking.class);
        }
    }

    // ------------------------------------------------------------------
    // Authentification et profil
    // ------------------------------------------------------------------

    public AuthResponse register(RegisterRequest request) {
        try (Response response = request("auth/register")
                .post(Entity.entity(request, MediaType.APPLICATION_JSON_TYPE))) {
            AuthResponse auth = read(response, AuthResponse.class);
            applyAuth(auth);
            return auth;
        }
    }

    public AuthResponse login(LoginRequest request) {
        try (Response response = request("auth/login")
                .post(Entity.entity(request, MediaType.APPLICATION_JSON_TYPE))) {
            AuthResponse auth = read(response, AuthResponse.class);
            applyAuth(auth);
            return auth;
        }
    }

    public void logout() {
        try {
            if (token != null) {
                try (Response response = request("auth/logout").method("POST")) {
                    ensureSuccess(response);
                }
            }
        } finally {
            token = null;
        }
    }

    public UserView me() {
        try (Response response = request("auth/me").get()) {
            return read(response, UserView.class);
        }
    }

    public UserView updateProfile(UpdateProfileRequest request) {
        try (Response response = request("me")
                .put(Entity.entity(request, MediaType.APPLICATION_JSON_TYPE))) {
            return read(response, UserView.class);
        }
    }

    public void changePassword(ChangePasswordRequest request) {
        try (Response response = request("me/password")
                .put(Entity.entity(request, MediaType.APPLICATION_JSON_TYPE))) {
            ensureSuccess(response);
        }
    }

    private void applyAuth(AuthResponse auth) {
        if (auth != null) {
            token = auth.getToken();
        }
    }

    // ------------------------------------------------------------------
    // Espace USER : demandes et historique
    // ------------------------------------------------------------------

    public List<Booking> getMyBookings() {
        try (Response response = request("my/bookings").get()) {
            return read(response, BOOKING_LIST);
        }
    }

    public Booking requestBooking(BookingRequest request) {
        try (Response response = request("my/bookings")
                .post(Entity.entity(request, MediaType.APPLICATION_JSON_TYPE))) {
            return read(response, Booking.class);
        }
    }

    public Booking cancelMyBooking(long id) {
        try (Response response = request("my/bookings/" + id).delete()) {
            return read(response, Booking.class);
        }
    }

    // ------------------------------------------------------------------
    // Espace OWNER
    // ------------------------------------------------------------------

    public List<Room> getOwnerRooms() {
        try (Response response = request("owner/rooms").get()) {
            return read(response, ROOM_LIST);
        }
    }

    public Room createOwnerRoom(RoomRequest request) {
        try (Response response = request("owner/rooms")
                .post(Entity.entity(request, MediaType.APPLICATION_JSON_TYPE))) {
            return read(response, Room.class);
        }
    }

    public Room updateOwnerRoom(long id, RoomRequest request) {
        try (Response response = request("owner/rooms/" + id)
                .put(Entity.entity(request, MediaType.APPLICATION_JSON_TYPE))) {
            return read(response, Room.class);
        }
    }

    public void deleteOwnerRoom(long id) {
        try (Response response = request("owner/rooms/" + id).delete()) {
            ensureSuccess(response);
        }
    }

    public List<Booking> getOwnerRequests() {
        try (Response response = request("owner/requests").get()) {
            return read(response, BOOKING_LIST);
        }
    }

    public List<Booking> getOwnerBookings() {
        try (Response response = request("owner/bookings").get()) {
            return read(response, BOOKING_LIST);
        }
    }

    public Booking acceptRequest(long id, String comment) {
        try (Response response = request("owner/requests/" + id + "/accept")
                .post(Entity.entity(new DecisionRequest(comment), MediaType.APPLICATION_JSON_TYPE))) {
            return read(response, Booking.class);
        }
    }

    public Booking refuseRequest(long id, String comment) {
        try (Response response = request("owner/requests/" + id + "/refuse")
                .post(Entity.entity(new DecisionRequest(comment), MediaType.APPLICATION_JSON_TYPE))) {
            return read(response, Booking.class);
        }
    }

    // ------------------------------------------------------------------
    // Espace ADMIN
    // ------------------------------------------------------------------

    public StatsResponse getStats() {
        try (Response response = request("admin/stats").get()) {
            return read(response, StatsResponse.class);
        }
    }

    public List<UserView> getUsers() {
        try (Response response = request("admin/users").get()) {
            return read(response, USER_LIST);
        }
    }

    public UserView createUser(UserAdminRequest request) {
        try (Response response = request("admin/users")
                .post(Entity.entity(request, MediaType.APPLICATION_JSON_TYPE))) {
            return read(response, UserView.class);
        }
    }

    public UserView updateUser(long id, UserAdminRequest request) {
        try (Response response = request("admin/users/" + id)
                .put(Entity.entity(request, MediaType.APPLICATION_JSON_TYPE))) {
            return read(response, UserView.class);
        }
    }

    public UserView updateUserStatus(long id, UserAdminRequest request) {
        try (Response response = request("admin/users/" + id + "/status")
                .method("PATCH", Entity.entity(request, MediaType.APPLICATION_JSON_TYPE))) {
            return read(response, UserView.class);
        }
    }

    public void deleteUser(long id) {
        try (Response response = request("admin/users/" + id).delete()) {
            ensureSuccess(response);
        }
    }

    public List<Room> getAdminRooms() {
        try (Response response = request("admin/rooms").get()) {
            return read(response, ROOM_LIST);
        }
    }

    public void deleteAdminRoom(long id) {
        try (Response response = request("admin/rooms/" + id).delete()) {
            ensureSuccess(response);
        }
    }

    public List<Booking> getAdminBookings() {
        try (Response response = request("admin/bookings").get()) {
            return read(response, BOOKING_LIST);
        }
    }

    public Booking updateBookingStatus(long id, StatusUpdateRequest request) {
        try (Response response = request("admin/bookings/" + id + "/status")
                .method("PATCH", Entity.entity(request, MediaType.APPLICATION_JSON_TYPE))) {
            return read(response, Booking.class);
        }
    }

    // ------------------------------------------------------------------
    // Notifications persistees
    // ------------------------------------------------------------------

    public List<Notification> getNotifications() {
        try (Response response = request("notifications").get()) {
            return read(response, NOTIFICATION_LIST);
        }
    }

    public long getUnreadCount() {
        try (Response response = request("notifications/unread-count").get()) {
            UnreadCountResponse count = read(response, UnreadCountResponse.class);
            return count == null ? 0 : count.getUnread();
        }
    }

    public void markNotificationRead(long id) {
        try (Response response = request("notifications/" + id + "/read").method("POST")) {
            ensureSuccess(response);
        }
    }

    public long markAllNotificationsRead() {
        try (Response response = request("notifications/read-all").method("POST")) {
            UnreadCountResponse count = read(response, UnreadCountResponse.class);
            return count == null ? 0 : count.getUnread();
        }
    }

    private void ensureSuccess(Response response) {
        if (response.getStatus() >= 400) {
            throw toApiException(response);
        }
    }

    private <T> T read(Response response, Class<T> type) {
        ensureSuccess(response);
        if (response.getStatus() == 204) {
            return null;
        }
        return response.readEntity(type);
    }

    private <T> T read(Response response, GenericType<T> type) {
        ensureSuccess(response);
        return response.readEntity(type);
    }

    private ApiException toApiException(Response response) {
        int status = response.getStatus();
        String body;
        try {
            body = response.readEntity(String.class);
        } catch (RuntimeException ex) {
            body = "";
        }
        String message = "Erreur HTTP " + status;
        if (body != null && !body.isBlank()) {
            try {
                ErrorResponse error = errorMapper.readValue(body, ErrorResponse.class);
                if (error.getMessage() != null && !error.getMessage().isBlank()) {
                    message = error.getMessage();
                }
            } catch (Exception ignored) {
                message = body;
            }
        }
        return new ApiException(status, message);
    }


    // ------------------------------------------------------------------
    // Chat temps reel (JMS + persistance SQLite)
    // ------------------------------------------------------------------

    public java.util.List<com.masalle.chat.ChatConversation> getChatConversations() {
        try (Response response = request("chat/conversations").get()) {
            return read(response, CHAT_CONVERSATION_LIST);
        }
    }

    public java.util.List<com.masalle.model.User> getChatUsers() {
        try (Response response = request("chat/users").get()) {
            return read(response, CHAT_USER_LIST);
        }
    }

    public long openPrivateChat(long otherUserId) {
        try (Response response = request("chat/conversations/private")
                .post(Entity.entity(java.util.Map.of("userId", otherUserId), MediaType.APPLICATION_JSON_TYPE))) {
            return readConversationId(response);
        }
    }

    public long openBookingChat(long bookingId) {
        try (Response response = request("chat/conversations/booking/" + bookingId).method("POST")) {
            return readConversationId(response);
        }
    }

    public java.util.List<com.masalle.chat.ChatMessage> getChatMessages(long conversationId) {
        try (Response response = request("chat/conversations/" + conversationId + "/messages").get()) {
            return read(response, CHAT_MESSAGE_LIST);
        }
    }

    public com.masalle.chat.ChatMessage sendChatMessage(long conversationId, String content) {
        try (Response response = request("chat/conversations/" + conversationId + "/messages")
                .post(Entity.entity(java.util.Map.of("content", content), MediaType.APPLICATION_JSON_TYPE))) {
            return read(response, com.masalle.chat.ChatMessage.class);
        }
    }

    public void markChatRead(long conversationId) {
        try (Response response = request("chat/conversations/" + conversationId + "/read").method("POST")) {
            ensureSuccess(response);
        }
    }

    public long getChatUnreadCount() {
        try (Response response = request("chat/unread-count").get()) {
            java.util.Map<String, Long> map = read(response, java.util.Map.class);
            Object v = map == null ? null : map.get("unreadCount");
            return v == null ? 0L : ((Number) v).longValue();
        }
    }

    private long readConversationId(Response response) {
        java.util.Map<String, Object> map = read(response, java.util.Map.class);
        Object v = map == null ? null : map.get("conversationId");
        return v == null ? -1L : ((Number) v).longValue();
    }

}