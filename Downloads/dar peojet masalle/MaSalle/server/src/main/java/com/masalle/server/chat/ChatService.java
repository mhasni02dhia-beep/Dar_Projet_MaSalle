package com.masalle.server.chat;

import com.masalle.chat.ChatConversation;
import com.masalle.chat.ChatMessage;
import com.masalle.model.NotificationCategory;
import com.masalle.model.User;
import com.masalle.model.UserStatus;
import com.masalle.server.dao.UserDao;
import com.masalle.server.service.NotificationService;
import com.masalle.server.service.exception.ForbiddenException;
import com.masalle.server.service.exception.NotFoundException;
import com.masalle.server.service.exception.ValidationException;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Service metier du chat.
 *
 * Garanties de securite cote serveur :
 *  - l'expediteur est l'utilisateur AUTHENTIFIE (jamais un id client fourni) ;
 *  - seuls les participants d'une conversation peuvent lire/ecrire ;
 *  - une conversation privee est a 2 ; un message prive n'est route JMS
 *    qu'au destinataire ; aucun tiers ne recoit le contenu ;
 *  - le destinataire d'une conversation privee est verifie.
 * Le message est PERSISTE en SQLite AVANT publication JMS (jamais avant commit).
 */
public class ChatService {

    private final ChatDao chatDao;
    private final UserDao userDao;
    private final ChatMessagePublisher publisher;
    private final NotificationService notificationService;

    public ChatService(ChatDao chatDao, UserDao userDao, ChatMessagePublisher publisher,
                       NotificationService notificationService) {
        this.chatDao = chatDao;
        this.userDao = userDao;
        this.publisher = publisher;
        this.notificationService = notificationService;
    }

    /** Utilisateurs pouvant demarrer une conversation (actifs, hors soi-meme). */
    public List<User> listAvailableUsers(long currentUserId) {
        return userDao.findAll().stream()
                .filter(u -> u.getStatus() == UserStatus.ACTIVE)
                .filter(u -> u.getId() != null && u.getId() != currentUserId)
                .toList();
    }

    /** Trouve ou cree une conversation privee entre deux utilisateurs distincts. */
    public long openPrivateConversation(long currentUserId, long otherUserId) {
        if (otherUserId == currentUserId) {
            throw new ValidationException("Impossible d'ouvrir une conversation avec soi-meme.");
        }
        User other = userDao.findById(otherUserId)
                .orElseThrow(() -> new NotFoundException("Utilisateur introuvable : id=" + otherUserId));
        if (other.getStatus() != UserStatus.ACTIVE) {
            throw new ForbiddenException("Le compte destinataire est desactive.");
        }
        return chatDao.findPrivateConversation(currentUserId, otherUserId)
                .orElseGet(() -> chatDao.createConversation("PRIVATE", null,
                        new ArrayList<>(List.of(currentUserId, otherUserId))));
    }

    /** Trouve ou cree la conversation liee a une reservation (participants verifies). */
    public long openBookingConversation(long currentUserId, long bookingId, List<Long> participantIds) {
        // L'appelant (REST) a deja verifie l'acces a la reservation.
        Set<Long> participants = new LinkedHashSet<>();
        participants.add(currentUserId);
        if (participantIds != null) {
            for (Long participantId : participantIds) {
                if (participantId != null) {
                    participants.add(participantId);
                }
            }
        }
        var existingConversation = chatDao.findBookingConversation(bookingId);
        if (existingConversation.isPresent()) {
            long conversationId = existingConversation.get();
            for (Long participantId : participants) {
                chatDao.addParticipant(conversationId, participantId);
            }
            return conversationId;
        }
        return chatDao.createConversation("BOOKING", bookingId, new ArrayList<>(participants));
    }

    public List<ChatConversation> listConversations(long userId) {
        return chatDao.listConversationsForUser(userId);
    }

    public List<ChatMessage> listMessages(long userId, long conversationId, int limit) {
        requireParticipant(userId, conversationId);
        return chatDao.findMessages(conversationId, limit);
    }

    /** Envoie un message : persiste puis publie JMS au(x) autre(s) participant(s). */
    public ChatMessage sendMessage(long senderId, long conversationId, String body) {
        requireParticipant(senderId, conversationId);
        String content = body == null ? "" : body.trim();
        if (content.isEmpty()) {
            throw new ValidationException("Le message ne peut pas etre vide.");
        }
        if (content.length() > 4000) {
            throw new ValidationException("Le message ne doit pas depasser 4000 caracteres.");
        }
        String senderName = userDao.findById(senderId)
                .map(User::getFullName).orElse("Utilisateur " + senderId);

        List<Long> participants = chatDao.participantIds(conversationId);
        List<Long> recipients = participants.stream().filter(id -> id != senderId).toList();
        Long recipientId = recipients.size() == 1 ? recipients.get(0) : null;

        // Conversation liee a une reservation ? (bookingId n'est pas exposé par le DAO ici ; null acceptable)
        // 1) persistance SQLite
        Long conversationBookingId = chatDao.findBookingIdForConversation(conversationId);
        ChatMessage message = chatDao.insertMessage(conversationId, senderId, senderName, recipientId, content, conversationBookingId);

        // 2) notification systeme CHAT_MESSAGE + 3) push JMS prive aux destinataires
        for (Long recipient : recipients) {
            if (notificationService != null) {
                notificationService.notifyUser(recipient, "Nouveau message",
                        senderName + " : " + truncate(content, 120),
                        NotificationCategory.CHAT_MESSAGE, message.bookingId(), null);
            }
            if (publisher != null && recipientId != null) {
                // message prive : route uniquement vers ce destinataire
                publisher.publishToRecipient(new ChatMessage(message.id(), conversationId, senderId,
                        senderName, recipient, content, message.sentAt(), null, message.bookingId()));
            } else if (publisher != null && recipients.size() > 1) {
                publisher.publishToRecipient(new ChatMessage(message.id(), conversationId, senderId,
                        senderName, recipient, content, message.sentAt(), null, message.bookingId()));
            }
        }
        return message;
    }

    public int markRead(long userId, long conversationId) {
        requireParticipant(userId, conversationId);
        return chatDao.markRead(conversationId, userId);
    }

    public long unreadCount(long userId) {
        return chatDao.unreadCount(userId);
    }

    private void requireParticipant(long userId, long conversationId) {
        if (!chatDao.isParticipant(conversationId, userId)) {
            // ne revele pas l'existence de la conversation aux tiers
            throw new NotFoundException("Conversation introuvable : id=" + conversationId);
        }
    }

    private static String truncate(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max) + "...";
    }
}

