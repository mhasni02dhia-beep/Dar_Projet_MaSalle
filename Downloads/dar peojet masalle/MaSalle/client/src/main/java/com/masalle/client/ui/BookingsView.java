package com.masalle.client.ui;

import com.masalle.client.api.ApiException;
import com.masalle.client.api.RestClient;
import com.masalle.client.api.SoapClient;
import com.masalle.dto.BookingRequest;
import com.masalle.model.Booking;
import com.masalle.model.BookingStatus;
import com.masalle.model.Room;
import com.masalle.soap.dto.OperationResult;
import com.masalle.util.DateTimeUtil;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ChoiceDialog;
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
import java.util.Optional;

/**
 * Ecran des reservations : liste, filtre, creation via REST ou SOAP,
 * verification de disponibilite SOAP et annulation via REST ou SOAP.
 */
public class BookingsView implements MaSalleView {
    private static final String ALL = "Toutes";
    private static final String CONFIRMED = "Confirmees";
    private static final String CANCELLED = "Annulees";

    private final RestClient restClient;
    private final SoapClient soapClient;
    private final MainView mainView;

    private final VBox root = new VBox(14);
    private final TableView<Booking> table = new TableView<>();
    private final ObservableList<Booking> bookings = FXCollections.observableArrayList();
    private final FilteredList<Booking> filtered = new FilteredList<>(bookings, booking -> true);
    private final ComboBox<String> statusFilter = new ComboBox<>();
    private final TextField filterField = new TextField();
    private final Label countLabel = new Label();
    private final Label errorLabel = new Label();
    private final Button cancelButton = new Button("Annuler la reservation");

    public BookingsView(RestClient restClient, SoapClient soapClient, MainView mainView) {
        this.restClient = restClient;
        this.soapClient = soapClient;
        this.mainView = mainView;
        build();
    }

    private void build() {
        root.getStyleClass().add("view");

        Label intro = new Label("Les reservations sont creees via POST /api/bookings ou via l'operation SOAP bookRoom. "
                + "L'annulation est logique : la ligne reste dans l'historique avec le statut Annulee.");
        intro.getStyleClass().add("view-intro");
        intro.setWrapText(true);

        Button newButton = new Button("Nouvelle reservation");
        newButton.getStyleClass().add("primary");
        newButton.setOnAction(event -> createBooking());

        cancelButton.getStyleClass().add("danger");
        cancelButton.setOnAction(event -> cancelSelected());
        cancelButton.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull());

        Button refreshButton = new Button("Rafraichir");
        refreshButton.getStyleClass().add("secondary");
        refreshButton.setOnAction(event -> refresh());

        statusFilter.getItems().setAll(ALL, CONFIRMED, CANCELLED);
        statusFilter.setValue(ALL);
        statusFilter.setOnAction(event -> applyFilter(filterField.getText()));

        filterField.setPromptText("Filtrer par salle, titre, organisateur...");
        filterField.setPrefWidth(250);
        filterField.textProperty().addListener((observable, oldValue, newValue) -> applyFilter(newValue));

        Label filterLabel = new Label("Recherche");
        filterLabel.getStyleClass().add("field-label");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        countLabel.getStyleClass().add("muted");
        HBox toolbar = new HBox(10, newButton, cancelButton, refreshButton,
                spacer, filterLabel, filterField, statusFilter, countLabel);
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
        roomCol.setPrefWidth(140);

        TableColumn<Booking, String> titleCol = new TableColumn<>("Titre");
        titleCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getTitle()));
        titleCol.setPrefWidth(230);

        TableColumn<Booking, String> organizerCol = new TableColumn<>("Organisateur");
        organizerCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getOrganizer()));
        organizerCol.setPrefWidth(150);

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

        table.getColumns().addAll(idCol, roomCol, titleCol, organizerCol, participantsCol,
                startCol, endCol, statusCol);
        table.setItems(filtered);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(new Label("Aucune reservation. Cliquez sur 'Nouvelle reservation'."));
        table.getStyleClass().add("data-table");

        table.setRowFactory(view -> {
            TableRow<Booking> row = new TableRow<>();
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && !row.isEmpty()
                        && row.getItem().getStatus() == BookingStatus.CONFIRMED) {
                    cancelBooking(row.getItem());
                }
            });
            return row;
        });
    }

    @Override
    public void refresh() {
        UiUtils.setVisibleManaged(errorLabel, false);
        Fx.run(restClient::getBookings, loaded -> {
            bookings.setAll(loaded);
            applyFilter(filterField.getText());
        }, this::fail);
    }

    private void applyFilter(String text) {
        String needle = text == null ? "" : text.trim().toLowerCase(Locale.FRENCH);
        String status = statusFilter.getValue();
        filtered.setPredicate(booking -> {
            boolean statusOk = status == null || ALL.equals(status)
                    || (CONFIRMED.equals(status) && booking.getStatus() == BookingStatus.CONFIRMED)
                    || (CANCELLED.equals(status) && booking.getStatus() == BookingStatus.CANCELLED);
            if (!statusOk) {
                return false;
            }
            if (needle.isBlank()) {
                return true;
            }
            return contains(booking.getRoomName(), needle)
                    || contains(booking.getTitle(), needle)
                    || contains(booking.getOrganizer(), needle);
        });
        updateCount();
    }

    private boolean contains(String value, String needle) {
        return value != null && value.toLowerCase(Locale.FRENCH).contains(needle);
    }

    private void updateCount() {
        countLabel.setText(filtered.size() + " / " + bookings.size() + " reservation(s)");
    }

    private void createBooking() {
        Fx.run(restClient::getRooms, this::openBookingForm, this::fail);
    }

    private void openBookingForm(List<Room> rooms) {
        List<Room> bookable = rooms.stream().filter(Room::canBeBooked).toList();
        if (bookable.isEmpty()) {
            UiUtils.warning("Aucune salle disponible",
                    "Ajoutez une salle ou repassez une salle en statut Disponible.");
            return;
        }
        Window owner = root.getScene() == null ? null : root.getScene().getWindow();
        BookingFormDialog dialog = new BookingFormDialog(owner, bookable, soapClient);
        dialog.showAndWait().ifPresent(result -> submitBooking(result.request(), result.channel()));
    }

    private void submitBooking(BookingRequest request, String channel) {
        if ("SOAP".equals(channel)) {
            Fx.run(() -> {
                com.masalle.soap.dto.BookingResult result = soapClient.bookRoom(request);
                if (!result.isSuccess()) {
                    throw new ApiException(500, result.getMessage());
                }
                return result;
            }, result -> {
                UiUtils.info("Reservation creee via SOAP",
                        "Reservation #" + result.getBookingId() + " pour " + result.getRoomName()
                                + ".\nCanal : SOAP (bookRoom)\nStatut : " + result.getStatus()
                                + "\n\nLa reservation est visible dans l'API REST et dans SQLite.");
                mainView.refreshAll();
            }, this::fail);
        } else {
            Fx.run(() -> restClient.createBooking(request), created -> {
                UiUtils.info("Reservation creee via REST",
                        "Reservation #" + created.getId() + " pour " + created.getRoomName()
                                + ".\nCanal : REST (POST /api/bookings)\nStatut : " + created.getStatus()
                                + "\n\nLa reservation est visible en SOAP et dans SQLite.");
                mainView.refreshAll();
            }, this::fail);
        }
    }

    private void cancelSelected() {
        Booking selected = table.getSelectionModel().getSelectedItem();
        if (selected != null) {
            cancelBooking(selected);
        }
    }

    private void cancelBooking(Booking booking) {
        if (booking.getStatus() == BookingStatus.CANCELLED) {
            UiUtils.warning("Deja annulee", "La reservation #" + booking.getId() + " est deja annulee.");
            return;
        }
        Window owner = root.getScene() == null ? null : root.getScene().getWindow();
        boolean confirmed = UiUtils.confirm("Annuler la reservation #" + booking.getId() + " ?",
                booking.getTitle() + " - " + booking.getRoomName()
                        + "\nLa ligne sera conservee dans l'historique avec le statut Annulee.", owner);
        if (!confirmed) {
            return;
        }

        ChoiceDialog<String> channelDialog = new ChoiceDialog<>("REST", "REST", "SOAP");
        channelDialog.setTitle("MaSalle - Annulation");
        channelDialog.setHeaderText("Choisissez le protocole d'annulation");
        channelDialog.setContentText("Canal :");
        UiUtils.styleDialog(channelDialog);
        if (owner != null) {
            channelDialog.initOwner(owner);
        }
        Optional<String> channel = channelDialog.showAndWait();
        if (channel.isEmpty()) {
            return;
        }

        if ("SOAP".equals(channel.get())) {
            Fx.run(() -> {
                OperationResult result = soapClient.cancelBooking(booking.getId());
                if (!result.isSuccess()) {
                    throw new ApiException(500, result.getMessage());
                }
                return result;
            }, result -> {
                UiUtils.info("Annulation via SOAP",
                        "Reservation #" + result.getBookingId() + " : " + result.getStatus()
                                + ".\n" + result.getMessage());
                mainView.refreshAll();
            }, this::fail);
        } else {
            Fx.run(() -> restClient.cancelBooking(booking.getId()), cancelled -> {
                UiUtils.info("Annulation via REST",
                        "Reservation #" + cancelled.getId() + " : " + cancelled.getStatus()
                                + ".\nAnnulee le " + DateTimeUtil.display(cancelled.getCancelledAt()) + ".");
                mainView.refreshAll();
            }, this::fail);
        }
    }

    private void fail(Throwable throwable) {
        Throwable rootCause = throwable;
        while (rootCause.getCause() != null) {
            rootCause = rootCause.getCause();
        }
        errorLabel.setText("Operation impossible : " + (rootCause.getMessage() == null
                ? rootCause.getClass().getSimpleName() : rootCause.getMessage()));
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
        return "Creation REST ou SOAP, verification SOAP et historique des annulations";
    }
}
