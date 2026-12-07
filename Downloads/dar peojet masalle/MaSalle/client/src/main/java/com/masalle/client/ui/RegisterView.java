package com.masalle.client.ui;

import com.masalle.client.api.RestClient;
import com.masalle.dto.RegisterRequest;
import com.masalle.model.Role;
import com.masalle.dto.UserView;
import javafx.collections.FXCollections;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;

import java.util.function.Consumer;

/**
 * Ecran d'inscription. Seuls les roles USER et OWNER sont proposes : ADMIN ne
 * peut jamais etre obtenu par auto-promotion, le serveur refuse cette valeur.
 */
public class RegisterView {
    private final RestClient restClient;
    private final Runnable onBack;
    private final Consumer<UserView> onAuthenticated;

    private final VBox root = new VBox(12);
    private final TextField firstNameField = new TextField();
    private final TextField lastNameField = new TextField();
    private final TextField emailField = new TextField();
    private final TextField phoneField = new TextField();
    private final PasswordField passwordField = new PasswordField();
    private final ComboBox<Role> roleCombo = new ComboBox<>();
    private final Label errorLabel = new Label();
    private final Button createButton = new Button("Creer mon compte");

    public RegisterView(RestClient restClient, Runnable onBack, Consumer<UserView> onAuthenticated) {
        this.restClient = restClient;
        this.onBack = onBack;
        this.onAuthenticated = onAuthenticated;
        build();
    }

    private void build() {
        root.getStyleClass().addAll("card", "auth-card");
        root.setMaxWidth(460);

        Label brand = new Label("MaSalle");
        brand.getStyleClass().add("auth-brand");
        Label title = new Label("Creer un compte");
        title.getStyleClass().add("auth-title");
        Label subtitle = new Label("Un compte utilisateur permet de demander des salles. "
                + "Un compte proprietaire permet de gerer vos salles et les demandes.");
        subtitle.getStyleClass().add("auth-subtitle");
        subtitle.setWrapText(true);

        roleCombo.setItems(FXCollections.observableArrayList(Role.USER, Role.OWNER));
        roleCombo.setValue(Role.USER);
        roleCombo.setMaxWidth(Double.MAX_VALUE);
        roleCombo.setConverter(new StringConverter<>() {
            @Override
            public String toString(Role role) {
                return role == null ? "" : role.getLabel();
            }

            @Override
            public Role fromString(String string) {
                return null;
            }
        });

        configure(firstNameField, "Prenom");
        configure(lastNameField, "Nom");
        configure(emailField, "vous@exemple.fr");
        configure(phoneField, "Telephone (optionnel)");
        configure(passwordField, "8 caracteres minimum");

        createButton.getStyleClass().add("primary");
        createButton.setMaxWidth(Double.MAX_VALUE);
        createButton.setDefaultButton(true);
        createButton.setOnAction(event -> submit());

        errorLabel.getStyleClass().add("error-label");
        errorLabel.setWrapText(true);
        UiUtils.setVisibleManaged(errorLabel, false);

        Hyperlink backLink = new Hyperlink("Deja un compte ? Se connecter");
        backLink.setOnAction(event -> onBack.run());
        HBox backBox = new HBox(backLink);
        backBox.setAlignment(Pos.CENTER_LEFT);

        root.getChildren().addAll(brand, title, subtitle,
                label("Prenom *"), firstNameField,
                label("Nom *"), lastNameField,
                label("Email *"), emailField,
                label("Telephone"), phoneField,
                label("Mot de passe *"), passwordField,
                label("Je souhaite etre *"), roleCombo,
                errorLabel, createButton, backBox);
    }

    private void configure(TextField field, String prompt) {
        field.setPromptText(prompt);
        field.setMaxWidth(Double.MAX_VALUE);
    }

    private Label label(String text) {
        Label label = new Label(text);
        label.getStyleClass().add("field-label");
        return label;
    }

    private void submit() {
        RegisterRequest request = new RegisterRequest();
        request.setFirstName(firstNameField.getText());
        request.setLastName(lastNameField.getText());
        request.setEmail(emailField.getText());
        request.setPhone(phoneField.getText());
        request.setPassword(passwordField.getText());
        request.setRole(roleCombo.getValue());

        if (request.getFirstName() == null || request.getFirstName().isBlank()
                || request.getLastName() == null || request.getLastName().isBlank()
                || request.getEmail() == null || request.getEmail().isBlank()
                || request.getPassword() == null || request.getPassword().isBlank()) {
            showError("Les champs marques d'une etoile sont obligatoires.");
            return;
        }

        setBusy(true);
        Fx.run(() -> restClient.register(request),
                auth -> {
                    setBusy(false);
                    onAuthenticated.accept(auth.getUser());
                },
                error -> {
                    setBusy(false);
                    showError(LoginView.message(error));
                });
    }

    private void setBusy(boolean busy) {
        createButton.setDisable(busy);
        createButton.setText(busy ? "Creation..." : "Creer mon compte");
    }

    private void showError(String message) {
        errorLabel.setText(message);
        UiUtils.setVisibleManaged(errorLabel, true);
    }

    public Node getNode() {
        return root;
    }
}
