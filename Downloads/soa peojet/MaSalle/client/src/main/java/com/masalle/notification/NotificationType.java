package com.masalle.notification;

/**
 * Types d'evenements diffuses par le service de notifications RMI.
 */
public enum NotificationType {
    BOOKING_CREATED,
    BOOKING_CANCELLED,
    /** Demande PENDING creee par un USER. */
    BOOKING_REQUEST,
    /** Demande acceptee par le proprietaire. */
    BOOKING_ACCEPTED,
    /** Demande refusee par le proprietaire. */
    BOOKING_REFUSED,
    /** Salle creee / modifiee / supprimee. */
    ROOM_UPDATED
}
