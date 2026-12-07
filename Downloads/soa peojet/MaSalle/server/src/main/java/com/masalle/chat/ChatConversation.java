package com.masalle.chat;

import java.io.Serial;
import java.io.Serializable;

/**
 * Vue d'une conversation pour la liste du chat.
 *
 * @param id conversation
 * @param type PRIVATE ou BOOKING
 * @param bookingId reservation liee ou null
 * @param createdAt creation
 * @param lastMessageAt date du dernier message ou null
 * @param unreadCount messages non lus adresses a l'utilisateur courant
 * @param lastMessagePreview apercu du dernier message ou null
 */
public record ChatConversation(
        long id,
        String type,
        Long bookingId,
        String createdAt,
        String lastMessageAt,
        long unreadCount,
        String lastMessagePreview) implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;
}
