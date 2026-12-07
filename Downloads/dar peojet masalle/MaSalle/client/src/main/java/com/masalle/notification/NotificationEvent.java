package com.masalle.notification;

import java.io.Serial;
import java.io.Serializable;

/**
 * Evenement de notification transporte par RMI.
 *
 * Le record est serialisable : le serveur l'envoie a chaque listener distant.
 * Les identifiants et dates sont ceux de la reservation concernee.
 */
public record NotificationEvent(
        long sequence,
        NotificationType type,
        String message,
        Long bookingId,
        Long roomId,
        String roomName,
        String title,
        String organizer,
        String startDateTime,
        String endDateTime,
        String occurredAt) implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;
}
