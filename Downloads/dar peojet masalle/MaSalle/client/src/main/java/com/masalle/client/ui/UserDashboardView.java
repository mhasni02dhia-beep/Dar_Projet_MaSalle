package com.masalle.client.ui;

import com.masalle.client.api.RestClient;
import com.masalle.model.Booking;
import com.masalle.model.BookingStatus;
import com.masalle.model.Room;
import com.masalle.model.RoomStatus;
import com.masalle.model.RoomType;
import com.masalle.dto.UserView;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import java.util.List;

/**
 * Tableau de bord de l'espace USER : indicateurs personnels, acces rapide aux
 * demandes et catalogue des salles disponibles.
 */
public class UserDashboardView implements MaSalleView {
    private final RestClient restClient;
    private final UserView user;
    private final MainView mainView;

    private final VBox root = new VBox(16);
    private final StatCard pendingCard = new StatCard("Demandes en attente", "En cours de traitement", "stat-orange");
    private final StatCard activeCard = new StatCard("Reservations actives", "Acceptees ou confirmees", "stat-green");
    private final StatCard historyCard = new StatCard("Historique", "Toutes vos demandes", "stat-blue");
    private final StatCard unreadCard = new StatCard("Notifications", "Non lues", "stat-purple");
    private final TableView<Room> roomTable = new TableView<>();
    private final ObservableList<Room> rooms = FXCollections.observableArrayList();
    private final Label errorLabel = new Label();

    public UserDashboardView(RestClient restClient, UserView user, MainView mainView) {
        this.restClient = restClient;
        this.user = user;
        this.mainView = mainView;
        build();
    }

    private void build() {
        root.getStyleClass().add("view");

        VBox hero = new VBox(8);
        hero.getStyleClass().add("hero-card");
        Label title = new Label("Bonjour, " + user.getFullName());
        title.getStyleClass().add("hero-title");
        Label text = new Label("Demandez une salle, suivez l'acceptation par le proprietaire "
                + "et retrouvez tout votre historique dans un espace unique.");
        text.getStyleClass().add("hero-text");
        text.setWrapText(true);

        Button requestButton = new Button("Nouvelle demande de reservation");
        requestButton.getStyleClass().add("primary");
        requestButton.setOnAction(event -> openRequestForm());

        Button rmiRequestButton = new Button("Nouvelle demande (RMI)");
        rmiRequestButton.getStyleClass().add("secondary");
        rmiRequestButton.setOnAction(event -> openRequestFormRmi());

        Button historyButton = new Button("Mes reservations");
        historyButton.getStyleClass().add("secondary");
        historyButton.setOnAction(event -> mainView.showUserHistory());

        Button notificationsButton = new Button("Notifications");
        notificationsButton.getStyleClass().add("secondary");
        notificationsButton.setOnAction(event -> mainView.showNotifications());

        HBox actions = new HBox(10, requestButton, rmiRequestButton, historyButton, notificationsButton);
        actions.setAlignment(Pos.CENTER_LEFT);
        hero.getChildren().addAll(title, text, actions);

        HBox stats = new HBox(14, pendingCard.getNode(), activeCard.getNode(),
                historyCard.getNode(), unreadCard.getNode());
        for (Node node : stats.getChildren()) {
            HBox.setHgrow(node, Priority.ALWAYS);
        }

        Label tableTitle = new Label("Salles disponibles");
        tableTitle.getStyleClass().add("card-heading");
        buildTable();

        VBox tableCard = new VBox(10, tableTitle, roomTable);
        VBox.setVgrow(tableCard, Priority.ALWAYS);
        VBox.setVgrow(roomTable, Priority.ALWAYS);
        tableCard.getStyleClass().add("card-table");

        errorLabel.getStyleClass().add("error-label");
        errorLabel.setWrapText(true);
        UiUtils.setVisibleManaged(errorLabel, false);

        root.getChildren().addAll(hero, stats, tableCard, errorLabel);
    }

    private void buildTable() {
        TableColumn<Room, String> nameCol = new TableColumn<>("Salle");
        nameCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getName()));
        nameCol.setPrefWidth(180);

        TableColumn<Room, RoomType> typeCol = new TableColumn<>("Type");
        typeCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getRoomType()));
        typeCol.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(RoomType type, boolean empty) {
                super.updateItem(type, empty);
                setText(empty || type == null ? null : type.getLabel());
            }
        });
        typeCol.setPrefWidth(150);

        TableColumn<Room, String> locationCol = new TableColumn<>("Localisation");
        locationCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getLocation()));
        locationCol.setPrefWidth(230);

        TableColumn<Room, Integer> capacityCol = new TableColumn<>("Capacite");
        capacityCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getCapacity()));
        capacityCol.setPrefWidth(90);

        TableColumn<Room, RoomStatus> statusCol = new TableColumn<>("Statut");
        statusCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getStatus()));
        statusCol.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(RoomStatus status, boolean empty) {
                super.updateItem(status, empty);
                if (empty || status == null) {
                    setText(null);
                    setGraphic(null);
                } else {
                    setText(null);
                    setGraphic(UiUtils.badge(status.getLabel(),
                            status == RoomStatus.AVAILABLE ? "badge-ok" : "badge-warn"));
                }
            }
        });
        statusCol.setPrefWidth(120);

        roomTable.getColumns().addAll(nameCol, typeCol, locationCol, capacityCol, statusCol);
        roomTable.setItems(rooms);
        roomTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        roomTable.setPlaceholder(new Label("Aucune salle pour le moment."));
        roomTable.getStyleClass().add("data-table");
    }

    @Override
    public void refresh() {
        UiUtils.setVisibleManaged(errorLabel, false);
        Fx.run(() -> new DashboardData(restClient.getMyBookings(), restClient.getRooms(),
                        restClient.getUnreadCount()),
                data -> {
                    rooms.setAll(data.rooms().stream().filter(Room::canBeBooked).toList());
                    long pending = count(data.bookings(), BookingStatus.PENDING);
                    long active = count(data.bookings(), BookingStatus.ACCEPTED)
                            + count(data.bookings(), BookingStatus.CONFIRMED);
                    pendingCard.setValue(pending);
                    activeCard.setValue(active);
                    historyCard.setValue(data.bookings().size());
                    unreadCard.setValue(data.unread());
                },
                this::fail);
    }

    private long count(List<Booking> bookings, BookingStatus status) {
        return bookings.stream().filter(b -> b.getStatus() == status).count();
    }

    private void openRequestForm() {
        List<Room> bookable = rooms.stream().filter(Room::canBeBooked).toList();
        if (bookable.isEmpty()) {
            UiUtils.warning("Aucune salle disponible",
                    "Aucune salle n'est actuellement ouverte aux demandes.");
            return;
        }
        Window owner = root.getScene() == null ? null : root.getScene().getWindow();
        BookingFormDialog dialog = new BookingFormDialog(owner, bookable, mainView.getSoapClient(), true);
        dialog.showAndWait().ifPresent(result -> Fx.run(
                () -> restClient.requestBooking(result.request()),
                created -> {
                    UiUtils.info("Demande envoyee",
                            "Demande #" + created.getId() + " pour " + created.getRoomName()
                                    + ".\nStatut : " + created.getStatus()
                                    + "\nLe proprietaire de la salle va la traiter.");
                    mainView.refreshAll();
                },
                this::fail));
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
        return "Mon espace";
    }

    @Override
    public String subtitle() {
        return "Demandes de reservation, suivi et notifications";
    }

    private record DashboardData(List<Booking> bookings, List<Room> rooms, long unread) {
    }


    /** Soumet une demande PENDING via le service RMI distant (memes regles metier). */
    private void openRequestFormRmi() {
        com.masalle.client.rmi.RmiReservationClient rmi = mainView.getRmiReservationClient();
        if (rmi == null || !rmi.isConnected()) {
            UiUtils.warning("RMI indisponible",
                    "Le service RMI de reservation n'est pas connecte. Verifiez le serveur.");
            return;
        }
        java.util.List<Room> bookable = rooms.stream().filter(Room::canBeBooked).toList();
        if (bookable.isEmpty()) {
            UiUtils.warning("Aucune salle disponible",
                    "Aucune salle n'est actuellement ouverte aux demandes.");
            return;
        }
        Window owner = root.getScene() == null ? null : root.getScene().getWindow();
        BookingFormDialog dialog = new BookingFormDialog(owner, bookable, mainView.getSoapClient(), true);
        dialog.showAndWait().ifPresent(result -> {
            String token = restClient.getToken();
            Fx.run(() -> rmi.bookRoom(token, result.request()),
                    created -> {
                        UiUtils.info("Demande envoyee via RMI",
                                "Demande #" + created.getId() + " pour " + created.getRoomName()
                                        + ".\nStatut : " + created.getStatus()
                                        + "\nLe proprietaire de la salle va la traiter.");
                        mainView.refreshAll();
                    },
                    this::fail);
        });
    }
}