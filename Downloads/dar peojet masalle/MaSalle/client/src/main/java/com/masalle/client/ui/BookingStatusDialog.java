package com.masalle.client.ui;

import com.masalle.dto.StatusUpdateRequest;
import com.masalle.model.Booking;
import com.masalle.model.BookingStatus;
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

/**
 * Dialogue ADMIN permettant de forcer le statut d'une reservation avec un
 * commentaire de decision optionnel.
 */
public class BookingStatusDialog extends Dialog<StatusUpdateRequest> {
    private final ComboBox<BookingStatus> statusCombo = new ComboBox<>();
    private final TextField commentField = new TextField();
    private final Label errorLabel = new Label();

    public BookingStatusDialog(Window owner, Booking booking) {
        initOwner(owner);
        initModality(Modality.WINDOW_MODAL);
        setTitle("Changer le statut");
        setHeaderText("Reservation #" + booking.getId() + " - " + booking.getRoomName()
                + "\nStatut actuel : " + (booking.getStatus() == null
                ? "inconnu" : booking.getStatus().getLabel()));
        getDialogPane().setPrefWidth(480);

        ButtonType save = new ButtonType("Appliquer", ButtonBar.ButtonData.OK_DONE);
        getDialogPane().getButtonTypes().addAll(save, ButtonType.CANCEL);

        statusCombo.getItems().setAll(BookingStatus.values());
        statusCombo.setValue(booking.getStatus());
        statusCombo.setMaxWidth(Double.MAX_VALUE);
        commentField.setPromptText("Commentaire (optionnel)");
        commentField.setMaxWidth(Double.MAX_VALUE);

        GridPane grid = new GridPane();
        grid.getStyleClass().add("form-grid");
        grid.setHgap(12);
        grid.setVgap(12);
        grid.setPadding(new Insets(8, 4, 4, 4));

        Label statusLabel = new Label("Nouveau statut *");
        statusLabel.getStyleClass().add("field-label");
        grid.add(statusLabel, 0, 0);
        grid.add(statusCombo, 1, 0);

        Label commentLabel = new Label("Commentaire");
        commentLabel.getStyleClass().add("field-label");
        grid.add(commentLabel, 0, 1);
        grid.add(commentField, 1, 1);

        errorLabel.getStyleClass().add("error-label");
        errorLabel.setWrapText(true);
        UiUtils.setVisibleManaged(errorLabel, false);
        grid.add(errorLabel, 0, 2, 2, 1);

        Label help = new Label("Le serveur applique les regles metier : une reservation acceptee "
                + "ne peut pas etre remise en attente, et un creneau deja pris reste protege.");
        help.getStyleClass().add("muted");
        help.setWrapText(true);
        grid.add(help, 0, 3, 2, 1);

        getDialogPane().setContent(grid);
        UiUtils.styleDialog(this);

        Button saveButton = (Button) getDialogPane().lookupButton(save);
        saveButton.addEventFilter(ActionEvent.ACTION, event -> {
            if (statusCombo.getValue() == null) {
                errorLabel.setText("Choisissez un statut.");
                UiUtils.setVisibleManaged(errorLabel, true);
                event.consume();
            }
        });

        setResultConverter(button -> {
            if (button != save) {
                return null;
            }
            StatusUpdateRequest request = new StatusUpdateRequest();
            request.setStatus(statusCombo.getValue());
            request.setComment(commentField.getText() == null || commentField.getText().isBlank()
                    ? null : commentField.getText().trim());
            return request;
        });
    }
}
