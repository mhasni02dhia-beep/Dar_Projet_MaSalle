package com.masalle.client.ui;

import com.masalle.client.api.SoapClient;
import com.masalle.dto.BookingRequest;
import com.masalle.model.Room;
import com.masalle.soap.dto.AvailabilityResult;
import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.stage.Modality;
import javafx.stage.Window;
import javafx.util.StringConverter;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Formulaire de reservation.
 *
 * Il permet de verifier la disponibilite via SOAP, puis de creer la reservation
 * soit via REST, soit via SOAP. Les deux canaux aboutissent dans la meme base.
 */
public class BookingFormDialog extends Dialog<BookingFormDialog.Result> {
    private static final String REST_CHANNEL = "REST";
    private static final String SOAP_CHANNEL = "SOAP";

    private final SoapClient soapClient;
    private final boolean requestMode;
    private final ComboBox<Room> roomCombo = new ComboBox<>();
    private final TextField titleField = new TextField();
    private final TextField organizerField = new TextField();
    private final TextField participantsField = new TextField();
    private final DatePicker startDatePicker = new DatePicker();
    private final ComboBox<String> startTimeCombo = new ComboBox<>();
    private final DatePicker endDatePicker = new DatePicker();
    private final ComboBox<String> endTimeCombo = new ComboBox<>();
    private final ComboBox<String> channelCombo = new ComboBox<>();
    private final Label capacityHint = new Label();
    private final Label availabilityLabel = new Label();
    private final Label errorLabel = new Label();

    public BookingFormDialog(Window owner, List<Room> rooms, SoapClient soapClient) {
        this(owner, rooms, soapClient, false);
    }

    /**
     * @param requestMode true pour une demande utilisateur : la creation passe
     *                    par POST /api/my/bookings et produit une demande PENDING
     *                    traitee par le proprietaire de la salle.
     */
    public BookingFormDialog(Window owner, List<Room> rooms, SoapClient soapClient, boolean requestMode) {
        this.soapClient = soapClient;
        this.requestMode = requestMode;
        initOwner(owner);
        initModality(Modality.WINDOW_MODAL);
        setTitle(requestMode ? "Nouvelle demande de reservation" : "Nouvelle reservation");
        setHeaderText(requestMode
                ? "Demander une salle\nVerification SOAP puis envoi au proprietaire."
                : "Reserver une salle\nVerification SOAP, creation REST ou SOAP.");
        getDialogPane().setPrefWidth(640);

        ButtonType save = new ButtonType(requestMode ? "Envoyer la demande" : "Reserver",
                ButtonBar.ButtonData.OK_DONE);
        getDialogPane().getButtonTypes().addAll(save, ButtonType.CANCEL);

        roomCombo.getItems().setAll(rooms);
        roomCombo.setMaxWidth(Double.MAX_VALUE);
        roomCombo.setConverter(new StringConverter<>() {
            @Override
            public String toString(Room room) {
                return room == null ? "" : room.getName() + "  (#" + room.getId()
                        + " - " + room.getCapacity() + " places)";
            }

            @Override
            public Room fromString(String string) {
                return null;
            }
        });
        roomCombo.setOnAction(event -> updateCapacityHint());

        titleField.setPromptText("Ex. Cours SOA - architecture orientee services");
        organizerField.setPromptText("Ex. Pr. Martin");
        participantsField.setPromptText("Ex. 25");
        capacityHint.getStyleClass().add("muted");

        List<String> times = buildTimeSlots();
        startTimeCombo.getItems().setAll(times);
        endTimeCombo.getItems().setAll(times);
        startTimeCombo.setValue("09:00");
        endTimeCombo.setValue("10:00");

        LocalDate tomorrow = LocalDate.now().plusDays(1);
        startDatePicker.setValue(tomorrow);
        endDatePicker.setValue(tomorrow);
        startDatePicker.setMaxWidth(Double.MAX_VALUE);
        endDatePicker.setMaxWidth(Double.MAX_VALUE);

        channelCombo.getItems().setAll(REST_CHANNEL, SOAP_CHANNEL);
        channelCombo.setValue(REST_CHANNEL);
        channelCombo.setMaxWidth(Double.MAX_VALUE);

        Button checkButton = new Button("Verifier la disponibilite (SOAP)");
        checkButton.getStyleClass().add("secondary");
        checkButton.setOnAction(event -> checkAvailability(checkButton));
        availabilityLabel.setWrapText(true);
        availabilityLabel.getStyleClass().add("availability-label");

        HBox availabilityBox = new HBox(10, checkButton, availabilityLabel);
        availabilityBox.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        availabilityBox.getStyleClass().add("availability-box");

        GridPane grid = new GridPane();
        grid.getStyleClass().add("form-grid");
        grid.setHgap(12);
        grid.setVgap(11);
        grid.setPadding(new Insets(8, 4, 4, 4));

        addRow(grid, 0, "Salle *", roomCombo);
        grid.add(capacityHint, 1, 1);
        addRow(grid, 2, "Titre *", titleField);
        addRow(grid, 3, "Organisateur *", organizerField);
        addRow(grid, 4, "Participants *", participantsField);
        addRow(grid, 5, "Debut *", dateTimeRow(startDatePicker, startTimeCombo));
        addRow(grid, 6, "Fin *", dateTimeRow(endDatePicker, endTimeCombo));
        int row = 7;
        if (!requestMode) {
            addRow(grid, row++, "Canal de creation", channelCombo);
        }
        grid.add(availabilityBox, 0, row++, 2, 1);

        errorLabel.getStyleClass().add("error-label");
        errorLabel.setWrapText(true);
        UiUtils.setVisibleManaged(errorLabel, false);
        grid.add(errorLabel, 0, row++, 2, 1);

        Label help = new Label(requestMode
                ? "La demande est envoyee au proprietaire de la salle. Elle ne bloque pas le creneau "
                + "tant qu'elle n'a pas ete acceptee."
                : "La verification passe par SOAP. La creation utilise le canal choisi "
                + "et aboutit dans la meme base SQLite.");
        help.getStyleClass().add("muted");
        help.setWrapText(true);
        grid.add(help, 0, row, 2, 1);

        getDialogPane().setContent(grid);
        UiUtils.styleDialog(this);

        if (!rooms.isEmpty()) {
            roomCombo.setValue(rooms.get(0));
        }
        updateCapacityHint();

        Button saveButton = (Button) getDialogPane().lookupButton(save);
        saveButton.addEventFilter(ActionEvent.ACTION, event -> {
            List<String> errors = validateForm();
            if (!errors.isEmpty()) {
                errorLabel.setText(String.join("\n", errors));
                UiUtils.setVisibleManaged(errorLabel, true);
                event.consume();
            }
        });

        setResultConverter(button -> button == save ? buildResult() : null);
        Platform.runLater(roomCombo::requestFocus);
    }

    private Node dateTimeRow(DatePicker datePicker, ComboBox<String> timeCombo) {
        HBox box = new HBox(8, datePicker, timeCombo);
        box.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        HBox.setHgrow(datePicker, javafx.scene.layout.Priority.ALWAYS);
        datePicker.setPrefWidth(240);
        timeCombo.setPrefWidth(95);
        return box;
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

    private void updateCapacityHint() {
        Room room = roomCombo.getValue();
        if (room == null) {
            capacityHint.setText("Aucune salle selectionnee.");
            return;
        }
        capacityHint.setText("Capacite maximale : " + room.getCapacity() + " places.");
        try {
            int participants = Integer.parseInt(participantsField.getText().trim());
            if (participants > room.getCapacity()) {
                participantsField.setText(String.valueOf(room.getCapacity()));
            }
        } catch (NumberFormatException ignored) {
            // Le champ est libre : la validation donnera le message adapte.
        }
    }

    private List<String> validateForm() {
        Integer participants = parseParticipants();
        List<String> errors = new ArrayList<>(BookingFormValidator.validate(
                roomCombo.getValue(), titleField.getText(), organizerField.getText(), participants,
                startDatePicker.getValue(), startTimeCombo.getValue(),
                endDatePicker.getValue(), endTimeCombo.getValue()));
        if (participants == null && !participantsField.getText().isBlank()) {
            errors.add("Le nombre de participants doit etre un entier.");
        }
        return errors;
    }

    private Integer parseParticipants() {
        try {
            return Integer.valueOf(participantsField.getText().trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private void checkAvailability(Button button) {
        Room room = roomCombo.getValue();
        if (room == null) {
            UiUtils.warning("Salle manquante", "Selectionnez d'abord une salle.");
            return;
        }
        LocalDate startDate = startDatePicker.getValue();
        LocalDate endDate = endDatePicker.getValue();
        String startTime = startTimeCombo.getValue();
        String endTime = endTimeCombo.getValue();
        if (startDate == null || endDate == null || startTime == null || endTime == null) {
            UiUtils.warning("Creneau incomplet", "Renseignez les dates et les heures de debut et de fin.");
            return;
        }
        final String startIso;
        final String endIso;
        try {
            LocalDateTime start = BookingFormValidator.combine(startDate, startTime);
            LocalDateTime end = BookingFormValidator.combine(endDate, endTime);
            if (!end.isAfter(start)) {
                UiUtils.warning("Creneau invalide", "La fin doit etre posterieure au debut.");
                return;
            }
            startIso = BookingFormValidator.toIso(startDate, startTime);
            endIso = BookingFormValidator.toIso(endDate, endTime);
        } catch (RuntimeException ex) {
            UiUtils.warning("Creneau invalide", "Verifiez les dates et les heures.");
            return;
        }

        button.setDisable(true);
        availabilityLabel.setText("Verification SOAP en cours...");
        availabilityLabel.getStyleClass().removeAll("success-label", "error-label");
        Fx.run(() -> soapClient.checkAvailability(room.getId(), startIso, endIso), result -> {
            applyAvailability(result);
            button.setDisable(false);
        }, error -> {
            availabilityLabel.setText("SOAP indisponible : " + error.getMessage());
            availabilityLabel.getStyleClass().removeAll("success-label");
            availabilityLabel.getStyleClass().add("error-label");
            button.setDisable(false);
        });
    }

    private void applyAvailability(AvailabilityResult result) {
        String text = result.getMessage() == null ? "" : result.getMessage();
        if (result.isAvailable()) {
            text = "Disponible. " + text;
        } else {
            text = "Indisponible. " + text;
        }
        availabilityLabel.setText(text);
        availabilityLabel.getStyleClass().removeAll("success-label", "error-label");
        availabilityLabel.getStyleClass().add(result.isAvailable() ? "success-label" : "error-label");
    }

    private Result buildResult() {
        Room room = roomCombo.getValue();
        BookingRequest request = new BookingRequest();
        request.setRoomId(room.getId());
        request.setTitle(titleField.getText().trim());
        request.setOrganizer(organizerField.getText().trim());
        request.setParticipants(Integer.parseInt(participantsField.getText().trim()));
        request.setStartDateTime(BookingFormValidator.toIso(startDatePicker.getValue(), startTimeCombo.getValue()));
        request.setEndDateTime(BookingFormValidator.toIso(endDatePicker.getValue(), endTimeCombo.getValue()));
        return new Result(request, requestMode ? "REQUEST" : channelCombo.getValue());
    }

    private List<String> buildTimeSlots() {
        List<String> slots = new ArrayList<>();
        for (int hour = 7; hour <= 21; hour++) {
            slots.add(String.format("%02d:00", hour));
            if (hour < 21) {
                slots.add(String.format("%02d:30", hour));
            }
        }
        return slots;
    }

    public record Result(BookingRequest request, String channel) {
    }
}
