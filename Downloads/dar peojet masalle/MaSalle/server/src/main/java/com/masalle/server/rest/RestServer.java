package com.masalle.server.rest;

import com.masalle.config.AppConfig;
import com.masalle.server.config.DatabaseManager;
import com.masalle.server.dao.NotificationDao;
import com.masalle.server.dao.SessionDao;
import com.masalle.server.dao.UserDao;
import com.masalle.server.service.AuthService;
import com.masalle.server.service.BookingService;
import com.masalle.server.service.NotificationService;
import com.masalle.server.service.RoomService;
import com.masalle.server.service.UserService;
import com.sun.net.httpserver.HttpServer;
import org.glassfish.jersey.internal.inject.AbstractBinder;
import org.glassfish.jersey.jackson.JacksonFeature;
import org.glassfish.jersey.jdkhttp.JdkHttpServerFactory;
import org.glassfish.jersey.server.ResourceConfig;

import java.net.URI;

/**
 * Demarre l'API REST avec le conteneur HTTP du JDK (aucun serveur externe).
 * L'URI de base /api/ est prefixee a tous les @Path des ressources.
 *
 * Les routes legacy /rooms et /bookings restent ouvertes pour ne pas casser
 * l'interface web ni les tests existants. Les nouvelles routes sensibles
 * (/auth, /me, /my, /owner, /admin, /notifications) verifient un token Bearer
 * et un role cote serveur.
 */
public final class RestServer {
    private final RoomService roomService;
    private final BookingService bookingService;
    private final DatabaseManager databaseManager;
    private final AuthService authService;
    private final UserService userService;
    private final NotificationService notificationService;
    private com.masalle.server.chat.ChatService chatService;
    private final com.masalle.server.chat.ChatMessagePublisher chatPublisher;
    private final int port;
    private HttpServer httpServer;

    /**
     * Constructeur historique (tests et usages existants) : les services
     * d'authentification et de notifications sont derives de la base.
     */
    public RestServer(RoomService roomService, BookingService bookingService,
                      DatabaseManager databaseManager, int port) {
        this(roomService, bookingService, databaseManager, port, null, null, null);
    }

    public RestServer(RoomService roomService, BookingService bookingService,
                      DatabaseManager databaseManager, int port, AuthService authService,
                      UserService userService, NotificationService notificationService) {
        this.roomService = roomService;
        this.bookingService = bookingService;
        this.databaseManager = databaseManager;
        this.port = port;

        UserDao userDao = new UserDao(databaseManager);
        SessionDao sessionDao = new SessionDao(databaseManager);
        NotificationDao notificationDao = new NotificationDao(databaseManager);
        this.notificationService = notificationService != null
                ? notificationService : new NotificationService(notificationDao, userDao);
        this.authService = authService != null
                ? authService : new AuthService(userDao, sessionDao, this.notificationService);
        this.userService = userService != null
                ? userService : new UserService(userDao, sessionDao, this.notificationService);

        // Le service de reservation notifie les proprietaires et les demandeurs.
        this.bookingService.setNotificationService(this.notificationService);

        // Chat temps reel (JMS + SQLite). Le publisher est conserve pour etre
        // ferme proprement a l'arret : sans cela la connexion JMS du chat
        // restait ouverte apres l'arret du serveur.
        com.masalle.server.chat.ChatDao chatDao = new com.masalle.server.chat.ChatDao(databaseManager);
        this.chatPublisher = new com.masalle.server.chat.ChatMessagePublisher();
        this.chatService = new com.masalle.server.chat.ChatService(chatDao, userDao, chatPublisher, this.notificationService);
    }

    public synchronized void start() {
        if (httpServer != null) {
            return;
        }
        ResourceConfig config = new ResourceConfig();
        config.register(RoomResource.class);
        config.register(AvailabilityResource.class);
        config.register(BookingResource.class);
        config.register(HealthResource.class);
        config.register(AuthResource.class);
        config.register(UserResource.class);
        config.register(UserBookingResource.class);
        config.register(OwnerResource.class);
        config.register(AdminResource.class);
        config.register(NotificationResource.class);
        config.register(ChatResource.class);
        config.register(new AbstractBinder() {
            @Override
            protected void configure() {
                bind(roomService).to(RoomService.class);
                bind(bookingService).to(BookingService.class);
                bind(databaseManager).to(DatabaseManager.class);
                bind(authService).to(AuthService.class);
                bind(userService).to(UserService.class);
                bind(notificationService).to(NotificationService.class);
                bind(chatService).to(com.masalle.server.chat.ChatService.class);
            }
        });
        config.register(JacksonFeature.class);
        config.register(CorsFilter.class);
        config.register(ApiExceptionMappers.ValidationMapper.class);
        config.register(ApiExceptionMappers.UnauthorizedMapper.class);
        config.register(ApiExceptionMappers.ForbiddenMapper.class);
        config.register(ApiExceptionMappers.NotFoundMapper.class);
        config.register(ApiExceptionMappers.ConflictMapper.class);
        config.register(ApiExceptionMappers.IllegalArgumentExceptionMapper.class);
        config.register(ApiExceptionMappers.GenericMapper.class);

        // L'API REST est montee sur /api/. On ajoute aussi un handler statique sur /
        // pour servir l'interface web MaSalle (remplace l'usage console).
        // ECOUTE sur toutes les interfaces IPv4 (multi-VM) : adresse d'ecoute
        // distincte de l'adresse annoncee. URI de bind != URI publique.
        URI baseUri = URI.create(AppConfig.restBindUri(port) + "/");
        httpServer = JdkHttpServerFactory.createHttpServer(baseUri, config, false);
        httpServer.createContext("/", new WebStaticHandler());
        httpServer.start();
    }

    public synchronized void stop() {
        if (httpServer != null) {
            httpServer.stop(0);
            httpServer = null;
        }
        if (chatPublisher != null) {
            chatPublisher.close();
        }
    }

    /** Nombre de publications chat JMS en echec (diagnostic / sante). */
    public long getChatPublishFailureCount() {
        return chatPublisher == null ? 0 : chatPublisher.getFailedCount();
    }

    public int getPort() {
        return port;
    }

    public String getBaseUri() {
        return AppConfig.restLocalBaseUri(port);
    }

    public String getWebUrl() {
        return "http://localhost:" + port + "/";
    }
}


