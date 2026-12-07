package com.masalle.chat;

import java.io.Serial;
import java.io.Serializable;

/**
 * Message de chat persiste et diffuse.
 *
 * @param id identifiant SQLite
 * @param conversationId conversation
 * @param senderId utilisateur emetteur (verifie cote serveur)
 * @param senderName nom affiche de l'emetteur
 * @param recipientId destinataire (chat prive) ; null pour un message de groupe
 * @param body contenu
 * @param sentAt date/heure ISO
 * @param readAt date de lecture par le destinataire, null si non lu
 * @param bookingId reservation liee, null sinon
 */
public record ChatMessage(
        Long id,
        long conversationId,
        long senderId,
        String senderName,
        Long recipientId,
        String body,
        String sentAt,
        String readAt,
        Long bookingId) implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;
}
