package com.masalle.client;

import javafx.application.Application;

/**
 * Point d'entree separe de la classe Application.
 *
 * Ce detour est necessaire avec JavaFX : lorsque le jar n'est pas sur le
 * module-path, la JVM refuse de lancer directement une sous-classe d'Application.
 * Launcher est une classe ordinaire, puis MaSalleApp demarre JavaFX.
 */
public final class Launcher {
    private Launcher() {
    }

    public static void main(String[] args) {
        Application.launch(MaSalleApp.class, args);
    }
}
