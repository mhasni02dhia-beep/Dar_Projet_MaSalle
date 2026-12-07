package com.masalle.server.notification;

import com.masalle.model.Booking;
import com.masalle.model.Room;

/**
 * Petit contrat entre le coeur metier et le transport des notifications.
 * Il evite de coupler les services a RMI/JMS : les tests et les executions
 * sans transport utilisent un implementeur no-op.
 *
 * Seules {@link #bookingCreated(Booking)} et {@link #bookingCancelled(Booking)}
 * sont historiques. Les nouveaux evenements sont des methodes {@code default}
 * no-op : les implementeurs existants restent valides sans modification.
 *
 * Les methodes sont toujours invoquees APRES le COMMIT de la transaction
 * metier, et une implementation ne doit jamais faire echouer l'operation
 * (le transport est best-effort ; la notification reste persistee en base).
 */
public interface BookingEventPublisher {

    void bookingCreated(Booking booking);

    void bookingCancelled(Booking booking);

    /** OWNER (ou ADMIN) a accepte une demande PENDING. */
    default void bookingAccepted(Booking booking) {
    }

    /** OWNER (ou ADMIN) a refuse une demande PENDING. */
    default void bookingRefused(Booking booking) {
    }

    /** Une salle a ete creee, modifiee ou supprimee. */
    default void roomUpdated(Room room) {
    }
}

