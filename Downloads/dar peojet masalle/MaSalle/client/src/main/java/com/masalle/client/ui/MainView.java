package com.masalle.client.ui;

import com.masalle.client.api.RestClient;
import com.masalle.client.api.SoapClient;
import com.masalle.dto.UserView;
import com.masalle.model.Role;
import com.masalle.notification.NotificationEvent;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Ossature principale de l'IHM : barre laterale de navigation, en-tete,
 * zone centrale interchangeable et pied de page.
 *
 * L'ossature est adaptee au role du compte connecte :
 *  - USER  : espace personnel, historique, notifications ;
 *  - OWNER : salles, demandes recues, notifications ;
 *  - ADMIN : comptes, salles, reservations, notifications.
 *
 * Le constructeur sans utilisateur conserve l'ancienne navigation (tableau de
 * bord, salles, reservations) pour ne supprimer aucune fonctionnalite.
 */
public class MainView {
    private final BorderPane root = new BorderPane();
    private final StackPane content = new StackPane();
    private final Label titleLabel = new Label();
    private final Label subtitleLabel = new Label();
    private final Label restPill = new Label("REST : verification...");
    private final Label soapPill = new Label("SOAP : verification...");
    private final Label rmiPill = new Label("RMI : verification...");
    private final Label jmsPill = new Label("JMS : verification...");
    private final Label footerLabel = new Label();
    private final Map<String, MaSalleView> views = new LinkedHashMap<>();
    private ChatView chatView;
    private com.masalle.client.rmi.RmiReservationClient rmiReservationClient;
    private final Map<String, ToggleButton> navButtons = new LinkedHashMap<>();
    private final ToggleGroup navGroup = new ToggleGroup();
    private boolean rmiReservationUp;
    private boolean rmiNotificationsUp;

    private final RestClient restClient;
    private final SoapClient soapClient;
    private final UserView currentUser;
    private final Runnable onLogout;

    /**
     * Ancienne ossature (sans authentification), conservee pour compatibilite.
     */
    public MainView(RestClient restClient, SoapClient soapClient) {
        this(restClient, soapClient, null, null);
    }

    public MainView(RestClient restClient, SoapClient soapClient,
                    UserView currentUser, Runnable onLogout) {
        this.restClient = restClient;
        this.soapClient = soapClient;
        this.currentUser = currentUser;
        this.onLogout = onLogout;

        root.getStyleClass().add("app-root");
        root.setLeft(buildSidebar());
        root.setCenter(buildCenter());
        root.setBottom(buildFooter());

        if (currentUser == null) {
            registerLegacyViews();
        } else {
            registerRoleViews(currentUser.getRole());
        }

        if (!views.isEmpty()) {
            select(views.keySet().iterator().next());
        }
    }

    public BorderPane getRoot() {
        return root;
    }

    public RestClient getRestClient() {
        return restClient;
    }

    public SoapClient getSoapClient() {
        return soapClient;
    }

    public UserView getUser() {
        return currentUser;
    }

    private void registerLegacyViews() {
        register("dashboard", new DashboardView(restClient, soapClient, this));
        register("rooms", new RoomsView(restClient, this));
        register("bookings", new BookingsView(restClient, soapClient, this));
    }

    private void registerRoleViews(Role role) {
        if (role == Role.OWNER) {
            register("dashboard", new OwnerDashboardView(restClient, currentUser, this));
            register("owner-rooms", new OwnerRoomsView(restClient, this));
            register("owner-requests", new OwnerRequestsView(restClient, this));
            register("notifications", new NotificationsView(restClient, this));
        } else if (role == Role.ADMIN) {
            register("dashboard", new AdminDashboardView(restClient, currentUser, this));
            register("admin-users", new AdminUsersView(restClient, currentUser, this));
            register("admin-rooms", new AdminRoomsView(restClient, this));
            register("admin-bookings", new AdminBookingsView(restClient, this));
            register("notifications", new NotificationsView(restClient, this));
        } else {
            register("dashboard", new UserDashboardView(restClient, currentUser, this));
            register("user-history", new UserHistoryView(restClient, currentUser, this));
            register("notifications", new NotificationsView(restClient, this));
        }
        registerChat();
    }

    private void registerChat() {
        if (currentUser != null && currentUser.getId() != null) {
            chatView = new ChatView(restClient, currentUser.getId());
            register("chat", chatView);
        }
    }

    public ChatView getChatView() {
        return chatView;
    }

    public com.masalle.client.rmi.RmiReservationClient getRmiReservationClient() {
        return rmiReservationClient;
    }

    public void setRmiReservationClient(com.masalle.client.rmi.RmiReservationClient client) {
        this.rmiReservationClient = client;
    }

    /** Lance les premiers chargements sans bloquer le thread JavaFX. */
    public void start() {
        refreshAll();
        checkConnections();
    }

    public void refreshAll() {
        views.values().forEach(MaSalleView::refresh);
        checkConnections();
    }

    public void showDashboard() {
        select("dashboard");
    }

    public void showRooms() {
        select("rooms");
    }

    public void showBookings() {
        select("bookings");
    }

    public void showUserHistory() {
        select("user-history");
    }

    public void showNotifications() {
        select("notifications");
    }

    public void showChat() {
        select("chat");
    }

    public void showOwnerRooms() {
        select("owner-rooms");
    }

    public void showOwnerRequests() {
        select("owner-requests");
    }

    public void showAdminUsers() {
        select("admin-users");
    }

    public void showAdminRooms() {
        select("admin-rooms");
    }

    public void showAdminBookings() {
        select("admin-bookings");
    }

    private void register(String key, MaSalleView view) {
        views.put(key, view);
        content.getChildren().add(view.getNode());
        view.getNode().setVisible(false);
        view.getNode().setManaged(false);
    }

    private void select(String key) {
        MaSalleView view = views.get(key);
        if (view == null) {
            return;
        }
        for (Map.Entry<String, MaSalleView> entry : views.entrySet()) {
            boolean active = entry.getKey().equals(key);
            entry.getValue().getNode().setVisible(active);
            entry.getValue().getNode().setManaged(active);
        }
        ToggleButton button = navButtons.get(key);
        if (button != null) {
            button.setSelected(true);
        }
        titleLabel.setText(view.title());
        subtitleLabel.setText(view.subtitle());
        view.refresh();
    }

    private VBox buildSidebar() {
        Label brand = new Label("MaSalle");
        brand.getStyleClass().add("brand-name");
        Label tagline = new Label("Reservation de salles\narchitecture SOA");
        tagline.getStyleClass().add("brand-tagline");
        VBox brandText = new VBox(2, brand, tagline);
        HBox brandBox = new HBox(brandText);
        brandBox.setAlignment(Pos.CENTER_LEFT);
        brandBox.getStyleClass().add("brand-box");

        VBox sidebar = new VBox(10);
        sidebar.getStyleClass().add("sidebar");
        sidebar.setPrefWidth(260);
        sidebar.setMinWidth(240);
        sidebar.getChildren().add(brandBox);

        if (currentUser != null) {
            sidebar.getChildren().add(buildUserBox());
        }

        Label menuLabel = new Label(sectionLabel());
        menuLabel.getStyleClass().add("sidebar-section");
        sidebar.getChildren().add(menuLabel);
        sidebar.getChildren().addAll(buildNavButtons());

        Region spacer = new Region();
        VBox.setVgrow(spacer, Priority.ALWAYS);
        sidebar.getChildren().add(spacer);

        Label protocolLabel = new Label("PROTOCOLES");
        protocolLabel.getStyleClass().add("sidebar-section");

        restPill.getStyleClass().addAll("status-pill", "pill-neutral");
        soapPill.getStyleClass().addAll("status-pill", "pill-neutral");
        rmiPill.getStyleClass().addAll("status-pill", "pill-neutral");
        restPill.setMaxWidth(Double.MAX_VALUE);
        soapPill.setMaxWidth(Double.MAX_VALUE);
        rmiPill.setMaxWidth(Double.MAX_VALUE);
        jmsPill.getStyleClass().addAll("status-pill", "pill-neutral");
        jmsPill.setMaxWidth(Double.MAX_VALUE);

        Label architecture = new Label("IHM JavaFX\n  -> REST / SOAP (commandes)\n  -> RMI reservation + notifications\n  -> JMS Artemis (room.notifications)\n  -> Chat prive JMS\n  -> Services metier\n  -> DAO JDBC\n  -> SQLite");
        architecture.getStyleClass().add("sidebar-note");

        sidebar.getChildren().addAll(protocolLabel, restPill, soapPill, rmiPill, jmsPill, architecture);
        return sidebar;
    }

    private VBox buildUserBox() {
        Label name = new Label(currentUser.getFullName());
        name.getStyleClass().add("user-name");
        name.setWrapText(true);
        Label role = new Label(currentUser.getRole() == null
                ? "Role inconnu" : currentUser.getRole().getLabel());
        role.getStyleClass().add("user-role");
        Label email = new Label(currentUser.getEmail());
        email.getStyleClass().add("user-role");
        email.setWrapText(true);

        VBox userBox = new VBox(2, name, role, email);
        userBox.getStyleClass().add("user-box");

        if (onLogout != null) {
            Button logout = new Button("Se deconnecter");
            logout.getStyleClass().add("logout-button");
            logout.setMaxWidth(Double.MAX_VALUE);
            logout.setOnAction(event -> onLogout.run());
            userBox.getChildren().add(logout);
            VBox.setMargin(logout, new javafx.geometry.Insets(8, 0, 0, 0));
        }
        return userBox;
    }

    private String sectionLabel() {
        if (currentUser == null) {
            return "NAVIGATION";
        }
        return switch (currentUser.getRole()) {
            case USER -> "MON ESPACE";
            case OWNER -> "ESPACE PROPRIETAIRE";
            case ADMIN -> "ADMINISTRATION";
        };
    }

    private java.util.List<ToggleButton> buildNavButtons() {
        if (currentUser == null) {
            return java.util.List.of(
                    navButton("Tableau de bord", "dashboard", this::showDashboard),
                    navButton("Salles", "rooms", this::showRooms),
                    navButton("Reservations", "bookings", this::showBookings));
        }
        return switch (currentUser.getRole()) {
            case OWNER -> java.util.List.of(
                    navButton("Tableau de bord", "dashboard", this::showDashboard),
                    navButton("Mes salles", "owner-rooms", this::showOwnerRooms),
                    navButton("Demandes recues", "owner-requests", this::showOwnerRequests),
                    navButton("Chat", "chat", this::showChat),
                    navButton("Notifications", "notifications", this::showNotifications));
            case ADMIN -> java.util.List.of(
                    navButton("Tableau de bord", "dashboard", this::showDashboard),
                    navButton("Utilisateurs", "admin-users", this::showAdminUsers),
                    navButton("Salles", "admin-rooms", this::showAdminRooms),
                    navButton("Reservations", "admin-bookings", this::showAdminBookings),
                    navButton("Chat", "chat", this::showChat),
                    navButton("Notifications", "notifications", this::showNotifications));
            case USER -> java.util.List.of(
                    navButton("Mon espace", "dashboard", this::showDashboard),
                    navButton("Mes reservations", "user-history", this::showUserHistory),
                    navButton("Chat", "chat", this::showChat),
                    navButton("Notifications", "notifications", this::showNotifications));
        };
    }

    private ToggleButton navButton(String text, String key, Runnable action) {
        ToggleButton button = new ToggleButton(text);
        button.getStyleClass().add("nav-button");
        button.setMaxWidth(Double.MAX_VALUE);
        button.setToggleGroup(navGroup);
        button.setOnAction(event -> {
            if (!button.isSelected()) {
                button.setSelected(true);
                return;
            }
            action.run();
        });
        navButtons.put(key, button);
        return button;
    }

    private BorderPane buildCenter() {
        titleLabel.getStyleClass().add("page-title");
        subtitleLabel.getStyleClass().add("page-subtitle");
        VBox titles = new VBox(3, titleLabel, subtitleLabel);

        Label refreshLabel = new Label("Tout actualiser");
        Button refresh = new Button("Actualiser");
        refresh.getStyleClass().add("secondary");
        refresh.setOnAction(event -> refreshAll());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox header = new HBox(16, titles, spacer, refreshLabel, refresh);
        header.setAlignment(Pos.CENTER_LEFT);
        header.getStyleClass().add("app-header");

        content.getStyleClass().add("content-area");

        BorderPane center = new BorderPane();
        center.setTop(header);
        center.setCenter(content);
        return center;
    }

    private HBox buildFooter() {
        footerLabel.getStyleClass().add("footer-text");
        footerLabel.setText("Pret - " + LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")));
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Label hint = new Label("JavaFX -> REST (Jersey) / SOAP (JAX-WS) + RMI -> SQLite");
        hint.getStyleClass().add("footer-text");
        HBox footer = new HBox(12, footerLabel, spacer, hint);
        footer.getStyleClass().add("footer-bar");
        footer.setAlignment(Pos.CENTER_LEFT);
        return footer;
    }

    public void checkConnections() {
        Fx.run(restClient::health,
                health -> {
                    boolean up = "UP".equalsIgnoreCase(health.getStatus());
                    setPill(restPill, "REST : " + (up ? "connecte" : "indisponible"), up);
                },
                error -> setPill(restPill, "REST : indisponible", false));

        Fx.run(soapClient::isUp,
                up -> setPill(soapPill, "SOAP : " + (up ? "connecte" : "indisponible"), up),
                error -> setPill(soapPill, "SOAP : indisponible", false));

        footerLabel.setText("Derniere actualisation - "
                + LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss")));
    }

    private void setPill(Label pill, String text, boolean up) {
        pill.setText(text);
        pill.getStyleClass().removeAll("pill-ok", "pill-down", "pill-neutral");
        pill.getStyleClass().add(up ? "pill-ok" : "pill-down");
    }

    /**
     * Met a jour l'indicateur RMI affiche dans la barre laterale.
     */
    public void setRmiStatus(boolean up, String endpoint) {
        rmiReservationUp = up;
        rmiNotificationsUp = up;
        updateRmiPill(endpoint);
    }

    /** Etat du service RMI de reservation (appels distants). */
    public void setRmiReservationStatus(boolean up, String endpoint) {
        rmiReservationUp = up;
        updateRmiPill(endpoint);
    }

    /** Etat du canal RMI de notifications (callbacks). */
    public void setRmiNotificationStatus(boolean up, String endpoint) {
        rmiNotificationsUp = up;
        updateRmiPill(endpoint);
    }

    private void updateRmiPill(String endpoint) {
        // RMI est disponible des qu'au moins un des deux services repond :
        // une callback 1102 occupee ne doit pas faire afficher tout RMI en panne.
        boolean up = rmiReservationUp || rmiNotificationsUp;
        setPill(rmiPill, "RMI : " + (up ? "connecte" : "indisponible"), up);
        String detail = (endpoint == null ? "" : endpoint)
                + " (reservation=" + (rmiReservationUp ? "OK" : "KO")
                + ", notifications=" + (rmiNotificationsUp ? "OK" : "KO") + ")";
        rmiPill.setTooltip(new Tooltip(detail));
    }

    /**
     * Met a jour l'indicateur JMS (broker Apache ActiveMQ Artemis).
     */
    public void setJmsStatus(boolean up, String detail) {
        setPill(jmsPill, "JMS : " + (up ? "connecte" : "indisponible"), up);
        jmsPill.setTooltip(new Tooltip(detail == null ? "" : detail));
        if (chatView != null) {
            chatView.setJmsStatus(up, detail);
        }
    }

    /**
     * Appele par le client RMI lorsqu'une notification arrive. On rafraichit
     * les donnees puis on affiche le message dans le pied de page.
     */
    public void onNotification(NotificationEvent event) {
        if (event == null) {
            return;
        }
        refreshAll();
        footerLabel.setText("Notification RMI - " + event.message());
    }
}
