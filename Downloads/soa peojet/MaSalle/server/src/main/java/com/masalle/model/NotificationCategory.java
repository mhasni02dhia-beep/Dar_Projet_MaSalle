package com.masalle.model;

/**
 * Categorie fonctionnelle d'une notification persistee.
 */
public enum NotificationCategory {
    BOOKING_REQUEST("Demande de reservation"),
    BOOKING_ACCEPTED("Demande acceptee"),
    BOOKING_REFUSED("Demande refusee"),
    BOOKING_CANCELLED("Reservation annulee"),
    ROOM("Salle"),
    ACCOUNT("Compte"),
    SYSTEM("Systeme"),
    /** Categorie 2 : message de chat recu. */
    CHAT_MESSAGE("Message de chat");

    private final String label;

    NotificationCategory(String label) {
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
