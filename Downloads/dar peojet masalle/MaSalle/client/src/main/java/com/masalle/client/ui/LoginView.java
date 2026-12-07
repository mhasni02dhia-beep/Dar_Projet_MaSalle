package com.masalle.client.ui;

import com.masalle.client.api.RestClient;
import com.masalle.dto.LoginRequest;
import com.masalle.dto.UserView;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.function.Consumer;

/**
 * Ecran de connexion. Le mot de passe est verifie uniquement par le serveur
 * (PBKDF2) : aucun mot de passe n'est stocke ni compare dans le client.
 */
public class LoginView {
    private final RestClient restClient;
    private final Consumer<UserView> onAuthenticated;
    private final Runnable onRegister;

    private final VBox root = new VBox(14);
    private final TextField emailField = new TextField();
    private final PasswordField passwordField = new PasswordField();
    private final Label errorLabel = new Label();
    private final Button loginButton = new Button("Se connecter");

    public LoginView(RestClient restClient, Runnable onRegister, Consumer<UserView> onAuthenticated) {
        this.restClient = restClient;
        this.onRegister = onRegister;
        this.onAuthenticated = onAuthenticated;
        build();
    }

    private void build() {
        root.getStyleClass().addAll("card", "auth-card");
        root.setMaxWidth(430);

        Label brand = new Label("MaSalle");
        brand.getStyleClass().add("auth-brand");
        Label title = new Label("Connexion");
        title.getStyleClass().add("auth-title");
        Label subtitle = new Label("Accedez a votre espace reservation, proprietaire ou administration.");
        subtitle.getStyleClass().add("auth-subtitle");
        subtitle.setWrapText(true);

        Label emailLabel = new Label("Email");
        emailLabel.getStyleClass().add("field-label");
        emailField.setPromptText("vous@exemple.fr");
        emailField.setMaxWidth(Double.MAX_VALUE);

        Label passwordLabel = new Label("Mot de passe");
        passwordLabel.getStyleClass().add("field-label");
        passwordField.setPromptText("Votre mot de passe");
        passwordField.setMaxWidth(Double.MAX_VALUE);

        loginButton.getStyleClass().add("primary");
        loginButton.setMaxWidth(Double.MAX_VALUE);
        loginButton.setDefaultButton(true);
        loginButton.setOnAction(event -> submit());

        errorLabel.getStyleClass().add("error-label");
        errorLabel.setWrapText(true);
        UiUtils.setVisibleManaged(errorLabel, false);

        Hyperlink registerLink = new Hyperlink("Creer un compte");
        registerLink.setOnAction(event -> onRegister.run());
        Label registerHint = new Label("Pas encore de compte ?");
        registerHint.getStyleClass().add("muted");
        Region spacer = new Region();
        HBox.setHgrow(spacer, javafx.scene.layout.Priority.ALWAYS);
        HBox registerBox = new HBox(6, registerHint, registerLink);
        registerBox.setAlignment(Pos.CENTER_LEFT);

        Label demo = new Label("Comptes de demonstration :\n"
                + "utilisateur@masalle.local / User123!\n"
                + "proprietaire@masalle.local / Owner123!\n"
                + "admin@masalle.local / Admin123!");
        demo.getStyleClass().add("auth-demo");
        demo.setWrapText(true);

        root.getChildren().addAll(brand, title, subtitle, emailLabel, emailField,
                passwordLabel, passwordField, errorLabel, loginButton, registerBox, demo);
        VBox.setMargin(loginButton, new javafx.geometry.Insets(6, 0, 0, 0));
    }

    private void submit() {
        String email = emailField.getText() == null ? "" : emailField.getText().trim();
        String password = passwordField.getText() == null ? "" : passwordField.getText();
        if (email.isBlank() || password.isBlank()) {
            showError("Renseignez votre email et votre mot de passe.");
            return;
        }
        setBusy(true);
        Fx.run(() -> restClient.login(new LoginRequest(email, password)),
                auth -> {
                    setBusy(false);
                    passwordField.clear();
                    onAuthenticated.accept(auth.getUser());
                },
                error -> {
                    setBusy(false);
                    showError(message(error));
                });
    }

    private void setBusy(boolean busy) {
        loginButton.setDisable(busy);
        loginButton.setText(busy ? "Connexion..." : "Se connecter");
    }

    private void showError(String message) {
        errorLabel.setText(message);
        UiUtils.setVisibleManaged(errorLabel, true);
    }

    static String message(Throwable throwable) {
        Throwable root = throwable;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        return root.getMessage() == null ? root.getClass().getSimpleName() : root.getMessage();
    }

    public Node getNode() {
        return root;
    }
}
