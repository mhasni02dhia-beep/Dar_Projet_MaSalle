package com.masalle.client.ui;

import com.masalle.client.api.RestClient;
import com.masalle.dto.UserAdminRequest;
import com.masalle.dto.UserView;
import com.masalle.model.Role;
import com.masalle.model.UserStatus;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Alert;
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
 * Gestion des comptes par l'ADMIN. Toutes les operations passent par
 * /api/admin/users et sont controlees cote serveur (role, auto-modification).
 */
public class AdminUsersView implements MaSalleView {
    private final RestClient restClient;
    private final UserView currentUser;
    private final MainView mainView;

    private final VBox root = new VBox(14);
    private final TableView<UserView> table = new TableView<>();
    private final ObservableList<UserView> users = FXCollections.observableArrayList();
    private final FilteredList<UserView> filtered = new FilteredList<>(users, user -> true);
    private final TextField filterField = new TextField();
    private final ComboBox<Role> roleFilter = new ComboBox<>();
    private final Label countLabel = new Label();
    private final Label errorLabel = new Label();
    private final Button editButton = new Button("Modifier");
    private final Button statusButton = new Button("Activer / Desactiver");
    private final Button deleteButton = new Button("Supprimer");

    public AdminUsersView(RestClient restClient, UserView currentUser, MainView mainView) {
        this.restClient = restClient;
        this.currentUser = currentUser;
        this.mainView = mainView;
        build();
    }

    private void build() {
        root.getStyleClass().add("view");

        Label intro = new Label("Creez des comptes, changez leur role ou desactivez-les. "
                + "Un compte desactive ne peut plus se connecter et ses sessions sont revoquees "
                + "par le serveur. Le role ADMIN ne peut pas etre obtenu par auto-promotion.");
        intro.getStyleClass().add("view-intro");
        intro.setWrapText(true);

        Button addButton = new Button("Nouveau compte");
        addButton.getStyleClass().add("primary");
        addButton.setOnAction(event -> openForm(null));

        editButton.getStyleClass().add("secondary");
        editButton.setOnAction(event -> editSelected());
        editButton.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull());

        statusButton.getStyleClass().add("secondary");
        statusButton.setOnAction(event -> toggleStatus());
        statusButton.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull());

        deleteButton.getStyleClass().add("danger");
        deleteButton.setOnAction(event -> deleteSelected());
        deleteButton.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull());

        Button refreshButton = new Button("Rafraichir");
        refreshButton.getStyleClass().add("secondary");
        refreshButton.setOnAction(event -> refresh());

        roleFilter.getItems().add(null);
        roleFilter.getItems().addAll(Role.values());
        roleFilter.setPromptText("Tous les roles");
        roleFilter.setPrefWidth(160);
        roleFilter.setOnAction(event -> applyFilter(filterField.getText()));

        filterField.setPromptText("Filtrer par nom, email...");
        filterField.setPrefWidth(230);
        filterField.textProperty().addListener((observable, oldValue, newValue) -> applyFilter(newValue));

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        countLabel.getStyleClass().add("muted");

        HBox toolbar = new HBox(10, addButton, editButton, statusButton, deleteButton,
                refreshButton, spacer, filterField, roleFilter, countLabel);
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
        TableColumn<UserView, Long> idCol = new TableColumn<>("ID");
        idCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getId()));
        idCol.setPrefWidth(55);

        TableColumn<UserView, String> nameCol = new TableColumn<>("Nom");
        nameCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getFullName()));
        nameCol.setPrefWidth(180);

        TableColumn<UserView, String> emailCol = new TableColumn<>("Email");
        emailCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getEmail()));
        emailCol.setPrefWidth(220);

        TableColumn<UserView, String> phoneCol = new TableColumn<>("Telephone");
        phoneCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getPhone()));
        phoneCol.setPrefWidth(130);

        TableColumn<UserView, Role> roleCol = new TableColumn<>("Role");
        roleCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getRole()));
        roleCol.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(Role role, boolean empty) {
                super.updateItem(role, empty);
                if (empty || role == null) {
                    setText(null);
                    setGraphic(null);
                } else {
                    setText(null);
                    setGraphic(UiUtils.badge(role.getLabel(), switch (role) {
                        case ADMIN -> "badge-cancel";
                        case OWNER -> "badge-warn";
                        case USER -> "badge-ok";
                    }));
                }
            }
        });
        roleCol.setPrefWidth(130);

        TableColumn<UserView, UserStatus> statusCol = new TableColumn<>("Statut");
        statusCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getStatus()));
        statusCol.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(UserStatus status, boolean empty) {
                super.updateItem(status, empty);
                if (empty || status == null) {
                    setText(null);
                    setGraphic(null);
                } else {
                    setText(null);
                    setGraphic(UiUtils.badge(status.getLabel(),
                            status == UserStatus.ACTIVE ? "badge-ok" : "badge-cancel"));
                }
            }
        });
        statusCol.setPrefWidth(110);

        TableColumn<UserView, String> createdCol = new TableColumn<>("Cree le");
        createdCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(
                com.masalle.util.DateTimeUtil.display(cell.getValue().getCreatedAt())));
        createdCol.setPrefWidth(140);

        table.getColumns().addAll(idCol, nameCol, emailCol, phoneCol, roleCol, statusCol, createdCol);
        table.setItems(filtered);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(new Label("Aucun compte."));
        table.getStyleClass().add("data-table");
    }

    @Override
    public void refresh() {
        UiUtils.setVisibleManaged(errorLabel, false);
        Fx.run(restClient::getUsers, loaded -> {
            users.setAll(loaded);
            applyFilter(filterField.getText());
        }, this::fail);
    }

    private void applyFilter(String text) {
        String needle = text == null ? "" : text.trim().toLowerCase(Locale.FRENCH);
        Role role = roleFilter.getValue();
        filtered.setPredicate(user -> {
            if (role != null && user.getRole() != role) {
                return false;
            }
            if (needle.isBlank()) {
                return true;
            }
            return contains(user.getFullName(), needle)
                    || contains(user.getEmail(), needle)
                    || contains(user.getPhone(), needle);
        });
        countLabel.setText(filtered.size() + " / " + users.size() + " compte(s)");
    }

    private boolean contains(String value, String needle) {
        return value != null && value.toLowerCase(Locale.FRENCH).contains(needle);
    }

    private void openForm(UserView existing) {
        Window owner = root.getScene() == null ? null : root.getScene().getWindow();
        UserFormDialog dialog = new UserFormDialog(owner, existing);
        dialog.showAndWait().ifPresent(request -> {
            if (existing == null) {
                Fx.run(() -> restClient.createUser(request), created -> {
                    UiUtils.info("Compte cree", "Le compte " + created.getEmail()
                            + " a ete cree (#" + created.getId() + ").");
                    mainView.refreshAll();
                }, this::fail);
            } else {
                Fx.run(() -> restClient.updateUser(existing.getId(), request), updated -> {
                    UiUtils.info("Compte modifie", "Le compte " + updated.getEmail() + " a ete mis a jour.");
                    mainView.refreshAll();
                }, this::fail);
            }
        });
    }

    private void editSelected() {
        UserView selected = table.getSelectionModel().getSelectedItem();
        if (selected != null) {
            openForm(selected);
        }
    }

    private void toggleStatus() {
        UserView selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        if (selected.getId() != null && selected.getId().equals(currentUser.getId())) {
            UiUtils.warning("Action impossible",
                    "Vous ne pouvez pas desactiver votre propre compte administrateur.");
            return;
        }
        UserStatus target = selected.getStatus() == UserStatus.ACTIVE
                ? UserStatus.DISABLED : UserStatus.ACTIVE;
        UserAdminRequest request = new UserAdminRequest();
        request.setStatus(target);
        Fx.run(() -> restClient.updateUserStatus(selected.getId(), request), updated -> {
            UiUtils.info("Statut mis a jour", "Le compte " + updated.getEmail()
                    + " est maintenant : " + updated.getStatus().getLabel() + ".");
            mainView.refreshAll();
        }, this::fail);
    }

    private void deleteSelected() {
        UserView selected = table.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        if (selected.getId() != null && selected.getId().equals(currentUser.getId())) {
            UiUtils.warning("Action impossible", "Vous ne pouvez pas supprimer votre propre compte.");
            return;
        }
        Window owner = root.getScene() == null ? null : root.getScene().getWindow();
        boolean confirmed = UiUtils.confirm("Supprimer le compte " + selected.getEmail() + " ?",
                "Le compte et ses sessions seront supprimes. Les reservations deja enregistrees "
                        + "sont conservees dans l'historique.", owner);
        if (!confirmed) {
            return;
        }
        Fx.runVoid(() -> restClient.deleteUser(selected.getId()), () -> {
            Alert alert = new Alert(Alert.AlertType.INFORMATION);
            alert.setTitle("MaSalle");
            alert.setHeaderText("Compte supprime");
            alert.setContentText(selected.getEmail() + " a ete supprime.");
            UiUtils.styleAlert(alert);
            alert.showAndWait();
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
        return "Utilisateurs";
    }

    @Override
    public String subtitle() {
        return "Creation, roles, activation et suppression des comptes";
    }
}
