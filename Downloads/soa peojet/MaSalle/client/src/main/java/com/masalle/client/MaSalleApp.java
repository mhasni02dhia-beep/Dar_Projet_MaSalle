package com.masalle.client;

import com.masalle.client.api.RestClient;
import com.masalle.client.api.SoapClient;
import com.masalle.client.notification.RmiNotificationClient;
import com.masalle.client.rmi.RmiReservationClient;
import com.masalle.client.jms.JmsNotificationSubscriber;
import com.masalle.client.chat.ChatMessageSubscriber;
import com.masalle.notification.NotificationType;
import com.masalle.notification.NotificationEvent;
import com.masalle.jms.JmsNotificationMessage;
import com.masalle.chat.ChatMessage;
import com.masalle.client.ui.AuthView;
import com.masalle.client.ui.Fx;
import com.masalle.client.ui.MainView;
import com.masalle.client.ui.UiUtils;
import com.masalle.config.AppConfig;
import com.masalle.dto.LoginRequest;
import com.masalle.dto.UserView;
import com.masalle.model.Role;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.stage.Stage;
import javafx.util.Duration;

/**
 * Application JavaFX MaSalle.
 *
 * L'interface ne parle jamais directement a SQLite : elle appelle REST ou SOAP.
 * Cela respecte l'architecture SOA demandee et permet de montrer que les deux
 * protocoles partagent les memes regles metier. Elle s'abonne en plus au hub
 * RMI pour recevoir les notifications de reservation en temps reel.
 *
 * Au demarrage, l'utilisateur s'authentifie. Le token Bearer renvoye par le
 * serveur est memorise par RestClient et joint a chaque appel protege. La
 * navigation est ensuite adaptee au role (USER, OWNER, ADMIN).
 */
public class MaSalleApp extends Application {
    private Stage stage;
    private RestClient restClient;
    private SoapClient soapClient;
    private RmiNotificationClient notificationClient;
    private RmiReservationClient rmiReservationClient;
    private JmsNotificationSubscriber jmsSubscriber;
    private ChatMessageSubscriber chatSubscriber;
    private com.masalle.client.presence.TcpPresenceConnector tcpPresence;
    private MainView mainView;

    @Override
    public void start(Stage stage) {
        this.stage = stage;

        // JNDI LDAP (optionnel) : decouverte REST/SOAP/RMI/CORBA/JMS si
        // masalle.jndi.ldap.enabled=true ; les valeurs explicites -D/MASALLE_*
        // gardent la priorite. N'empeche jamais le demarrage.
        try {
            if (com.masalle.jndi.MaSalleServiceDiscovery.discoverAndApply()) {
                System.out.println("[JNDI] Services decouverts via LDAP.");
                System.out.println("[JNDI] REST=" + AppConfig.restBaseUri());
                System.out.println("[JNDI] SOAP=" + AppConfig.soapUrl());
                System.out.println("[JNDI] RMI=" + AppConfig.rmiUrl());
                System.out.println("[JNDI] JMS=" + AppConfig.jmsUrl());
            }
        } catch (Exception ex) {
            System.err.println("[JNDI] Decouverte LDAP indisponible : " + ex.getMessage()
                    + " ; configuration environnement conservee.");
        }

        restClient = new RestClient();
        soapClient = new SoapClient();

        stage.setTitle("MaSalle - Gestion et reservation des salles");
        stage.setMinWidth(1100);
        stage.setMinHeight(700);

        showAuth();
        stage.show();

        if (smokeMode()) {
            smokeLogin();
        }

        System.out.println("[UI] JavaFX connectee a " + restClient.getBaseUri()
                + " et " + soapClient.getEndpoint());
    }

    // ------------------------------------------------------------------
    // Authentification
    // ------------------------------------------------------------------

    private void showAuth() {
        stopNotificationClient();
        stopRmiReservation();
        stopJmsSubscriber();
        stopChatSubscriber();
        stopTcpPresence();
        mainView = null;

        AuthView authView = new AuthView(restClient, soapClient, this::onAuthenticated);
        Scene scene = new Scene(authView.getRoot(), 1280, 820);
        scene.getStylesheets().add(UiUtils.stylesheet());
        stage.setScene(scene);
        stage.setTitle("MaSalle - Connexion");
        if (!stage.isShowing()) {
            stage.show();
        }
    }

    private void onAuthenticated(UserView user) {
        if (user == null) {
            showAuth();
            return;
        }
        MainView view = new MainView(restClient, soapClient, user, this::logout);
        Scene scene = new Scene(view.getRoot(), 1280, 820);
        scene.getStylesheets().add(UiUtils.stylesheet());

        mainView = view;
        stage.setScene(scene);
        stage.setTitle("MaSalle - " + (user.getRole() == null
                ? "Espace" : user.getRole().getLabel()));
        if (!stage.isShowing()) {
            stage.show();
        }

        view.start();
        startNotificationClient(view);
        startRmiReservation(view);
        startJmsSubscriber(view);
        startChatSubscriber(view);
        startTcpPresence(view, user);

        System.out.println("[UI] Connecte : " + user.getEmail()
                + " (" + user.getRole() + ")");

        if (smokeMode()) {
            scheduleSmoke(view);
        }
    }

    private void logout() {
        stopNotificationClient();
        stopRmiReservation();
        stopJmsSubscriber();
        stopChatSubscriber();
        stopTcpPresence();
        mainView = null;
        Fx.run(() -> {
                    restClient.logout();
                    return null;
                },
                ignored -> showAuth(),
                error -> {
                    System.out.println("[UI] Deconnexion locale : " + error.getMessage());
                    showAuth();
                });
    }

    /**
     * En mode smoke uniquement : connexion automatique avec le compte de
     * demonstration choisi (ADMIN par defaut), puis parcours des ecrans.
     *
     * On peut cibler un autre role sans modifier le code :
     *   -Dmasalle.ui.smoke.email=proprietaire@masalle.local
     *   -Dmasalle.ui.smoke.password=Owner123!
     */
    private void smokeLogin() {
        String email = firstNonBlank(System.getProperty("masalle.ui.smoke.email"),
                System.getenv("MASALLE_UI_SMOKE_EMAIL"), "admin@masalle.local");
        String password = firstNonBlank(System.getProperty("masalle.ui.smoke.password"),
                System.getenv("MASALLE_UI_SMOKE_PASSWORD"), "Admin123!");
        Fx.run(() -> restClient.login(new LoginRequest(email, password)),
                auth -> onAuthenticated(auth.getUser()),
                error -> System.out.println("[UI] Smoke : connexion impossible - "
                        + error.getMessage()));
    }

    private String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------
    // Notifications RMI
    // ------------------------------------------------------------------

    /**
     * Connexion RMI en arriere-plan : l'interface reste reactive meme si le
     * registre RMI n'est pas encore disponible. L'abonnement est recree a
     * chaque connexion afin qu'il soit ferme a la deconnexion.
     */
    private void startNotificationClient(MainView view) {
        stopNotificationClient();
        notificationClient = new RmiNotificationClient(event -> Platform.runLater(() -> {
            MainView current = mainView;
            if (current == view) {
                current.onNotification(event);
            }
        }));
        Thread thread = new Thread(() -> {
            try {
                notificationClient.connect();
                Platform.runLater(() -> {
                    if (mainView == view) {
                        view.setRmiNotificationStatus(true, AppConfig.rmiUrl());
                    }
                });
                System.out.println("[RMI] Abonne aux notifications : " + AppConfig.rmiUrl());
            } catch (Exception ex) {
                Platform.runLater(() -> {
                    if (mainView == view) {
                        view.setRmiNotificationStatus(false, AppConfig.rmiUrl());
                    }
                });
                System.out.println("[RMI] Notifications indisponibles : " + ex.getMessage());
            }
        }, "masalle-rmi-client");
        thread.setDaemon(true);
        thread.start();
    }

    // ---- RMI reservation (appels distants) ----------------------------
    private void startRmiReservation(MainView view) {
        stopRmiReservation();
        rmiReservationClient = new RmiReservationClient();
        Thread thread = new Thread(() -> {
            boolean ok = rmiReservationClient.reconnect();
            Platform.runLater(() -> {
                if (mainView == view) {
                    view.setRmiReservationClient(ok ? rmiReservationClient : null);
                    view.setRmiReservationStatus(ok, com.masalle.config.AppConfig.rmiUrl());
                    if (!ok) {
                        System.out.println("[RMI] Service reservation indisponible.");
                    }
                }
            });
        }, "masalle-rmi-reservation");
        thread.setDaemon(true);
        thread.start();
    }

    private void stopRmiReservation() {
        if (rmiReservationClient != null) {
            rmiReservationClient.close();
            rmiReservationClient = null;
        }
    }

    // ---- JMS notifications systeme (Artemis) --------------------------
    private void startJmsSubscriber(MainView view) {
        stopJmsSubscriber();
        String jmsUrl = com.masalle.config.AppConfig.jmsUrl();
        JmsNotificationSubscriber subscriber = new JmsNotificationSubscriber(
                jmsUrl,
                com.masalle.config.AppConfig.jmsUser(),
                com.masalle.config.AppConfig.jmsPassword(),
                message -> Platform.runLater(() -> {
                    if (mainView == view) {
                        view.onNotification(toRmiEvent(message));
                        // Le chat prive est traite separement par ChatMessageSubscriber.
                    }
                }));
        jmsSubscriber = subscriber;
        subscriber.setStatusListener(ok -> Platform.runLater(() -> {
            if (mainView == view) {
                view.setJmsStatus(ok, jmsUrl + (ok ? "" : " : " + String.valueOf(subscriber.getLastError())));
                if (!ok) {
                    System.out.println("[JMS] Broker indisponible : " + subscriber.getLastError());
                }
            }
        }));
        Thread thread = new Thread(subscriber::connect, "masalle-jms-subscriber");
        thread.setDaemon(true);
        thread.start();
    }

    private void stopJmsSubscriber() {
        if (jmsSubscriber != null) {
            jmsSubscriber.close();
            jmsSubscriber = null;
        }
    }

    // ---- Chat JMS prive ----------------------------------------------
    private void startChatSubscriber(MainView view) {
        stopChatSubscriber();
        if (view.getChatView() == null || view.getUser() == null || view.getUser().getId() == null) {
            return;
        }
        ChatViewHolder holder = new ChatViewHolder(view);
        chatSubscriber = new ChatMessageSubscriber(
                com.masalle.config.AppConfig.jmsUrl(),
                com.masalle.config.AppConfig.jmsUser(),
                com.masalle.config.AppConfig.jmsPassword(),
                view.getUser().getId(),
                message -> {
                    Platform.runLater(() -> {
                        if (mainView == view && view.getChatView() != null) {
                            view.getChatView().onIncomingMessage(message);
                        }
                    });
                    holder.noop();
                });
        Thread thread = new Thread(() -> chatSubscriber.connect(), "masalle-chat-jms");
        thread.setDaemon(true);
        thread.start();
    }

    private void stopChatSubscriber() {
        if (chatSubscriber != null) {
            chatSubscriber.close();
            chatSubscriber = null;
        }
    }

    // ---- Presence TCP + heartbeat --------------------------------------
    private void startTcpPresence(MainView view, UserView user) {
        stopTcpPresence();
        String host = AppConfig.tcpPresenceHost();
        int port = AppConfig.tcpPresencePort();
        long userId = user == null || user.getId() == null ? -1L : user.getId();
        String role = user == null || user.getRole() == null ? "UNKNOWN" : user.getRole().name();
        String clientId = "desktop-" + (userId < 0 ? "anon" : userId) + "-"
                + ProcessHandle.current().pid() + "-" + java.util.UUID.randomUUID();
        com.masalle.client.presence.TcpPresenceConnector connector =
                new com.masalle.client.presence.TcpPresenceConnector(host, port, clientId, role, 5_000);
        tcpPresence = connector;
        Thread thread = new Thread(() -> {
            try {
                connector.connect();
                System.out.println("[TCP] Presence connectee : " + host + ":" + port + " id=" + clientId);
            } catch (Exception ex) {
                System.out.println("[TCP] Presence indisponible : " + ex.getMessage());
            }
        }, "masalle-tcp-presence");
        thread.setDaemon(true);
        thread.start();
    }

    private void stopTcpPresence() {
        if (tcpPresence != null) {
            tcpPresence.close();
            tcpPresence = null;
        }
    }

    private static NotificationEvent toRmiEvent(JmsNotificationMessage m) {
        NotificationType type = switch (m.getEventType() == null
                ? com.masalle.jms.JmsEventType.BOOKING_CREATED : m.getEventType()) {
            case BOOKING_CANCELLED -> NotificationType.BOOKING_CANCELLED;
            case BOOKING_ACCEPTED -> NotificationType.BOOKING_ACCEPTED;
            case BOOKING_REFUSED -> NotificationType.BOOKING_REFUSED;
            case ROOM_UPDATED -> NotificationType.ROOM_UPDATED;
            case BOOKING_REQUEST -> NotificationType.BOOKING_REQUEST;
            case CHAT_MESSAGE -> NotificationType.BOOKING_CREATED;
            case BOOKING_CREATED -> NotificationType.BOOKING_CREATED;
        };
        return new NotificationEvent(0L, type,
                m.getDescription() == null ? m.getTitle() : m.getDescription(),
                m.getBookingId(), m.getRoomId(), m.getRoomName(), m.getTitle(),
                m.getOrganizer(), m.getStartDateTime(), m.getEndDateTime(), m.getOccurredAt());
    }

    private record ChatViewHolder(MainView view) {
        void noop() {
        }
    }

    private void stopNotificationClient() {
        if (notificationClient != null) {
            notificationClient.close();
            notificationClient = null;
        }
    }

    // ------------------------------------------------------------------
    // Mode de verification automatisee
    // ------------------------------------------------------------------

    /**
     * Affiche successivement les ecrans du role connecte puis quitte. Il ne
     * s'active que par -Dmasalle.ui.smoke=true ou MASALLE_UI_SMOKE=1.
     */
    private boolean smokeMode() {
        return Boolean.parseBoolean(System.getProperty("masalle.ui.smoke", "false"))
                || "1".equals(System.getenv("MASALLE_UI_SMOKE"));
    }

    private void scheduleSmoke(MainView view) {
        System.out.println("[UI] Mode smoke active : parcours automatique des ecrans.");
        Timeline timeline = new Timeline();
        timeline.getKeyFrames().add(new KeyFrame(Duration.seconds(1.2), event -> view.showDashboard()));

        Role role = view.getUser() == null ? Role.USER : view.getUser().getRole();
        if (role == Role.ADMIN) {
            timeline.getKeyFrames().add(new KeyFrame(Duration.seconds(2.2), event -> view.showAdminUsers()));
            timeline.getKeyFrames().add(new KeyFrame(Duration.seconds(3.2), event -> view.showAdminRooms()));
            timeline.getKeyFrames().add(new KeyFrame(Duration.seconds(4.2), event -> view.showAdminBookings()));
        } else if (role == Role.OWNER) {
            timeline.getKeyFrames().add(new KeyFrame(Duration.seconds(2.2), event -> view.showOwnerRooms()));
            timeline.getKeyFrames().add(new KeyFrame(Duration.seconds(3.2), event -> view.showOwnerRequests()));
        } else {
            timeline.getKeyFrames().add(new KeyFrame(Duration.seconds(2.2), event -> view.showUserHistory()));
        }
        timeline.getKeyFrames().add(new KeyFrame(Duration.seconds(5.2), event -> view.showNotifications()));
        timeline.getKeyFrames().add(new KeyFrame(Duration.seconds(6.4), event -> {
            System.out.println("[UI] Smoke OK : ecrans du role " + role + " affiches.");
            System.out.println("[UI] Fermeture de MaSalle (mode smoke).");
            System.out.flush();
            // En mode smoke uniquement, on termine le processus de facon
            // deterministe : certains environnements JavaFX 21 gardent une
            // fenetre interne et la sortie implicite ne se declenche pas.
            System.exit(0);
        }));
        timeline.play();
    }

    @Override
    public void stop() {
        stopNotificationClient();
        stopRmiReservation();
        stopJmsSubscriber();
        stopChatSubscriber();
        stopTcpPresence();
        if (restClient != null && restClient.isAuthenticated()) {
            try {
                restClient.logout();
            } catch (RuntimeException ignored) {
                // Le serveur est peut-etre deja arrete.
            }
        }
        System.out.println("[UI] Fermeture de MaSalle (REST=" + AppConfig.restBaseUri()
                + ", SOAP=" + AppConfig.soapUrl() + ", RMI=" + AppConfig.rmiUrl() + ")");
    }

    public static void main(String[] args) {
        launch(args);
    }
}
