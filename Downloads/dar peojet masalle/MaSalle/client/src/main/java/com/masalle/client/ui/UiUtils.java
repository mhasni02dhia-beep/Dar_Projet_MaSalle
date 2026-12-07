package com.masalle.client.ui;

import com.masalle.client.api.ApiException;
import com.masalle.model.BookingStatus;
import com.masalle.model.RoomStatus;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.stage.Window;

import java.net.URL;
import java.util.Optional;

/**
 * Fonctions d'affichage et de style communes aux ecrans JavaFX.
 */
public final class UiUtils {
    private static final String CSS_RESOURCE = "/css/masalle.css";

    private UiUtils() {
    }

    public static String stylesheet() {
        URL resource = UiUtils.class.getResource(CSS_RESOURCE);
        if (resource == null) {
            throw new IllegalStateException("Feuille de style introuvable : " + CSS_RESOURCE);
        }
        return resource.toExternalForm();
    }

    public static void styleDialog(Dialog<?> dialog) {
        dialog.getDialogPane().getStylesheets().add(stylesheet());
        dialog.getDialogPane().getStyleClass().add("masalle-dialog");
    }

    public static void styleAlert(Alert alert) {
        alert.getDialogPane().getStylesheets().add(stylesheet());
        alert.getDialogPane().getStyleClass().add("masalle-dialog");
    }

    public static void error(Throwable throwable) {
        Throwable root = throwable;
        while (root != null && root.getCause() != null && !(root instanceof ApiException)) {
            root = root.getCause();
        }
        String message = root == null || root.getMessage() == null
                ? "Erreur inconnue." : root.getMessage();
        if (root instanceof ApiException api && api.getStatus() > 0) {
            message = message + "\n\nCode HTTP : " + api.getStatus();
        }
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("MaSalle - Erreur");
        alert.setHeaderText("L'operation n'a pas pu aboutir");
        alert.setContentText(message);
        styleAlert(alert);
        alert.showAndWait();
    }

    public static void warning(String header, String message) {
        Alert alert = new Alert(Alert.AlertType.WARNING);
        alert.setTitle("MaSalle - Validation");
        alert.setHeaderText(header);
        alert.setContentText(message);
        styleAlert(alert);
        alert.showAndWait();
    }

    public static void info(String header, String message) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("MaSalle");
        alert.setHeaderText(header);
        alert.setContentText(message);
        styleAlert(alert);
        alert.showAndWait();
    }

    public static boolean confirm(String header, String message, Window owner) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, message, ButtonType.OK, ButtonType.CANCEL);
        alert.setTitle("MaSalle - Confirmation");
        alert.setHeaderText(header);
        if (owner != null) {
            alert.initOwner(owner);
        }
        styleAlert(alert);
        Optional<ButtonType> result = alert.showAndWait();
        return result.isPresent() && result.get() == ButtonType.OK;
    }

    public static Label badge(String text, String styleClass) {
        Label label = new Label(text);
        label.getStyleClass().addAll("badge", styleClass);
        return label;
    }

    public static String roomStatusText(RoomStatus status) {
        return status == null ? "" : status.getLabel();
    }

    public static String bookingStatusText(BookingStatus status) {
        return status == null ? "" : status.getLabel();
    }

    public static String bookingStatusStyle(BookingStatus status) {
        if (status == null) {
            return "badge-cancel";
        }
        return switch (status) {
            case PENDING -> "badge-warn";
            case ACCEPTED, CONFIRMED -> "badge-ok";
            case REFUSED, CANCELLED -> "badge-cancel";
        };
    }

    public static void setVisibleManaged(Node node, boolean visible) {
        node.setVisible(visible);
        node.setManaged(visible);
    }
}
