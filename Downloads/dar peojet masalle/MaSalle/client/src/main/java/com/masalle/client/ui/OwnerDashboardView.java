package com.masalle.client.ui;

import com.masalle.client.api.RestClient;
import com.masalle.model.Booking;
import com.masalle.model.BookingStatus;
import com.masalle.model.Room;
import com.masalle.model.RoomStatus;
import com.masalle.dto.UserView;
import com.masalle.util.DateTimeUtil;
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
import javafx.scene.layout.VBox;

import java.util.List;

/**
 * Tableau de bord de l'espace OWNER : salles possedees, demandes a traiter et
 * reservations actives. Toutes les donnees sont filtrees cote serveur par
 * owner_id issu du token, jamais par un identifiant fourni par le client.
 */
public class OwnerDashboardView implements MaSalleView {
    private final RestClient restClient;
    private final UserView user;
    private final MainView mainView;

    private final VBox root = new VBox(16);
    private final StatCard roomsCard = new StatCard("Mes salles", "Salles dont vous etes proprietaire", "stat-blue");
    private final StatCard pendingCard = new StatCard("Demandes en attente", "A accepter ou refuser", "stat-orange");
    private final StatCard activeCard = new StatCard("Reservations actives", "Acceptees ou confirmees", "stat-green");
    private final StatCard unreadCard = new StatCard("Notifications", "Non lues", "stat-purple");
    private final TableView<Booking> requestsTable = new TableView<>();
    private final ObservableList<Booking> requests = FXCollections.observableArrayList();
    private final Label errorLabel = new Label();

    public OwnerDashboardView(RestClient restClient, UserView user, MainView mainView) {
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
        Label text = new Label("Gerez vos salles, traitez les demandes de reservation de vos clients "
                + "et suivez les creneaux actifs dans un espace unique.");
        text.getStyleClass().add("hero-text");
        text.setWrapText(true);

        Button roomsButton = new Button("Gerer mes salles");
        roomsButton.getStyleClass().add("primary");
        roomsButton.setOnAction(event -> mainView.showOwnerRooms());

        Button requestsButton = new Button("Demandes recues");
        requestsButton.getStyleClass().add("secondary");
        requestsButton.setOnAction(event -> mainView.showOwnerRequests());

        Button notificationsButton = new Button("Notifications");
        notificationsButton.getStyleClass().add("secondary");
        notificationsButton.setOnAction(event -> mainView.showNotifications());

        HBox actions = new HBox(10, roomsButton, requestsButton, notificationsButton);
        actions.setAlignment(Pos.CENTER_LEFT);
        hero.getChildren().addAll(title, text, actions);

        HBox stats = new HBox(14, roomsCard.getNode(), pendingCard.getNode(),
                activeCard.getNode(), unreadCard.getNode());
        for (Node node : stats.getChildren()) {
            HBox.setHgrow(node, Priority.ALWAYS);
        }

        Label tableTitle = new Label("Demandes en attente");
        tableTitle.getStyleClass().add("card-heading");
        buildTable();

        VBox tableCard = new VBox(10, tableTitle, requestsTable);
        VBox.setVgrow(tableCard, Priority.ALWAYS);
        VBox.setVgrow(requestsTable, Priority.ALWAYS);
        tableCard.getStyleClass().add("card-table");

        errorLabel.getStyleClass().add("error-label");
        errorLabel.setWrapText(true);
        UiUtils.setVisibleManaged(errorLabel, false);

        root.getChildren().addAll(hero, stats, tableCard, errorLabel);
    }

    private void buildTable() {
        TableColumn<Booking, Long> idCol = new TableColumn<>("ID");
        idCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getId()));
        idCol.setPrefWidth(55);

        TableColumn<Booking, String> roomCol = new TableColumn<>("Salle");
        roomCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getRoomName()));
        roomCol.setPrefWidth(150);

        TableColumn<Booking, String> requesterCol = new TableColumn<>("Demandeur");
        requesterCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(
                cell.getValue().getRequesterName()));
        requesterCol.setPrefWidth(150);

        TableColumn<Booking, String> titleCol = new TableColumn<>("Titre");
        titleCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getTitle()));
        titleCol.setPrefWidth(210);

        TableColumn<Booking, String> startCol = new TableColumn<>("Debut");
        startCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(
                DateTimeUtil.display(cell.getValue().getStartDateTime())));
        startCol.setPrefWidth(140);

        TableColumn<Booking, BookingStatus> statusCol = new TableColumn<>("Statut");
        statusCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getStatus()));
        statusCol.setCellFactory(column -> new TableCell<>() {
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
        });
        statusCol.setPrefWidth(115);

        requestsTable.getColumns().addAll(idCol, roomCol, requesterCol, titleCol, startCol, statusCol);
        requestsTable.setItems(requests);
        requestsTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        requestsTable.setPlaceholder(new Label("Aucune demande en attente."));
        requestsTable.getStyleClass().add("data-table");
    }

    @Override
    public void refresh() {
        UiUtils.setVisibleManaged(errorLabel, false);
        Fx.run(() -> new OwnerData(restClient.getOwnerRooms(), restClient.getOwnerRequests(),
                        restClient.getOwnerBookings(), restClient.getUnreadCount()),
                this::apply, this::fail);
    }

    private void apply(OwnerData data) {
        roomsCard.setValue(data.rooms().size());
        pendingCard.setValue(data.requests().size());
        long active = data.bookings().stream()
                .filter(b -> b.getStatus() == BookingStatus.ACCEPTED
                        || b.getStatus() == BookingStatus.CONFIRMED)
                .count();
        activeCard.setValue(active);
        unreadCard.setValue(data.unread());
        requests.setAll(data.requests());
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
        return "Espace proprietaire";
    }

    @Override
    public String subtitle() {
        return "Vos salles, les demandes recues et les reservations actives";
    }

    private record OwnerData(List<Room> rooms, List<Booking> requests,
                             List<Booking> bookings, long unread) {
    }
}
