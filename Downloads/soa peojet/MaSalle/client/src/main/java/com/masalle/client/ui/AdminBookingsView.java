package com.masalle.client.ui;

import com.masalle.client.api.RestClient;
import com.masalle.model.Booking;
import com.masalle.model.BookingStatus;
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
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import java.util.Locale;

/**
 * Supervision de toutes les reservations par l'ADMIN, avec possibilite de
 * corriger un statut via PATCH /api/admin/bookings/{id}/status.
 */
public class AdminBookingsView implements MaSalleView {
    private final RestClient restClient;
    private final MainView mainView;

    private final VBox root = new VBox(14);
    private final TableView<Booking> table = new TableView<>();
    private final ObservableList<Booking> bookings = FXCollections.observableArrayList();
    private final FilteredList<Booking> filtered = new FilteredList<>(bookings, booking -> true);
    private final TextField filterField = new TextField();
    private final ComboBox<BookingStatus> statusFilter = new ComboBox<>();
    private final Label countLabel = new Label();
    private final Label errorLabel = new Label();
    private final Button statusButton = new Button("Changer le statut");

    public AdminBookingsView(RestClient restClient, MainView mainView) {
        this.restClient = restClient;
        this.mainView = mainView;
        build();
    }

    private void build() {
        root.getStyleClass().add("view");

        Label intro = new Label("Toutes les demandes et reservations de la plateforme. "
                + "Le changement de statut est trace (date de decision, commentaire) et notifie "
                + "le demandeur.");
        intro.getStyleClass().add("view-intro");
        intro.setWrapText(true);

        statusButton.getStyleClass().add("primary");
        statusButton.setOnAction(event -> changeStatus());
        statusButton.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull());

        Button refreshButton = new Button("Rafraichir");
        refreshButton.getStyleClass().add("secondary");
        refreshButton.setOnAction(event -> refresh());

        statusFilter.getItems().add(null);
        statusFilter.getItems().addAll(BookingStatus.values());
        statusFilter.setPromptText("Tous les statuts");
        statusFilter.setPrefWidth(160);
        statusFilter.setOnAction(event -> applyFilter(filterField.getText()));

        filterField.setPromptText("Filtrer par salle, demandeur, titre...");
        filterField.setPrefWidth(240);
        filterField.textProperty().addListener((observable, oldValue, newValue) -> applyFilter(newValue));

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        countLabel.getStyleClass().add("muted");

        HBox toolbar = new HBox(10, statusButton, refreshButton, spacer,
                filterField, statusFilter, countLabel);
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

        TableColumn<Booking, String> requesterCol = new TableColumn<>("Demandeur");
        requesterCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(
                cell.getValue().getRequesterName()));
        requesterCol.setPrefWidth(150);

        TableColumn<Booking, String> titleCol = new TableColumn<>("Titre");
        titleCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getTitle()));
        titleCol.setPrefWidth(200);

        TableColumn<Booking, String> startCol = new TableColumn<>("Debut");
        startCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(
                DateTimeUtil.display(cell.getValue().getStartDateTime())));
        startCol.setPrefWidth(135);

        TableColumn<Booking, String> endCol = new TableColumn<>("Fin");
        endCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(
                DateTimeUtil.display(cell.getValue().getEndDateTime())));
        endCol.setPrefWidth(135);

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

        TableColumn<Booking, String> commentCol = new TableColumn<>("Decision");
        commentCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(
                cell.getValue().getDecisionComment()));
        commentCol.setPrefWidth(180);

        table.getColumns().addAll(idCol, roomCol, requesterCol, titleCol, startCol, endCol,
                statusCol, commentCol);
        table.setItems(filtered);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(new Label("Aucune reservation."));
        table.getStyleClass().add("data-table");
    }

    @Override
    public void refresh() {
        UiUtils.setVisibleManaged(errorLabel, false);
        Fx.run(restClient::getAdminBookings, loaded -> {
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
                    || contains(booking.getRequesterName(), needle)
                    || contains(booking.getOrganizer(), needle)
                    || contains(booking.getTitle(), needle);
        });
        countLabel.setText(filtered.size() + " / " + bookings.size() + " reservation(s)");
    }

    private boolean contains(String value, String needle) {
        return value != null && value.toLowerCase(Locale.FRENCH).contains(needle);
    }

    private void changeStatus() {
        Booking selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        Window owner = root.getScene() == null ? null : root.getScene().getWindow();
        BookingStatusDialog dialog = new BookingStatusDialog(owner, selected);
        dialog.showAndWait().ifPresent(request -> Fx.run(
                () -> restClient.updateBookingStatus(selected.getId(), request),
                updated -> {
                    UiUtils.info("Statut mis a jour", "La reservation #" + updated.getId()
                            + " est maintenant : " + (updated.getStatus() == null
                            ? "inconnu" : updated.getStatus().getLabel()) + ".");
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
        return "Reservations";
    }

    @Override
    public String subtitle() {
        return "Toutes les demandes et reservations de la plateforme";
    }
}
