package com.masalle.server.rest;

import com.masalle.dto.UnreadCountResponse;
import com.masalle.model.Notification;
import com.masalle.server.security.AuthPrincipal;
import com.masalle.server.service.AuthService;
import com.masalle.server.service.NotificationService;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

import java.util.List;

/**
 * Notifications persistees du compte connecte.
 *
 * GET  /api/notifications                -> liste (plus recentes d'abord)
 * GET  /api/notifications/unread-count   -> compteur de non-lues
 * POST /api/notifications/{id}/read      -> marque une notification comme lue
 * POST /api/notifications/read-all       -> marque toutes les notifications comme lues
 */
@Path("/notifications")
@Produces(MediaType.APPLICATION_JSON)
public class NotificationResource {
    private final AuthService authService;
    private final NotificationService notificationService;

    @jakarta.inject.Inject
    public NotificationResource(AuthService authService, NotificationService notificationService) {
        this.authService = authService;
        this.notificationService = notificationService;
    }

    @GET
    public List<Notification> list(@HeaderParam("Authorization") String authorizationHeader) {
        AuthPrincipal principal = AuthSupport.require(authService, authorizationHeader);
        return notificationService.listForUser(principal.userId());
    }

    @GET
    @Path("/unread-count")
    public UnreadCountResponse unreadCount(@HeaderParam("Authorization") String authorizationHeader) {
        AuthPrincipal principal = AuthSupport.require(authService, authorizationHeader);
        return new UnreadCountResponse(notificationService.unreadCount(principal.userId()));
    }

    @POST
    @Path("/{id}/read")
    public Response markRead(@HeaderParam("Authorization") String authorizationHeader,
                             @PathParam("id") long id) {
        AuthPrincipal principal = AuthSupport.require(authService, authorizationHeader);
        notificationService.markRead(principal.userId(), id);
        return Response.noContent().build();
    }

    @POST
    @Path("/read-all")
    public UnreadCountResponse markAllRead(@HeaderParam("Authorization") String authorizationHeader) {
        AuthPrincipal principal = AuthSupport.require(authService, authorizationHeader);
        notificationService.markAllRead(principal.userId());
        return new UnreadCountResponse(notificationService.unreadCount(principal.userId()));
    }
}
