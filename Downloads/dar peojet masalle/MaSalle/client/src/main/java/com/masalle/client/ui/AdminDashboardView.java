package com.masalle.client.ui;

import com.masalle.client.api.RestClient;
import com.masalle.dto.StatsResponse;
import com.masalle.dto.UserView;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * Tableau de bord de l'espace ADMIN : statistiques globales sur les comptes,
 * les salles, les demandes et les reservations. Les chiffres proviennent de
 * GET /api/admin/stats, calcule cote serveur a partir de SQLite.
 */
public class AdminDashboardView implements MaSalleView {
    private final RestClient restClient;
    private final UserView user;
    private final MainView mainView;

    private final VBox root = new VBox(16);
    private final StatCard usersCard = new StatCard("Utilisateurs", "Tous les comptes", "stat-blue");
    private final StatCard ownersCard = new StatCard("Proprietaires", "Comptes OWNER", "stat-green");
    private final StatCard roomsCard = new StatCard("Salles", "Salles disponibles", "stat-purple");
    private final StatCard pendingCard = new StatCard("Demandes en attente", "A traiter par les proprietaires", "stat-orange");
    private final StatCard acceptedCard = new StatCard("Acceptees", "En attente de creneau", "stat-green");
    private final StatCard confirmedCard = new StatCard("Confirmees", "Reservations actives", "stat-blue");
    private final StatCard refusedCard = new StatCard("Refusees", "Historique conserve", "stat-orange");
    private final StatCard cancelledCard = new StatCard("Annulees", "Historique conserve", "stat-purple");
    private final Label errorLabel = new Label();

    public AdminDashboardView(RestClient restClient, UserView user, MainView mainView) {
        this.restClient = restClient;
        this.user = user;
        this.mainView = mainView;
        build();
    }

    private void build() {
        root.getStyleClass().add("view");

        VBox hero = new VBox(8);
        hero.getStyleClass().add("hero-card");
        Label title = new Label("Administration - " + user.getFullName());
        title.getStyleClass().add("hero-title");
        Label text = new Label("Pilotez les comptes, les salles et les reservations. "
                + "Les operations sensibles sont reservees au role ADMIN et verifiees cote serveur.");
        text.getStyleClass().add("hero-text");
        text.setWrapText(true);

        Button usersButton = new Button("Gerer les utilisateurs");
        usersButton.getStyleClass().add("primary");
        usersButton.setOnAction(event -> mainView.showAdminUsers());

        Button roomsButton = new Button("Gerer les salles");
        roomsButton.getStyleClass().add("secondary");
        roomsButton.setOnAction(event -> mainView.showAdminRooms());

        Button bookingsButton = new Button("Gerer les reservations");
        bookingsButton.getStyleClass().add("secondary");
        bookingsButton.setOnAction(event -> mainView.showAdminBookings());

        Button notificationsButton = new Button("Notifications");
        notificationsButton.getStyleClass().add("secondary");
        notificationsButton.setOnAction(event -> mainView.showNotifications());

        HBox actions = new HBox(10, usersButton, roomsButton, bookingsButton, notificationsButton);
        actions.setAlignment(Pos.CENTER_LEFT);
        hero.getChildren().addAll(title, text, actions);

        GridPane stats = new GridPane();
        stats.setHgap(14);
        stats.setVgap(14);
        stats.add(usersCard.getNode(), 0, 0);
        stats.add(ownersCard.getNode(), 1, 0);
        stats.add(roomsCard.getNode(), 2, 0);
        stats.add(pendingCard.getNode(), 3, 0);
        stats.add(acceptedCard.getNode(), 0, 1);
        stats.add(confirmedCard.getNode(), 1, 1);
        stats.add(refusedCard.getNode(), 2, 1);
        stats.add(cancelledCard.getNode(), 3, 1);
        for (int i = 0; i < 4; i++) {
            ColumnConstraints cc = new ColumnConstraints();
            cc.setPercentWidth(25);
            cc.setHgrow(Priority.ALWAYS);
            stats.getColumnConstraints().add(cc);
        }

        Label note = new Label("La creation des comptes, l'activation/desactivation et la suppression "
                + "sont tracees dans les notifications du compte concerne.");
        note.getStyleClass().add("muted");
        note.setWrapText(true);

        errorLabel.getStyleClass().add("error-label");
        errorLabel.setWrapText(true);
        UiUtils.setVisibleManaged(errorLabel, false);

        root.getChildren().addAll(hero, stats, note, errorLabel);
    }

    @Override
    public void refresh() {
        UiUtils.setVisibleManaged(errorLabel, false);
        Fx.run(restClient::getStats, this::apply, this::fail);
    }

    private void apply(StatsResponse stats) {
        usersCard.setValue(stats.getTotalUsers());
        ownersCard.setValue(stats.getOwners());
        roomsCard.setValue(stats.getTotalRooms());
        pendingCard.setValue(stats.getPendingRequests());
        acceptedCard.setValue(stats.getAcceptedBookings());
        confirmedCard.setValue(stats.getConfirmedBookings());
        refusedCard.setValue(stats.getRefusedBookings());
        cancelledCard.setValue(stats.getCancelledBookings());
    }

    private void fail(Throwable throwable) {
        errorLabel.setText("Operation impossible : " + LoginView.message(throwable));
        UiUtils.setVisibleManaged(errorLabel, true);
        UiUtils.error(throwable);
    }

    @Override
    public Node getNode() {
        return root;
    }

    @Override
    public String title() {
        return "Administration";
    }

    @Override
    public String subtitle() {
        return "Vue globale des comptes, des salles et des reservations";
    }
}
