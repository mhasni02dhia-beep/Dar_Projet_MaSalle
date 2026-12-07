package com.masalle.client.ui;

import com.masalle.client.api.RestClient;
import com.masalle.model.Notification;
import com.masalle.model.NotificationCategory;
import com.masalle.util.DateTimeUtil;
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
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * Notifications persistees du compte connecte.
 *
 * Elles sont enregistrees en SQLite par le serveur (demandes, acceptations,
 * refus, annulations) et sont donc disponibles meme apres reconnexion. Le hub
 * RMI ne sert qu'a signaler l'arrivee d'un evenement en temps reel.
 */
public class NotificationsView implements MaSalleView {
    private final RestClient restClient;
    private final MainView mainView;

    private final VBox root = new VBox(14);
    private final TableView<Notification> table = new TableView<>();
    private final ObservableList<Notification> notifications = FXCollections.observableArrayList();
    private final FilteredList<Notification> filtered = new FilteredList<>(notifications, n -> true);
    private final Label countLabel = new Label();
    private final Label unreadLabel = new Label();
    private final Label errorLabel = new Label();
    private final Button readButton = new Button("Marquer comme lue");
    private final Button readAllButton = new Button("Tout marquer comme lu");

    public NotificationsView(RestClient restClient, MainView mainView) {
        this.restClient = restClient;
        this.mainView = mainView;
        build();
    }

    private void build() {
        root.getStyleClass().add("view");

        Label intro = new Label("Les notifications sont conservees dans SQLite. Elles signalent les "
                + "demandes, les decisions du proprietaire et les annulations. Le compteur ci-dessous "
                + "indique les notifications non lues.");
        intro.getStyleClass().add("view-intro");
        intro.setWrapText(true);

        readButton.getStyleClass().add("secondary");
        readButton.setOnAction(event -> markSelectedRead());
        readButton.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull());

        readAllButton.getStyleClass().add("primary");
        readAllButton.setOnAction(event -> markAllRead());

        Button refreshButton = new Button("Rafraichir");
        refreshButton.getStyleClass().add("secondary");
        refreshButton.setOnAction(event -> refresh());

        unreadLabel.getStyleClass().add("success-label");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        countLabel.getStyleClass().add("muted");

        HBox toolbar = new HBox(10, readButton, readAllButton, refreshButton,
                spacer, unreadLabel, countLabel);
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
        TableColumn<Notification, String> dateCol = new TableColumn<>("Date");
        dateCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(
                DateTimeUtil.display(cell.getValue().getCreatedAt())));
        dateCol.setPrefWidth(140);

        TableColumn<Notification, NotificationCategory> categoryCol = new TableColumn<>("Categorie");
        categoryCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getCategory()));
        categoryCol.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(NotificationCategory category, boolean empty) {
                super.updateItem(category, empty);
                setText(empty || category == null ? null : category.getLabel());
            }
        });
        categoryCol.setPrefWidth(160);

        TableColumn<Notification, String> titleCol = new TableColumn<>("Titre");
        titleCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getTitle()));
        titleCol.setPrefWidth(220);

        TableColumn<Notification, String> messageCol = new TableColumn<>("Message");
        messageCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().getMessage()));
        messageCol.setPrefWidth(420);

        TableColumn<Notification, Boolean> readCol = new TableColumn<>("Etat");
        readCol.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().isRead()));
        readCol.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(Boolean read, boolean empty) {
                super.updateItem(read, empty);
                if (empty || read == null) {
                    setText(null);
                    setGraphic(null);
                } else {
                    setText(null);
                    setGraphic(UiUtils.badge(read ? "Lue" : "Non lue",
                            read ? "badge-ok" : "badge-warn"));
                }
            }
        });
        readCol.setPrefWidth(100);

        table.getColumns().addAll(dateCol, categoryCol, titleCol, messageCol, readCol);
        table.setItems(filtered);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(new Label("Aucune notification."));
        table.getStyleClass().add("data-table");

        table.setRowFactory(view -> {
            TableRow<Notification> row = new TableRow<>();
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && !row.isEmpty() && !row.getItem().isRead()) {
                    markRead(row.getItem());
                }
            });
            return row;
        });
    }

    @Override
    public void refresh() {
        UiUtils.setVisibleManaged(errorLabel, false);
        Fx.run(() -> new NotificationData(restClient.getNotifications(), restClient.getUnreadCount()),
                data -> {
                    notifications.setAll(data.notifications());
                    filtered.setPredicate(notification -> true);
                    countLabel.setText(data.notifications().size() + " notification(s)");
                    unreadLabel.setText(data.unread() > 0
                            ? data.unread() + " non lue(s)" : "Tout est lu");
                },
                this::fail);
    }

    private void markSelectedRead() {
        Notification selected = table.getSelectionModel().getSelectedItem();
        if (selected != null) {
            markRead(selected);
        }
    }

    private void markRead(Notification notification) {
        if (notification.isRead()) {
            return;
        }
        Fx.runVoid(() -> restClient.markNotificationRead(notification.getId()),
                () -> mainView.refreshAll(), this::fail);
    }

    private void markAllRead() {
        Fx.run(restClient::markAllNotificationsRead,
                remaining -> {
                    UiUtils.info("Notifications", remaining == 0
                            ? "Toutes les notifications sont marquees comme lues."
                            : remaining + " notification(s) restent non lues.");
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
        return "Notifications";
    }

    @Override
    public String subtitle() {
        return "Demandes, decisions et annulations conservees dans SQLite";
    }

    private record NotificationData(java.util.List<Notification> notifications, long unread) {
    }
}
