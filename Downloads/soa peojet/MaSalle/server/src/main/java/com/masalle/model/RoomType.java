package com.masalle.model;

/**
 * Types de salle geres par MaSalle.
 * La valeur stockee en base et serialisee en JSON est le nom de la constante
 * (par exemple MEETING_ROOM) ; le libelle francais sert uniquement a l'affichage.
 */
public enum RoomType {
    AMPHITHEATER("Amphitheatre"),
    CLASSROOM("Salle de cours"),
    MEETING_ROOM("Salle de reunion"),
    LAB("Laboratoire"),
    CONFERENCE_ROOM("Salle de conference");

    private final String label;

    RoomType(String label) {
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
