package com.masalle.client.ui;

import com.masalle.chat.ChatConversation;
import com.masalle.chat.ChatMessage;
import com.masalle.client.api.RestClient;
import com.masalle.model.User;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

import java.util.List;

/**
 * Section « Chat » temps reel.
 *
 * Conversations privees (2 utilisateurs) et conversations liees a une
 * reservation ; historique persiste SQLite ; envoi + reception via REST + JMS
 * (Apache ActiveMQ Artemis). Tous les appels reseau sont hors du thread
 * JavaFX ; les actualisations temps reel sont appliquees via
 * {@link Platform#runLater}. Un message d'erreur s'affiche si un service est
 * indisponible ; le broker JMS indisponible n'empeche pas la lecture de
 * l'historique persiste.
 */
public class ChatView implements MaSalleView {

    private final RestClient restClient;
    private final long currentUserId;

    private final BorderPane root = new BorderPane();
    private final ObservableList<ChatConversation> conversations = FXCollections.observableArrayList();
    private final ListView<ChatConversation> conversationList = new ListView<>(conversations);
    private final VBox messageBox = new VBox(6);
    private final ScrollPane messageScroll = new ScrollPane(messageBox);
    private final TextArea input = new TextArea();
    private final Label errorLabel = new Label();
    private final Label statusLabel = new Label("JMS : verification...");
    private final ComboBox<User> newChatTarget = new ComboBox<>();

    private ChatConversation selected;
    private long messageReloadSequence;
    /** Vrai pendant le remplacement de la liste : le listener ne doit pas relancer un chargement. */
    private boolean updatingConversationList;

    public ChatView(RestClient restClient, long currentUserId) {
        this.restClient = restClient;
        this.currentUserId = currentUserId;
        build();
    }

    private void build() {
        root.getStyleClass().add("view");

        Label title = new Label("Chat");
        title.getStyleClass().add("card-heading");

        // Nouvelle conversation privee
        newChatTarget.setMaxWidth(Double.MAX_VALUE);
        newChatTarget.setConverter(new StringConverter<>() {
            @Override
            public String toString(User u) {
                return u == null ? "" : u.getFullName() + " (" + u.getEmail() + ")";
            }

            @Override
            public User fromString(String s) {
                return null;
            }
        });
        Button startChat = new Button("Discuter");
        startChat.setOnAction(e -> startPrivateChat());
        HBox newChatRow = new HBox(8, newChatTarget, startChat);
        HBox.setHgrow(newChatTarget, Priority.ALWAYS);

        conversationList.setCellFactory(lv -> new javafx.scene.control.ListCell<>() {
            @Override
            protected void updateItem(ChatConversation item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                } else {
                    String label = "BOOKING".equals(item.type())
                            ? "Reservation #" + item.bookingId() : "Prive";
                    String unread = item.unreadCount() > 0 ? " (" + item.unreadCount() + ")" : "";
                    setText(label + unread + (item.lastMessagePreview() != null
                            ? "\n" + truncate(item.lastMessagePreview(), 40) : ""));
                }
            }
        });
        conversationList.getSelectionModel().selectedItemProperty().addListener((o, old, sel) -> {
            if (updatingConversationList) {
                return;
            }
            selected = sel;
            if (sel != null) {
                openConversation(sel);
            }
        });
        conversationList.setPrefWidth(260);

        VBox left = new VBox(8, title, newChatRow, conversationList);
        VBox.setVgrow(conversationList, Priority.ALWAYS);
        left.setPadding(new Insets(8));
        left.getStyleClass().add("card-table");

        messageBox.setPadding(new Insets(8));
        messageScroll.setFitToWidth(true);
        VBox.setVgrow(messageScroll, Priority.ALWAYS);

        input.setPromptText("Votre message...");
        input.setPrefRowCount(3);
        Button send = new Button("Envoyer");
        send.getStyleClass().add("primary");
        send.setOnAction(e -> sendMessage());
        HBox sendRow = new HBox(8, input, send);
        HBox.setHgrow(input, Priority.ALWAYS);

        statusLabel.getStyleClass().add("muted");
        errorLabel.getStyleClass().add("error-label");
        errorLabel.setWrapText(true);

        VBox center = new VBox(8, messageScroll, sendRow, statusLabel, errorLabel);
        VBox.setVgrow(messageScroll, Priority.ALWAYS);
        center.setPadding(new Insets(8));

        root.setLeft(left);
        root.setCenter(center);
    }

    /** Recoit un message temps reel (JMS). A appeler depuis n'importe quel thread. */
    public void onIncomingMessage(ChatMessage message) {
        Platform.runLater(() -> {
            long incomingConversationId = message == null ? 0L : message.conversationId();
            // Recharger la conversation ouverte si le message lui est destine ;
            // les anciens messages sans conversationId rafraichissent aussi.
            if (selected != null
                    && (incomingConversationId <= 0 || incomingConversationId == selected.id())) {
                reloadMessages(selected.id());
            }
            refresh();
        });
    }

    public void setJmsStatus(boolean up, String detail) {
        Platform.runLater(() -> {
            statusLabel.setText("JMS : " + (up ? "connecte" : "indisponible")
                    + (detail == null || detail.isBlank() ? "" : " - " + detail));
        });
    }

    @Override
    public void refresh() {
        Fx.run(() -> {
            List<ChatConversation> convs = restClient.getChatConversations();
            List<User> users = restClient.getChatUsers();
            return new Object[]{convs, users};
        }, result -> {
            @SuppressWarnings("unchecked")
            List<ChatConversation> convs = (List<ChatConversation>) result[0];
            @SuppressWarnings("unchecked")
            List<User> users = (List<User>) result[1];
            applyConversations(convs);
            newChatTarget.getItems().setAll(users);
            clearError();
        }, this::fail);
    }

    /**
     * Remplace la liste des conversations en CONSERVANT la conversation
     * selectionnee (par identifiant). Sans cela, chaque rafraichissement
     * periodique ou reception JMS vidait la selection et le bouton Envoyer
     * repondait « selectionne une conversation ».
     */
    private void applyConversations(List<ChatConversation> convs) {
        Long selectedId = selected == null ? null : selected.id();
        ChatConversation match = selectedId == null ? null : convs.stream()
                .filter(c -> c.id() == selectedId).findFirst().orElse(null);
        updatingConversationList = true;
        try {
            conversations.setAll(convs);
            if (match != null) {
                selected = match;
                conversationList.getSelectionModel().select(match);
            } else {
                selected = null;
                conversationList.getSelectionModel().clearSelection();
            }
        } finally {
            updatingConversationList = false;
        }
    }

    private void selectConversation(ChatConversation conversation, boolean loadMessages) {
        updatingConversationList = true;
        try {
            selected = conversation;
            conversationList.getSelectionModel().select(conversation);
        } finally {
            updatingConversationList = false;
        }
        if (loadMessages) {
            reloadMessages(conversation.id());
        }
    }

    private void startPrivateChat() {
        User target = newChatTarget.getValue();
        if (target == null || target.getId() == null) {
            errorLabel.setText("Chat indisponible : choisis un contact dans la liste.");
            return;
        }
        // Tout le travail reseau hors du thread JavaFX. On recupere la
        // conversation, on la charge, puis on la selectionne en une seule fois.
        Fx.run(() -> {
            long conversationId = restClient.openPrivateChat(target.getId());
            restClient.markChatRead(conversationId);
            List<ChatConversation> convs = restClient.getChatConversations();
            return new Object[]{conversationId, convs};
        }, result -> {
            long conversationId = (Long) result[0];
            @SuppressWarnings("unchecked")
            List<ChatConversation> convs = (List<ChatConversation>) result[1];
            applyConversations(convs);
            ChatConversation opened = convs.stream()
                    .filter(c -> c.id() == conversationId).findFirst().orElse(null);
            if (opened != null) {
                selectConversation(opened, true);
                clearError();
            } else {
                fail(new IllegalStateException("conversation introuvable apres ouverture"));
            }
        }, this::fail);
    }

    private void openConversation(ChatConversation conversation) {
        reloadMessages(conversation.id());
        Fx.run(() -> {
            restClient.markChatRead(conversation.id());
            return null;
        }, ignored -> refresh(), ignored -> {
        });
    }

    private void reloadMessages(long conversationId) {
        long requestId = ++messageReloadSequence;
        Fx.run(() -> restClient.getChatMessages(conversationId), messages -> {
            // Une reponse async ancienne ne doit jamais ecraser un rendu plus recent.
            if (requestId != messageReloadSequence) {
                return;
            }
            if (selected != null && selected.id() != conversationId) {
                return;
            }
            renderMessages(messages);
            clearError();
        }, throwable -> {
            if (requestId == messageReloadSequence) {
                fail(throwable);
            }
        });
    }

    private void renderMessages(List<ChatMessage> messages) {
        messageBox.getChildren().clear();
        for (ChatMessage m : messages) {
            messageBox.getChildren().add(renderMessage(m));
        }
    }

    private Node renderMessage(ChatMessage m) {
        boolean mine = m.senderId() == currentUserId;
        Label body = new Label(m.body());
        body.setWrapText(true);
        body.getStyleClass().add("chat-bubble");
        body.getStyleClass().add(mine ? "chat-mine" : "chat-theirs");
        Label meta = new Label(m.senderName() + " - " + (m.sentAt() == null ? "" : m.sentAt().replace('T', ' ')));
        meta.getStyleClass().add("muted");
        VBox box = new VBox(2, meta, body);
        box.setAlignment(mine ? Pos.CENTER_RIGHT : Pos.CENTER_LEFT);
        return box;
    }

    private void sendMessage() {
        String content = input.getText();
        if (content == null || content.isBlank()) {
            return;
        }
        if (selected == null) {
            errorLabel.setText("Chat indisponible : selectionne une conversation.");
            return;
        }
        long conversationId = selected.id();
        String contentToSend = content.trim();
        Fx.run(() -> restClient.sendChatMessage(conversationId, contentToSend), sent -> {
            // Ne pas effacer une eventuelle saisie commencee pendant l'envoi.
            if (contentToSend.equals(input.getText().trim())) {
                input.clear();
            }
            reloadMessages(conversationId);
            refresh();
        }, throwable -> {
            fail(throwable); // le contenu reste dans la zone de saisie pour reessayer
            if (input.getText().isBlank()) {
                input.setText(content);
            }
        });
    }

    private void fail(Throwable throwable) {
        String message = "Chat indisponible : " + LoginView.message(throwable);
        errorLabel.setText(message);
        System.err.println(message);
    }

    private void clearError() {
        errorLabel.setText("");
    }

    private static String truncate(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max) + "...";
    }

    @Override
    public Node getNode() {
        return root;
    }

    @Override
    public String title() {
        return "Chat";
    }

    @Override
    public String subtitle() {
        return "Messagerie privee en temps reel (JMS)";
    }
}
