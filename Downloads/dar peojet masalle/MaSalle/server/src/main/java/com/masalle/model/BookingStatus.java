package com.masalle.model;

/**
 * Cycle de vie d'une reservation.
 *
 * Deux parcours coexistent sans se contredire :
 *  - le parcours historique (REST legacy / SOAP) cree directement une reservation
 *    CONFIRMED puis peut l'annuler (CANCELLED) ;
 *  - le parcours "demande" cree une reservation PENDING, que le proprietaire de
 *    la salle peut ACCEPTER ou REFUSER. Une annulation ne supprime jamais la
 *    ligne : elle conserve ainsi l'historique (exigence du cahier des charges).
 */
public enum BookingStatus {
    PENDING("En attente"),
    ACCEPTED("Acceptee"),
    REFUSED("Refusee"),
    CONFIRMED("Confirmee"),
    CANCELLED("Annulee");

    private final String label;

    BookingStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    /** Un creneau actif bloque les autres reservations de la meme salle. */
    public boolean isActive() {
        return this == CONFIRMED || this == ACCEPTED;
    }

    public boolean isPending() {
        return this == PENDING;
    }

    public boolean isCancelled() {
        return this == CANCELLED;
    }

    @Override
    public String toString() {
        return label;
    }
}
