package com.masalle.client.ui;

import javafx.scene.Node;

/**
 * Contrat minimal commun aux trois ecrans principaux.
 */
public interface MaSalleView {
    Node getNode();

    void refresh();

    String title();

    String subtitle();
}
