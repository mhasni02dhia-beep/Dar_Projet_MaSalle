package com.masalle.client.ui;

import com.masalle.client.api.RestClient;
import com.masalle.client.api.SoapClient;
import com.masalle.config.AppConfig;
import com.masalle.model.Booking;
import com.masalle.model.BookingStatus;
import com.masalle.model.Room;
import com.masalle.model.RoomStatus;
import com.masalle.util.DateTimeUtil;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Tableau de bord : indicateurs, etat des deux protocoles, acces rapides et
 * dernieres reservations. Toutes les donnees viennent de l'API REST reelle.
 */
public class DashboardView implements MaSalleView {
    private final RestClient restClient;
    private final SoapClient soapClient;
    private final MainView mainView;

    private final VBox root = new VBox(18);
    private final Label roomsValue = new Label("-");
    private final Label confirmedValue = new Label("-");
    private final Label cancelledValue = new Label("-");
    private final Label upcomingValue = new Label("-");
    private final Label roomsHint = new Label();
    private final Label confirmedHint = new Label();
    private final Label cancelledHint = new Label();
    private final Label upcomingHint = new Label();
    private final Label restState = new Label("Verification...");
    private final Label soapState = new Label("Verification...");
    private final Label databaseState = new Label("Verification...");
    private final Label errorLabel = new Label();
    private final TableView<Booking> recentTable = new TableView<>();

    public DashboardView(RestClient restClient, SoapClient soapClient, MainView mainView) {
        this.restClient = restClient;
        this.soapClient = soapClient;
        this.mainView = mainView;
        build();
    }

    private void build() {
        root.getStyleClass().add("view");

        Label heroTitle = new Label("Bienvenue dans MaSalle");
        heroTitle.getStyleClass().add("hero-title");
        Label heroText = new Label("Gerez les salles, verifiez les disponibilites et creez des reservations "
                + "via REST ou SOAP. Les deux canaux partagent la meme base SQLite.");
        heroText.getStyleClass().add("hero-text");
        heroText.setWrapText(true);
        Button goRooms = new Button("Gerer les salles");
        goRooms.getStyleClass().add("primary");
        goRooms.setOnAction(event -> mainView.showRooms());
        Button goBookings = new Button("Voir les reservations");
        goBookings.getStyleClass().add("secondary");
        goBookings.setOnAction(event -> mainView.showBookings());
        HBox heroActions = new HBox(10, goRooms, goBookings);
        VBox heroTexts = new VBox(6, heroTitle, heroText, heroActions);
        HBox hero = new HBox(heroTexts);
        hero.getStyleClass().add("hero-card");
        HBox.setHgrow(heroTexts, Priority.ALWAYS);

        GridPane stats = new GridPane();
        stats.setHgap(14);
        stats.setVgap(14);
        stats.add(statCard("Salles", roomsValue, roomsHint, "stat-blue"), 0, 0);
        stats.add(statCard("Reservations confirmees", confirmedValue, confirmedHint, "stat-green"), 1, 0);
        stats.add(statCard("Reservations annulees", cancelledValue, cancelledHint, "stat-orange"), 2, 0);
        stats.add(statCard("A venir", upcomingValue, upcomingHint, "stat-purple"), 3, 0);
        for (int i = 0; i < 4; i++) {
            javafx.scene.layout.ColumnConstraints cc = new javafx.scene.layout.ColumnConstraints();
            cc.setPercentWidth(25);
            cc.setHgrow(Priority.ALWAYS);
            stats.getColumnConstraints().add(cc);
        }

        VBox protocols = protocolCard();
        VBox quick = quickCard();
        HBox middle = new HBox(14, protocols, quick);
        HBox.setHgrow(protocols, Priority.ALWAYS);
        HBox.setHgrow(quick, Priority.ALWAYS);
        protocols.setMaxWidth(Double.MAX_VALUE);
        quick.setMaxWidth(Double.MAX_VALUE);

        VBox recent = recentCard();

        errorLabel.getStyleClass().add("error-label");
        errorLabel.setWrapText(true);
        UiUtils.setVisibleManaged(errorLabel, false);

        root.getChildren().addAll(hero, stats, middle, recent, errorLabel);

        ScrollPane scroll = new ScrollPane(root);
        scroll.setFitToWidth(true);
        scroll.getStyleClass().add("view-scroll");
        // Le noeud expose a MainView est le ScrollPane, pas la VBox.
        node = scroll;
    }

    private Node node;

    private VBox statCard(String title, Label value, Label hint, String accent) {
        Label titleLabel = new Label(title);
        titleLabel.getStyleClass().add("stat-title");
        value.getStyleClass().add("stat-value");
        hint.getStyleClass().add("stat-hint");
        VBox card = new VBox(4, titleLabel, value, hint);
        card.getStyleClass().addAll("stat-card", accent);
        return card;
    }

    private VBox protocolCard() {
        Label title = new Label("Etat des services");
        title.getStyleClass().add("card-heading");

        restState.getStyleClass().add("protocol-value");
        soapState.getStyleClass().add("protocol-value");
        databaseState.getStyleClass().add("protocol-value");

        VBox rest = protocolRow("REST", AppConfig.restBaseUri(), restState);
        VBox soap = protocolRow("SOAP", AppConfig.soapUrl(), soapState);
        VBox db = protocolRow("SQLite", AppConfig.databasePath().toString(), databaseState);

        Label wsdl = new Label("WSDL : " + AppConfig.soapWsdlUrl());
        wsdl.getStyleClass().add("muted");
        wsdl.setWrapText(true);

        VBox card = new VBox(12, title, rest, soap, db, wsdl);
        card.getStyleClass().add("card");
        return card;
    }

    private VBox protocolRow(String name, String endpoint, Label state) {
        Label nameLabel = new Label(name);
        nameLabel.getStyleClass().add("protocol-name");
        Label endpointLabel = new Label(endpoint);
        endpointLabel.getStyleClass().add("muted");
        endpointLabel.setWrapText(true);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox line = new HBox(10, nameLabel, endpointLabel, spacer, state);
        line.setAlignment(Pos.CENTER_LEFT);
        return new VBox(line);
    }

    private VBox quickCard() {
        Label title = new Label("Actions rapides");
        title.getStyleClass().add("card-heading");

        Button addRoom = new Button("Ajouter une salle");
        addRoom.getStyleClass().add("quick-button");
        addRoom.setMaxWidth(Double.MAX_VALUE);
        addRoom.setOnAction(event -> mainView.showRooms());

        Button newBooking = new Button("Creer une reservation");
        newBooking.getStyleClass().add("quick-button");
        newBooking.setMaxWidth(Double.MAX_VALUE);
        newBooking.setOnAction(event -> mainView.showBookings());

        Button refresh = new Button("Actualiser le tableau de bord");
        refresh.getStyleClass().add("quick-button");
        refresh.setMaxWidth(Double.MAX_VALUE);
        refresh.setOnAction(event -> mainView.refreshAll());

        Label note = new Label("La creation d'une reservation peut passer par REST ou par SOAP. "
                + "La verification de disponibilite utilise SOAP.");
        note.getStyleClass().add("muted");
        note.setWrapText(true);

        VBox card = new VBox(10, title, addRoom, newBooking, refresh, note);
        card.getStyleClass().add("card");
        return card;
    }

    private VBox recentCard() {
        Label title = new Label("Dernieres reservations");
        title.getStyleClass().add("card-heading");

        TableColumn<Booking, Long> idCol = new TableColumn<>("Ndeg");
        idCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getId()));
        idCol.setPrefWidth(60);

        TableColumn<Booking, String> roomCol = new TableColumn<>("Salle");
        roomCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getRoomName()));
        roomCol.setPrefWidth(150);

        TableColumn<Booking, String> titleCol = new TableColumn<>("Titre");
        titleCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getTitle()));
        titleCol.setPrefWidth(260);

        TableColumn<Booking, String> startCol = new TableColumn<>("Debut");
        startCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(
                DateTimeUtil.display(cell.getValue().getStartDateTime())));
        startCol.setPrefWidth(150);

        TableColumn<Booking, BookingStatus> statusCol = new TableColumn<>("Statut");
        statusCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getStatus()));
        statusCol.setCellFactory(column -> bookingStatusCell());
        statusCol.setPrefWidth(120);

        recentTable.getColumns().addAll(idCol, roomCol, titleCol, startCol, statusCol);
        recentTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        recentTable.setPrefHeight(240);
        recentTable.setPlaceholder(new Label("Aucune reservation pour le moment."));
        recentTable.getStyleClass().add("data-table");

        VBox card = new VBox(10, title, recentTable);
        card.getStyleClass().add("card");
        return card;
    }

    private TableCell<Booking, BookingStatus> bookingStatusCell() {
        return new TableCell<>() {
            @Override
            protected void updateItem(BookingStatus status, boolean empty) {
                super.updateItem(status, empty);
                if (empty || status == null) {
                    setText(null);
                    setGraphic(null);
                } else {
                    setText(null);
                    setGraphic(UiUtils.badge(status.getLabel(), UiUtils.bookingStatusStyle(status)));
                }
            }
        };
    }

    @Override
    public Node getNode() {
        return node;
    }

    @Override
    public String title() {
        return "Tableau de bord";
    }

    @Override
    public String subtitle() {
        return "Vue d'ensemble des salles, des reservations et des services SOA";
    }

    @Override
    public void refresh() {
        UiUtils.setVisibleManaged(errorLabel, false);
        Fx.run(() -> new Snapshot(restClient.getRooms(), restClient.getBookings(),
                        restClient.health(), soapClient.isUp()),
                this::apply, this::fail);
    }

    private void apply(Snapshot snapshot) {
        List<Room> rooms = snapshot.rooms();
        List<Booking> bookings = snapshot.bookings();
        LocalDateTime now = LocalDateTime.now().withNano(0);

        long availableRooms = rooms.stream().filter(room -> room.getStatus() == RoomStatus.AVAILABLE).count();
        long confirmed = bookings.stream().filter(b -> b.getStatus() == BookingStatus.CONFIRMED).count();
        long cancelled = bookings.stream().filter(b -> b.getStatus() == BookingStatus.CANCELLED).count();
        long upcoming = bookings.stream()
                .filter(b -> b.getStatus() == BookingStatus.CONFIRMED)
                .filter(b -> {
                    try {
                        return LocalDateTime.parse(b.getEndDateTime()).isAfter(now);
                    } catch (RuntimeException ex) {
                        return false;
                    }
                })
                .count();

        roomsValue.setText(String.valueOf(rooms.size()));
        roomsHint.setText(availableRooms + " disponible(s) / " + rooms.size());
        confirmedValue.setText(String.valueOf(confirmed));
        confirmedHint.setText("reservations actives");
        cancelledValue.setText(String.valueOf(cancelled));
        cancelledHint.setText("historique conserve");
        upcomingValue.setText(String.valueOf(upcoming));
        upcomingHint.setText("creneaux a venir");

        boolean restUp = "UP".equalsIgnoreCase(snapshot.health().getStatus());
        setProtocol(restState, restUp ? "Connecte" : "Indisponible", restUp);
        setProtocol(soapState, snapshot.soapUp() ? "Connecte" : "Indisponible", snapshot.soapUp());
        boolean dbUp = snapshot.health().getDatabase() != null
                && snapshot.health().getDatabase().toLowerCase().contains("ok");
        setProtocol(databaseState, dbUp ? "Operationnelle" : "A verifier", dbUp);

        recentTable.getItems().setAll(bookings.stream().limit(8).toList());
    }

    private void setProtocol(Label label, String text, boolean ok) {
        label.setText(text);
        label.getStyleClass().removeAll("protocol-ok", "protocol-down");
        label.getStyleClass().add(ok ? "protocol-ok" : "protocol-down");
    }

    private void fail(Throwable throwable) {
        roomsValue.setText("-");
        confirmedValue.setText("-");
        cancelledValue.setText("-");
        upcomingValue.setText("-");
        setProtocol(restState, "Indisponible", false);
        setProtocol(soapState, "Indisponible", false);
        setProtocol(databaseState, "Inconnue", false);
        recentTable.getItems().clear();
        errorLabel.setText("Impossible de joindre les services MaSalle. Lancez le serveur "
                + "(scripts\\start-server.bat) puis actualisez. Detail : " + messageOf(throwable));
        UiUtils.setVisibleManaged(errorLabel, true);
    }

    private String messageOf(Throwable throwable) {
        Throwable root = throwable;
        while (root.getCause() != null) {
            root = root.getCause();
        }
        return root.getMessage() == null ? root.getClass().getSimpleName() : root.getMessage();
    }

    private record Snapshot(List<Room> rooms, List<Booking> bookings,
                            com.masalle.dto.HealthResponse health, boolean soapUp) {
    }
}
