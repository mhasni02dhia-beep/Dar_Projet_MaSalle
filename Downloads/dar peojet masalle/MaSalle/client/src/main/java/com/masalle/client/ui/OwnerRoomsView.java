package com.masalle.client.ui;

import com.masalle.client.api.RestClient;
import com.masalle.dto.RoomRequest;
import com.masalle.model.Room;
import com.masalle.model.RoomStatus;
import com.masalle.model.RoomType;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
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

import java.util.Locale;

/**
 * Gestion des salles du proprietaire connecte.
 *
 * Toutes les operations passent par /api/owner/rooms : le serveur force
 * owner_id a partir du token, il est donc impossible de modifier la salle d'un
 * autre proprietaire depuis cette interface.
 */
public class OwnerRoomsView implements MaSalleView {
    private final RestClient restClient;
    private final MainView mainView;

    private final VBox root = new VBox(14);
    private final TableView<Room> table = new TableView<>();
    private final ObservableList<Room> rooms = FXCollections.observableArrayList();
    private final FilteredList<Room> filtered = new FilteredList<>(rooms, room -> true);
    private final TextField filterField = new TextField();
    private final Label countLabel = new Label();
    private final Label errorLabel = new Label();
    private final Button editButton = new Button("Modifier");
    private final Button deleteButton = new Button("Supprimer");

    public OwnerRoomsView(RestClient restClient, MainView mainView) {
        this.restClient = restClient;
        this.mainView = mainView;
        build();
    }

    private void build() {
        root.getStyleClass().add("view");

        Label intro = new Label("Ces salles vous appartiennent. Les demandes de reservation "
                + "correspondantes arrivent dans 'Demandes recues'. L'ajout et la modification "
                + "utilisent POST et PUT sur /api/owner/rooms.");
        intro.getStyleClass().add("view-intro");
        intro.setWrapText(true);

        Button addButton = new Button("Ajouter une salle");
        addButton.getStyleClass().add("primary");
        addButton.setOnAction(event -> openForm(null));

        editButton.getStyleClass().add("secondary");
        editButton.setOnAction(event -> editSelected());
        editButton.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull());

        deleteButton.getStyleClass().add("danger");
        deleteButton.setOnAction(event -> deleteSelected());
        deleteButton.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull());

        Button refreshButton = new Button("Rafraichir");
        refreshButton.getStyleClass().add("secondary");
        refreshButton.setOnAction(event -> refresh());

        filterField.setPromptText("Filtrer par nom, type, localisation...");
        filterField.setPrefWidth(260);
        filterField.textProperty().addListener((observable, oldValue, newValue) -> applyFilter(newValue));

        Label filterLabel = new Label("Filtre");
        filterLabel.getStyleClass().add("field-label");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        countLabel.getStyleClass().add("muted");
        HBox toolbar = new HBox(10, addButton, editButton, deleteButton, refreshButton,
                spacer, filterLabel, filterField, countLabel);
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
        TableColumn<Room, Long> idCol = new TableColumn<>("ID");
        idCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getId()));
        idCol.setPrefWidth(55);

        TableColumn<Room, String> nameCol = new TableColumn<>("Nom");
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
        locationCol.setPrefWidth(210);

        TableColumn<Room, Integer> capacityCol = new TableColumn<>("Capacite");
        capacityCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getCapacity()));
        capacityCol.setPrefWidth(90);

        TableColumn<Room, String> equipmentCol = new TableColumn<>("Equipement");
        equipmentCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getEquipment()));
        equipmentCol.setPrefWidth(220);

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
        statusCol.setPrefWidth(125);

        table.getColumns().addAll(idCol, nameCol, typeCol, locationCol, capacityCol, equipmentCol, statusCol);
        table.setItems(filtered);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(new Label("Aucune salle. Cliquez sur 'Ajouter une salle'."));
        table.getStyleClass().add("data-table");

        table.setRowFactory(view -> {
            TableRow<Room> row = new TableRow<>();
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && !row.isEmpty()) {
                    openForm(row.getItem());
                }
            });
            return row;
        });
    }

    @Override
    public void refresh() {
        UiUtils.setVisibleManaged(errorLabel, false);
        Fx.run(restClient::getOwnerRooms, loaded -> {
            rooms.setAll(loaded);
            applyFilter(filterField.getText());
        }, this::fail);
    }

    private void applyFilter(String text) {
        String needle = text == null ? "" : text.trim().toLowerCase(Locale.FRENCH);
        filtered.setPredicate(room -> {
            if (needle.isBlank()) {
                return true;
            }
            return contains(room.getName(), needle)
                    || contains(room.getLocation(), needle)
                    || contains(room.getEquipment(), needle)
                    || (room.getRoomType() != null && contains(room.getRoomType().getLabel(), needle));
        });
        countLabel.setText(filtered.size() + " / " + rooms.size() + " salle(s)");
    }

    private boolean contains(String value, String needle) {
        return value != null && value.toLowerCase(Locale.FRENCH).contains(needle);
    }

    private void openForm(Room existing) {
        Window owner = root.getScene() == null ? null : root.getScene().getWindow();
        RoomFormDialog dialog = new RoomFormDialog(owner, existing);
        dialog.showAndWait().ifPresent(request -> {
            if (existing == null) {
                Fx.run(() -> restClient.createOwnerRoom(request), created -> {
                    UiUtils.info("Salle ajoutee", "La salle " + created.getName()
                            + " a ete creee avec l'identifiant " + created.getId() + ".");
                    mainView.refreshAll();
                }, this::fail);
            } else {
                Fx.run(() -> restClient.updateOwnerRoom(existing.getId(), request), updated -> {
                    UiUtils.info("Salle modifiee", "La salle " + updated.getName() + " a ete mise a jour.");
                    mainView.refreshAll();
                }, this::fail);
            }
        });
    }

    private void editSelected() {
        Room selected = table.getSelectionModel().getSelectedItem();
        if (selected != null) {
            openForm(selected);
        }
    }

    private void deleteSelected() {
        Room selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        Window owner = root.getScene() == null ? null : root.getScene().getWindow();
        boolean confirmed = UiUtils.confirm("Supprimer la salle " + selected.getName() + " ?",
                "La suppression est definitive. Elle est refusee si la salle possede un historique "
                        + "de reservations, meme annulees.", owner);
        if (!confirmed) {
            return;
        }
        Fx.runVoid(() -> restClient.deleteOwnerRoom(selected.getId()), () -> {
            UiUtils.info("Salle supprimee", selected.getName() + " a ete supprimee.");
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
        return "Mes salles";
    }

    @Override
    public String subtitle() {
        return "Ajout, modification et suppression de vos salles";
    }
}
