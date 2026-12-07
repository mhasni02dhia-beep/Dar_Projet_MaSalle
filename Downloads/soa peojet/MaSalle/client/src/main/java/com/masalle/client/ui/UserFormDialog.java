package com.masalle.client.ui;

import com.masalle.dto.UserAdminRequest;
import com.masalle.model.Role;
import com.masalle.model.UserStatus;
import com.masalle.dto.UserView;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.stage.Modality;
import javafx.stage.Window;

import java.util.ArrayList;
import java.util.List;

/**
 * Formulaire ADMIN de creation / modification d'un compte.
 * En modification, laisser le mot de passe vide conserve le mot de passe actuel.
 */
public class UserFormDialog extends Dialog<UserAdminRequest> {
    private final TextField firstNameField = new TextField();
    private final TextField lastNameField = new TextField();
    private final TextField emailField = new TextField();
    private final TextField phoneField = new TextField();
    private final PasswordField passwordField = new PasswordField();
    private final ComboBox<Role> roleCombo = new ComboBox<>();
    private final ComboBox<UserStatus> statusCombo = new ComboBox<>();
    private final Label errorLabel = new Label();
    private final boolean editing;

    public UserFormDialog(Window owner, UserView existing) {
        this.editing = existing != null;
        initOwner(owner);
        initModality(Modality.WINDOW_MODAL);
        setTitle(editing ? "Modifier un compte" : "Creer un compte");
        setHeaderText(editing
                ? "Modification de " + existing.getEmail()
                : "Nouveau compte\nUn mot de passe est obligatoire a la creation.");
        getDialogPane().setPrefWidth(560);

        ButtonType save = new ButtonType(editing ? "Enregistrer" : "Creer",
                ButtonBar.ButtonData.OK_DONE);
        getDialogPane().getButtonTypes().addAll(save, ButtonType.CANCEL);

        roleCombo.getItems().setAll(Role.values());
        statusCombo.getItems().setAll(UserStatus.values());
        roleCombo.setMaxWidth(Double.MAX_VALUE);
        statusCombo.setMaxWidth(Double.MAX_VALUE);

        firstNameField.setPromptText("Prenom");
        lastNameField.setPromptText("Nom");
        emailField.setPromptText("vous@exemple.fr");
        phoneField.setPromptText("Telephone (optionnel)");
        passwordField.setPromptText(editing
                ? "Laisser vide pour conserver le mot de passe"
                : "8 caracteres minimum");

        GridPane grid = new GridPane();
        grid.getStyleClass().add("form-grid");
        grid.setHgap(12);
        grid.setVgap(12);
        grid.setPadding(new Insets(8, 4, 4, 4));

        addRow(grid, 0, "Prenom *", firstNameField);
        addRow(grid, 1, "Nom *", lastNameField);
        addRow(grid, 2, "Email *", emailField);
        addRow(grid, 3, "Telephone", phoneField);
        addRow(grid, 4, "Mot de passe" + (editing ? "" : " *"), passwordField);
        addRow(grid, 5, "Role *", roleCombo);
        addRow(grid, 6, "Statut *", statusCombo);

        errorLabel.getStyleClass().add("error-label");
        errorLabel.setWrapText(true);
        UiUtils.setVisibleManaged(errorLabel, false);
        grid.add(errorLabel, 0, 7, 2, 1);

        getDialogPane().setContent(grid);
        UiUtils.styleDialog(this);

        if (editing) {
            firstNameField.setText(existing.getFirstName());
            lastNameField.setText(existing.getLastName());
            emailField.setText(existing.getEmail());
            phoneField.setText(existing.getPhone());
            roleCombo.setValue(existing.getRole());
            statusCombo.setValue(existing.getStatus() == null ? UserStatus.ACTIVE : existing.getStatus());
        } else {
            roleCombo.setValue(Role.USER);
            statusCombo.setValue(UserStatus.ACTIVE);
        }

        Button saveButton = (Button) getDialogPane().lookupButton(save);
        saveButton.addEventFilter(ActionEvent.ACTION, event -> {
            List<String> errors = validateForm();
            if (!errors.isEmpty()) {
                errorLabel.setText(String.join("\n", errors));
                UiUtils.setVisibleManaged(errorLabel, true);
                event.consume();
            }
        });

        setResultConverter(button -> button == save ? buildRequest() : null);
        Platform.runLater(firstNameField::requestFocus);
    }

    private void addRow(GridPane grid, int row, String labelText, Node control) {
        Label label = new Label(labelText);
        label.getStyleClass().add("field-label");
        grid.add(label, 0, row);
        grid.add(control, 1, row);
        if (control instanceof TextField field) {
            field.setMaxWidth(Double.MAX_VALUE);
        }
    }

    private List<String> validateForm() {
        List<String> errors = new ArrayList<>();
        String first = text(firstNameField);
        if (first.isBlank() || first.length() > 60) {
            errors.add("Le prenom est obligatoire (60 caracteres maximum).");
        }
        String last = text(lastNameField);
        if (last.isBlank() || last.length() > 60) {
            errors.add("Le nom est obligatoire (60 caracteres maximum).");
        }
        String email = text(emailField);
        if (email.isBlank() || !email.contains("@") || email.length() > 120) {
            errors.add("L'email doit etre valide.");
        }
        String password = text(passwordField);
        if (!editing && password.isBlank()) {
            errors.add("Le mot de passe est obligatoire a la creation.");
        }
        if (!password.isBlank() && password.length() < 8) {
            errors.add("Le mot de passe doit contenir au moins 8 caracteres.");
        }
        if (roleCombo.getValue() == null) {
            errors.add("Le role est obligatoire.");
        }
        if (statusCombo.getValue() == null) {
            errors.add("Le statut est obligatoire.");
        }
        return errors;
    }

    private String text(TextField field) {
        return field.getText() == null ? "" : field.getText().trim();
    }

    private UserAdminRequest buildRequest() {
        UserAdminRequest request = new UserAdminRequest();
        request.setFirstName(text(firstNameField));
        request.setLastName(text(lastNameField));
        request.setEmail(text(emailField));
        request.setPhone(text(phoneField));
        request.setPassword(text(passwordField));
        request.setRole(roleCombo.getValue());
        request.setStatus(statusCombo.getValue());
        return request;
    }
}
