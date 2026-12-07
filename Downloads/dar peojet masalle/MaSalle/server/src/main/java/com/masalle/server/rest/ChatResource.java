package com.masalle.server.rest;

import com.masalle.chat.ChatConversation;
import com.masalle.chat.ChatMessage;
import com.masalle.model.Booking;
import com.masalle.model.Room;
import com.masalle.model.User;
import com.masalle.server.chat.ChatDao;
import com.masalle.server.chat.ChatService;
import com.masalle.server.security.AuthPrincipal;
import com.masalle.server.service.AuthService;
import com.masalle.server.service.BookingService;
import com.masalle.server.service.RoomService;
import com.masalle.server.service.exception.NotFoundException;

import jakarta.inject.Inject;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.List;
import java.util.Map;

/**
 * Chat temps reel. Toutes les routes exigent une session authentifiee.
 * L'identite de l'expediteur est toujours celle du token, jamais un id client.
 */
@Path("/chat")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class ChatResource {

    @Inject
    private AuthService authService;
    @Inject
    private ChatService chatService;
    @Inject
    private BookingService bookingService;
    @Inject
    private RoomService roomService;

    @GET
    @Path("/users")
    public List<User> users(@HeaderParam("Authorization") String authorization) {
        AuthPrincipal me = AuthSupport.require(authService, authorization);
        // On ne renvoie pas les hashes de mot de passe.
        return chatService.listAvailableUsers(me.userId()).stream().map(ChatResource::safe).toList();
    }

    @GET
    @Path("/conversations")
    public List<ChatConversation> conversations(@HeaderParam("Authorization") String authorization) {
        AuthPrincipal me = AuthSupport.require(authService, authorization);
        return chatService.listConversations(me.userId());
    }

    @POST
    @Path("/conversations/private")
    public Response openPrivate(@HeaderParam("Authorization") String authorization, Map<String, Long> body) {
        AuthPrincipal me = AuthSupport.require(authService, authorization);
        Long otherUserId = body == null ? null : body.get("userId");
        if (otherUserId == null) {
            otherUserId = body == null ? null : body.get("otherUserId");
        }
        if (otherUserId == null) {
            return Response.status(Response.Status.BAD_REQUEST)
                    .entity(Map.of("error", "userId obligatoire")).build();
        }
        long conversationId = chatService.openPrivateConversation(me.userId(), otherUserId);
        return Response.ok(Map.of("conversationId", conversationId)).build();
    }

    @POST
    @Path("/conversations/booking/{bookingId}")
    public Response openBooking(@HeaderParam("Authorization") String authorization,
                                @PathParam("bookingId") long bookingId) {
        AuthPrincipal me = AuthSupport.require(authService, authorization);
        Booking booking = bookingService.getBooking(bookingId); // 404 si inconnu
        Room room = roomService.getRoom(booking.getRoomId());
        // droit d'acces : demandeur, proprietaire de la salle, ou ADMIN
        boolean allowed = me.userId() == idOr(booking.getUserId(), -1)
                || me.userId() == idOr(room.getOwnerId(), -1)
                || me.role() == com.masalle.model.Role.ADMIN;
        if (!allowed) {
            throw new NotFoundException("Conversation introuvable");
        }
        java.util.List<Long> participants = new java.util.ArrayList<>();
        if (booking.getUserId() != null) participants.add(booking.getUserId());
        if (room.getOwnerId() != null) participants.add(room.getOwnerId());
        participants.add(me.userId());
        long conversationId = chatService.openBookingConversation(me.userId(), bookingId, participants);
        return Response.ok(Map.of("conversationId", conversationId)).build();
    }

    @GET
    @Path("/conversations/{id}/messages")
    public List<ChatMessage> messages(@HeaderParam("Authorization") String authorization,
                                      @PathParam("id") long conversationId,
                                      @QueryParam("limit") int limit) {
        AuthPrincipal me = AuthSupport.require(authService, authorization);
        return chatService.listMessages(me.userId(), conversationId, limit <= 0 ? 500 : limit);
    }

    @POST
    @Path("/conversations/{id}/messages")
    public ChatMessage send(@HeaderParam("Authorization") String authorization,
                            @PathParam("id") long conversationId, Map<String, String> body) {
        AuthPrincipal me = AuthSupport.require(authService, authorization);
        String content = body == null ? null : body.get("content");
        if (content == null) {
            content = body == null ? null : body.get("body");
        }
        return chatService.sendMessage(me.userId(), conversationId, content);
    }

    @POST
    @Path("/conversations/{id}/read")
    public Response markRead(@HeaderParam("Authorization") String authorization,
                             @PathParam("id") long conversationId) {
        AuthPrincipal me = AuthSupport.require(authService, authorization);
        return Response.ok(Map.of("marked", chatService.markRead(me.userId(), conversationId))).build();
    }

    @GET
    @Path("/unread-count")
    public Map<String, Long> unreadCount(@HeaderParam("Authorization") String authorization) {
        AuthPrincipal me = AuthSupport.require(authService, authorization);
        return Map.of("unreadCount", chatService.unreadCount(me.userId()));
    }

    private static long idOr(Long value, long fallback) {
        return value == null ? fallback : value;
    }

    private static User safe(User user) {
        User copy = new User();
        copy.setId(user.getId());
        copy.setFirstName(user.getFirstName());
        copy.setLastName(user.getLastName());
        copy.setEmail(user.getEmail());
        copy.setRole(user.getRole());
        copy.setStatus(user.getStatus());
        return copy; // pas de passwordHash
    }
}
