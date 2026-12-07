package com.masalle.client.ui;

import com.masalle.client.api.RestClient;
import com.masalle.model.Booking;
import com.masalle.model.BookingStatus;
import com.masalle.util.DateTimeUtil;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextInputDialog;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import java.util.List;
import java.util.Optional;

/**
 * Demandes de reservation recues par le proprietaire.
 *
 * Le proprietaire peut accepter ou refuser une demande PENDING. Chaque decision
 * est enregistree cote serveur (decided_at, decision_comment) et declenche une
 * notification pour le demandeur.
 */
public class OwnerRequestsView implements MaSalleView {
    private static final String MODE_PENDING = "Demandes en attente";
    private static final String MODE_ALL = "Toutes les reservations";

    private final RestClient restClient;
    private final MainView mainView;

    private final VBox root = new VBox(14);
    private final TableView<Booking> table = new TableView<>();
    private final ObservableList<Booking> bookings = FXCollections.observableArrayList();
    private final ComboBox<String> modeCombo = new ComboBox<>();
    private final Label countLabel = new Label();
    private final Label errorLabel = new Label();
    private final Button acceptButton = new Button("Accepter");
    private final Button refuseButton = new Button("Refuser");

    public OwnerRequestsView(RestClient restClient, MainView mainView) {
        this.restClient = restClient;
        this.mainView = mainView;
        build();
    }

    private void build() {
        root.getStyleClass().add("view");

        Label intro = new Label("Une demande acceptee devient une reservation active : le serveur "
                + "verifie qu'aucun creneau ne se chevauche avant de valider. Un refus conserve "
                + "la ligne dans l'historique du demandeur.");
        intro.getStyleClass().add("view-intro");
        intro.setWrapText(true);

        modeCombo.getItems().addAll(MODE_PENDING, MODE_ALL);
        modeCombo.setValue(MODE_PENDING);
        modeCombo.setPrefWidth(220);
        modeCombo.setOnAction(event -> refresh());

        acceptButton.getStyleClass().add("primary");
        acceptButton.setOnAction(event -> decide(true));
        acceptButton.setDisable(true);

        refuseButton.getStyleClass().add("danger");
        refuseButton.setOnAction(event -> decide(false));
        refuseButton.setDisable(true);

        Button refreshButton = new Button("Rafraichir");
        refreshButton.getStyleClass().add("secondary");
        refreshButton.setOnAction(event -> refresh());

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        countLabel.getStyleClass().add("muted");

        Label modeLabel = new Label("Afficher :");
        modeLabel.getStyleClass().add("field-label");

        HBox toolbar = new HBox(10, acceptButton, refuseButton, refreshButton,
                spacer, modeLabel, modeCombo, countLabel);
        toolbar.setAlignment(Pos.CENTER_LEFT);
        toolbar.getStyleClass().add("toolbar");

        buildTable();

        table.getSelectionModel().selectedItemProperty().addListener(
                (observable, oldValue, newValue) -> updateActionState(newValue));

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

        TableColumn<Booking, Integer> participantsCol = new TableColumn<>("Pers.");
        participantsCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(
                cell.getValue().getParticipants()));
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
        statusCol.setPrefWidth(115);

        TableColumn<Booking, String> decisionCol = new TableColumn<>("Decision");
        decisionCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(
                cell.getValue().getDecisionComment()));
        decisionCol.setPrefWidth(200);

        table.getColumns().addAll(idCol, roomCol, requesterCol, titleCol, participantsCol,
                startCol, endCol, statusCol, decisionCol);
        table.setItems(bookings);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(new Label("Aucune demande a afficher."));
        table.getStyleClass().add("data-table");
    }

    private void updateActionState(Booking booking) {
        boolean pending = booking != null && booking.getStatus() == BookingStatus.PENDING;
        acceptButton.setDisable(!pending);
        refuseButton.setDisable(!pending);
    }

    @Override
    public void refresh() {
        UiUtils.setVisibleManaged(errorLabel, false);
        boolean pendingOnly = MODE_PENDING.equals(modeCombo.getValue());
        Fx.run(() -> pendingOnly ? restClient.getOwnerRequests() : restClient.getOwnerBookings(),
                loaded -> {
                    bookings.setAll(loaded);
                    countLabel.setText(loaded.size() + " demande(s)");
                    updateActionState(null);
                },
                this::fail);
    }

    private void decide(boolean accept) {
        Booking selected = table.getSelectionModel().getSelectedItem();
        if (selected == null || selected.getStatus() != BookingStatus.PENDING) {
            UiUtils.warning("Aucune demande selectionnee",
                    "Selectionnez une demande au statut 'En attente'.");
            return;
        }
        Window owner = root.getScene() == null ? null : root.getScene().getWindow();
        TextInputDialog dialog = new TextInputDialog();
        dialog.initOwner(owner);
        dialog.setTitle(accept ? "Accepter la demande" : "Refuser la demande");
        dialog.setHeaderText((accept ? "Accepter" : "Refuser") + " la demande #"
                + selected.getId() + " (" + selected.getRoomName() + ")");
        dialog.setContentText("Commentaire (optionnel) :");
        UiUtils.styleDialog(dialog);
        Optional<String> comment = dialog.showAndWait();
        if (comment.isEmpty()) {
            return;
        }
        String text = comment.get() == null || comment.get().isBlank() ? null : comment.get().trim();
        Fx.run(() -> accept
                        ? restClient.acceptRequest(selected.getId(), text)
                        : restClient.refuseRequest(selected.getId(), text),
                decided -> {
                    UiUtils.info(accept ? "Demande acceptee" : "Demande refusee",
                            "La demande #" + decided.getId() + " est maintenant : "
                                    + decided.getStatus().getLabel() + ".");
                    mainView.refreshAll();
                },
                this::fail);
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
        return "Demandes recues";
    }

    @Override
    public String subtitle() {
        return "Acceptez ou refusez les demandes de reservation de vos clients";
    }
}
