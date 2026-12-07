package com.masalle.client.ui;

import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

/**
 * Petite carte d'indicateur reutilisee par les tableaux de bord.
 */
final class StatCard {
    private final VBox node = new VBox(4);
    private final Label valueLabel = new Label("-");

    StatCard(String title, String hint, String accentClass) {
        node.getStyleClass().addAll("stat-card", accentClass);
        Label titleLabel = new Label(title);
        titleLabel.getStyleClass().add("stat-title");
        valueLabel.getStyleClass().add("stat-value");
        Label hintLabel = new Label(hint);
        hintLabel.getStyleClass().add("stat-hint");
        hintLabel.setWrapText(true);
        node.getChildren().addAll(titleLabel, valueLabel, hintLabel);
    }

    Node getNode() {
        return node;
    }

    void setValue(long value) {
        valueLabel.setText(String.valueOf(value));
    }

    void setValue(String value) {
        valueLabel.setText(value);
    }
}
