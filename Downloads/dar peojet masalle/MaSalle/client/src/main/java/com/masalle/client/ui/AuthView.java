package com.masalle.client.ui;

import com.masalle.client.api.RestClient;
import com.masalle.client.api.SoapClient;
import com.masalle.dto.UserView;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import java.util.function.Consumer;

/**
 * Conteneur d'authentification : bascule entre connexion et inscription sans
 * recrer la scene JavaFX.
 */
public class AuthView {
    private final StackPane root = new StackPane();
    private final LoginView loginView;
    private final RegisterView registerView;

    public AuthView(RestClient restClient, SoapClient soapClient, Consumer<UserView> onAuthenticated) {
        root.getStyleClass().add("auth-root");

        loginView = new LoginView(restClient, this::showRegister, onAuthenticated);
        registerView = new RegisterView(restClient, this::showLogin, onAuthenticated);

        StackPane card = new StackPane(loginView.getNode(), registerView.getNode());
        card.setAlignment(Pos.CENTER);
        StackPane.setAlignment(card, Pos.CENTER);
        root.getChildren().add(card);

        showLogin();
    }

    private void showLogin() {
        setVisible(loginView.getNode(), true);
        setVisible(registerView.getNode(), false);
    }

    private void showRegister() {
        setVisible(loginView.getNode(), false);
        setVisible(registerView.getNode(), true);
    }

    private void setVisible(Node node, boolean visible) {
        node.setVisible(visible);
        node.setManaged(visible);
    }

    public Parent getRoot() {
        return root;
    }
}
