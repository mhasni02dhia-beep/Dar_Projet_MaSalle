package com.masalle.client.ui;

import com.masalle.dto.RoomRequest;
import com.masalle.model.Room;
import com.masalle.model.RoomStatus;
import com.masalle.model.RoomType;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.stage.Modality;
import javafx.stage.Window;

import java.util.ArrayList;
import java.util.List;

/**
 * Formulaire d'ajout / modification d'une salle.
 * Le resultat est un RoomRequest envoye ensuite par RestClient.
 */
public class RoomFormDialog extends Dialog<RoomRequest> {
    private final TextField nameField = new TextField();
    private final ComboBox<RoomType> typeCombo = new ComboBox<>();
    private final TextField locationField = new TextField();
    private final TextField equipmentField = new TextField();
    private final ComboBox<RoomStatus> statusCombo = new ComboBox<>();
    private final TextField capacityField = new TextField();
    private final Label errorLabel = new Label();

    public RoomFormDialog(Window owner, Room existing) {
        initOwner(owner);
        initModality(Modality.WINDOW_MODAL);
        setTitle(existing == null ? "Ajouter une salle" : "Modifier une salle");
        setHeaderText(existing == null
                ? "Nouvelle salle\nRenseignez les caracteristiques de la salle."
                : "Modification de " + existing.getName());

        ButtonType save = new ButtonType(existing == null ? "Ajouter" : "Enregistrer",
                ButtonBar.ButtonData.OK_DONE);
        getDialogPane().getButtonTypes().addAll(save, ButtonType.CANCEL);
        getDialogPane().setPrefWidth(560);

        typeCombo.getItems().setAll(RoomType.values());
        statusCombo.getItems().setAll(RoomStatus.values());
        typeCombo.setMaxWidth(Double.MAX_VALUE);
        statusCombo.setMaxWidth(Double.MAX_VALUE);

        nameField.setPromptText("Ex. Salle B204");
        locationField.setPromptText("Ex. Batiment B - 2eme etage");
        equipmentField.setPromptText("Ex. Ecran, visioconference");
        capacityField.setPromptText("Ex. 20");

        GridPane grid = new GridPane();
        grid.getStyleClass().add("form-grid");
        grid.setHgap(12);
        grid.setVgap(12);
        grid.setPadding(new Insets(8, 4, 4, 4));

        addRow(grid, 0, "Nom *", nameField);
        addRow(grid, 1, "Type *", typeCombo);
        addRow(grid, 2, "Localisation *", locationField);
        addRow(grid, 3, "Equipement", equipmentField);
        addRow(grid, 4, "Statut *", statusCombo);
        addRow(grid, 5, "Capacite *", capacityField);

        errorLabel.getStyleClass().add("error-label");
        errorLabel.setWrapText(true);
        UiUtils.setVisibleManaged(errorLabel, false);
        grid.add(errorLabel, 0, 6, 2, 1);

        getDialogPane().setContent(grid);
        UiUtils.styleDialog(this);

        if (existing == null) {
            typeCombo.setValue(RoomType.MEETING_ROOM);
            statusCombo.setValue(RoomStatus.AVAILABLE);
            capacityField.setText("20");
        } else {
            nameField.setText(existing.getName());
            typeCombo.setValue(existing.getRoomType());
            locationField.setText(existing.getLocation());
            equipmentField.setText(existing.getEquipment());
            statusCombo.setValue(existing.getStatus());
            capacityField.setText(String.valueOf(existing.getCapacity()));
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
        Platform.runLater(nameField::requestFocus);
    }

    private void addRow(GridPane grid, int row, String labelText, javafx.scene.Node control) {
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
        String name = nameField.getText() == null ? "" : nameField.getText().trim();
        if (name.length() < 2 || name.length() > 80) {
            errors.add("Le nom doit contenir entre 2 et 80 caracteres.");
        }
        if (typeCombo.getValue() == null) {
            errors.add("Le type de salle est obligatoire.");
        }
        String location = locationField.getText() == null ? "" : locationField.getText().trim();
        if (location.length() < 2 || location.length() > 120) {
            errors.add("La localisation doit contenir entre 2 et 120 caracteres.");
        }
        if (statusCombo.getValue() == null) {
            errors.add("Le statut est obligatoire.");
        }
        String capacityText = capacityField.getText() == null ? "" : capacityField.getText().trim();
        try {
            int capacity = Integer.parseInt(capacityText);
            if (capacity < 1 || capacity > 1000) {
                errors.add("La capacite doit etre comprise entre 1 et 1000.");
            }
        } catch (NumberFormatException ex) {
            errors.add("La capacite doit etre un nombre entier.");
        }
        if (equipmentField.getText() != null && equipmentField.getText().trim().length() > 255) {
            errors.add("L'equipement ne doit pas depasser 255 caracteres.");
        }
        return errors;
    }

    private RoomRequest buildRequest() {
        RoomRequest request = new RoomRequest();
        request.setName(nameField.getText().trim());
        request.setRoomType(typeCombo.getValue());
        request.setLocation(locationField.getText().trim());
        request.setEquipment(equipmentField.getText() == null ? "" : equipmentField.getText().trim());
        request.setStatus(statusCombo.getValue());
        request.setCapacity(Integer.parseInt(capacityField.getText().trim()));
        return request;
    }
}
