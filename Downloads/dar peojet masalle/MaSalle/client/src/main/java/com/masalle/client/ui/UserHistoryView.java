package com.masalle.client.ui;

import com.masalle.client.api.RestClient;
import com.masalle.model.Booking;
import com.masalle.model.BookingStatus;
import com.masalle.dto.UserView;
import com.masalle.util.DateTimeUtil;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import java.util.List;
import java.util.Locale;

/**
 * Historique personnel : toutes les demandes de l'utilisateur connecte, avec
 * leur statut et la possibilite d'annuler une demande encore active.
 */
public class UserHistoryView implements MaSalleView {
    private static final String ALL = "Tous les statuts";

    private final RestClient restClient;
    private final UserView user;
    private final MainView mainView;

    private final VBox root = new VBox(14);
    private final TableView<Booking> table = new TableView<>();
    private final ObservableList<Booking> bookings = FXCollections.observableArrayList();
    private final FilteredList<Booking> filtered = new FilteredList<>(bookings, booking -> true);
    private final ComboBox<BookingStatus> statusFilter = new ComboBox<>();
    private final TextField filterField = new TextField();
    private final Label countLabel = new Label();
    private final Label errorLabel = new Label();
    private final Button cancelButton = new Button("Annuler la demande");

    public UserHistoryView(RestClient restClient, UserView user, MainView mainView) {
        this.restClient = restClient;
        this.user = user;
        this.mainView = mainView;
        build();
    }

    private void build() {
        root.getStyleClass().add("view");

        Label intro = new Label("Vos demandes sont conservees dans SQLite. Une demande en attente "
                + "peut etre annulee ; une demande refusee ou deja annulee reste dans l'historique.");
        intro.getStyleClass().add("view-intro");
        intro.setWrapText(true);

        Button newButton = new Button("Nouvelle demande");
        newButton.getStyleClass().add("primary");
        newButton.setOnAction(event -> openRequestForm());

        cancelButton.getStyleClass().add("danger");
        cancelButton.setOnAction(event -> cancelSelected());
        cancelButton.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull());

        Button refreshButton = new Button("Rafraichir");
        refreshButton.getStyleClass().add("secondary");
        refreshButton.setOnAction(event -> refresh());

        statusFilter.getItems().add(null);
        statusFilter.getItems().addAll(BookingStatus.values());
        statusFilter.setValue(null);
        statusFilter.setPromptText(ALL);
        statusFilter.setOnAction(event -> applyFilter(filterField.getText()));

        filterField.setPromptText("Filtrer par salle, titre...");
        filterField.setPrefWidth(230);
        filterField.textProperty().addListener((observable, oldValue, newValue) -> applyFilter(newValue));

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        countLabel.getStyleClass().add("muted");

        HBox toolbar = new HBox(10, newButton, cancelButton, refreshButton,
                spacer, filterField, statusFilter, countLabel);
        toolbar.setAlignment(Pos.CENTER_LEFT);
        toolbar.getStyleClass().add("toolbar");

        buildTable();

        errorLabel.getStyleClass().add("error-label");
        errorLabel.setWrapText(true);
        UiUtils.setVisibleManaged(errorLabel, false);

        VBox card = new VBox(0, table);
        card.getStyleClass().add("card-table");
        VBox.setVgrow(card, Priority.ALWAYS);
        VBox.setVgrow(table, Priority.ALWAYS);

        root.getChildren().addAll(intro, toolbar, card, errorLabel);
        VBox.setVgrow(root, Priority.ALWAYS);
    }

    private void buildTable() {
        TableColumn<Booking, Long> idCol = new TableColumn<>("ID");
        idCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getId()));
        idCol.setPrefWidth(55);

        TableColumn<Booking, String> roomCol = new TableColumn<>("Salle");
        roomCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getRoomName()));
        roomCol.setPrefWidth(150);

        TableColumn<Booking, String> titleCol = new TableColumn<>("Titre");
        titleCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getTitle()));
        titleCol.setPrefWidth(230);

        TableColumn<Booking, Integer> participantsCol = new TableColumn<>("Pers.");
        participantsCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getParticipants()));
        participantsCol.setPrefWidth(65);

        TableColumn<Booking, String> startCol = new TableColumn<>("Debut");
        startCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(
                DateTimeUtil.display(cell.getValue().getStartDateTime())));
        startCol.setPrefWidth(140);

        TableColumn<Booking, String> endCol = new TableColumn<>("Fin");
        endCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(
                DateTimeUtil.display(cell.getValue().getEndDateTime())));
        endCol.setPrefWidth(140);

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
        statusCol.setPrefWidth(120);

        table.getColumns().addAll(idCol, roomCol, titleCol, participantsCol, startCol, endCol, statusCol);
        table.setItems(filtered);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(new Label("Aucune demande. Cliquez sur 'Nouvelle demande'."));
        table.getStyleClass().add("data-table");

        table.setRowFactory(view -> {
            TableRow<Booking> row = new TableRow<>();
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && !row.isEmpty() && isCancellable(row.getItem())) {
                    cancel(row.getItem());
                }
            });
            return row;
        });
    }

    @Override
    public void refresh() {
        UiUtils.setVisibleManaged(errorLabel, false);
        Fx.run(restClient::getMyBookings, loaded -> {
            bookings.setAll(loaded);
            applyFilter(filterField.getText());
        }, this::fail);
    }

    private void applyFilter(String text) {
        String needle = text == null ? "" : text.trim().toLowerCase(Locale.FRENCH);
        BookingStatus status = statusFilter.getValue();
        filtered.setPredicate(booking -> {
            if (status != null && booking.getStatus() != status) {
                return false;
            }
            if (needle.isBlank()) {
                return true;
            }
            return contains(booking.getRoomName(), needle)
                    || contains(booking.getTitle(), needle)
                    || contains(booking.getOrganizer(), needle);
        });
        countLabel.setText(filtered.size() + " / " + bookings.size() + " demande(s)");
    }

    private boolean contains(String value, String needle) {
        return value != null && value.toLowerCase(Locale.FRENCH).contains(needle);
    }

    private boolean isCancellable(Booking booking) {
        return booking.getStatus() == BookingStatus.PENDING
                || booking.getStatus() == BookingStatus.ACCEPTED
                || booking.getStatus() == BookingStatus.CONFIRMED;
    }

    private void openRequestForm() {
        Fx.run(restClient::getRooms, rooms -> {
            List<com.masalle.model.Room> bookable = rooms.stream()
                    .filter(com.masalle.model.Room::canBeBooked).toList();
            if (bookable.isEmpty()) {
                UiUtils.warning("Aucune salle disponible",
                        "Aucune salle n'est actuellement ouverte aux demandes.");
                return;
            }
            Window owner = root.getScene() == null ? null : root.getScene().getWindow();
            BookingFormDialog dialog = new BookingFormDialog(owner, bookable,
                    mainView.getSoapClient(), true);
            dialog.showAndWait().ifPresent(result -> Fx.run(
                    () -> restClient.requestBooking(result.request()),
                    created -> {
                        UiUtils.info("Demande envoyee", "Demande #" + created.getId()
                                + " pour " + created.getRoomName() + ".");
                        mainView.refreshAll();
                    },
                    this::fail));
        }, this::fail);
    }

    private void cancelSelected() {
        Booking selected = table.getSelectionModel().getSelectedItem();
        if (selected != null) {
            cancel(selected);
        }
    }

    private void cancel(Booking booking) {
        if (!isCancellable(booking)) {
            UiUtils.warning("Annulation impossible",
                    "Cette demande est deja " + booking.getStatus().getLabel().toLowerCase(Locale.FRENCH) + ".");
            return;
        }
        Window owner = root.getScene() == null ? null : root.getScene().getWindow();
        boolean confirmed = UiUtils.confirm("Annuler la demande #" + booking.getId() + " ?",
                booking.getTitle() + " - " + booking.getRoomName()
                        + "\nLa ligne sera conservee dans votre historique.", owner);
        if (!confirmed) {
            return;
        }
        Fx.run(() -> restClient.cancelMyBooking(booking.getId()), cancelled -> {
            UiUtils.info("Demande annulee", "La demande #" + cancelled.getId()
                    + " est maintenant : " + cancelled.getStatus() + ".");
            mainView.refreshAll();
        }, this::fail);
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
        return "Mes reservations";
    }

    @Override
    public String subtitle() {
        return "Demandes envoyees, decisions du proprietaire et historique";
    }
}
