package com.masalle.jms;

/**
 * Types d'evenements JMS publies sur le Topic {@link JmsDestinations#ROOM_NOTIFICATIONS_TOPIC}.
 * Les 5 premiers sont requis par l'enonce DAR.
 */
public enum JmsEventType {
    BOOKING_CREATED,
    BOOKING_CANCELLED,
    BOOKING_ACCEPTED,
    BOOKING_REFUSED,
    ROOM_UPDATED,
    /** Demande PENDING creee par un USER (information complementaire). */
    BOOKING_REQUEST,
    /** Message de chat prive recu (sur une destination privee, pas le topic public). */
    CHAT_MESSAGE
}
