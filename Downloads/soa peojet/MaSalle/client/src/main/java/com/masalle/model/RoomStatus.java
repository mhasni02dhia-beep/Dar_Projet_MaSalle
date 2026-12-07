package com.masalle.model;

/**
 * Statut administratif d'une salle.
 * Il ne faut pas le confondre avec la disponibilite horaire, calculee a partir
 * des reservations confirmees qui chevauchent un creneau donne.
 */
public enum RoomStatus {
    AVAILABLE("Disponible"),
    OUT_OF_SERVICE("Hors service");

    private final String label;

    RoomStatus(String label) {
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
