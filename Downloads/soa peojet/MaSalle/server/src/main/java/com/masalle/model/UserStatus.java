package com.masalle.model;

/**
 * Etat d'un compte utilisateur. Un compte desactive ne peut plus se connecter
 * et ses sessions sont revoquees par le serveur.
 */
public enum UserStatus {
    ACTIVE("Actif"),
    DISABLED("Desactive");

    private final String label;

    UserStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    @Override
    public String toString() {
        return label;
    }
}
