package com.masalle.server;

import com.masalle.chat.ChatConversation;
import com.masalle.model.Role;
import com.masalle.model.User;
import com.masalle.model.UserStatus;
import com.masalle.server.chat.ChatDao;
import com.masalle.server.chat.ChatService;
import com.masalle.server.dao.UserDao;
import com.masalle.util.DateTimeUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ChatReadStateTest {

    @TempDir
    Path tempDir;

    @Test
    void readStateIsTrackedPerParticipantInBookingAndPrivateConversations() {
        TestServices services = TestServices.create(tempDir);
        UserDao userDao = new UserDao(services.databaseManager());
        ChatDao chatDao = new ChatDao(services.databaseManager());
        ChatService chat = new ChatService(chatDao, userDao, null, null);

        long alice = user(userDao, "Alice", "alice-read@t.local").getId();
        long bob = user(userDao, "Bob", "bob-read@t.local").getId();
        long carol = user(userDao, "Carol", "carol-read@t.local").getId();

        long bookingConversation = chatDao.createConversation(
                "BOOKING", null, List.of(alice, bob, carol));
        chat.sendMessage(alice, bookingConversation, "Message pour toute la reservation");

        assertEquals(1, chatDao.unreadCount(bob));
        assertEquals(1, chatDao.unreadCount(carol));
        assertEquals(0, chatDao.unreadCount(alice));
        assertEquals(1, unreadFor(chatDao, bob, bookingConversation));
        assertEquals(1, unreadFor(chatDao, carol, bookingConversation));

        assertEquals(1, chatDao.markRead(bookingConversation, bob));
        assertEquals(0, chatDao.unreadCount(bob));
        assertEquals(1, chatDao.unreadCount(carol), "le lu de Bob ne marque pas le message lu pour Carol");
        assertEquals(0, chatDao.markRead(bookingConversation, bob), "marquage lu idempotent");

        chat.sendMessage(bob, bookingConversation, "Reponse de Bob");
        assertEquals(1, chatDao.unreadCount(alice));
        assertEquals(2, chatDao.unreadCount(carol));
        assertEquals(0, chatDao.unreadCount(bob));
        assertEquals(2, chatDao.markRead(bookingConversation, carol),
                "Carol recoit le message original et la reponse de Bob");
    }

    @Test
    void privateConversationUnreadAndHistoryArePersistedPerRecipient() {
        TestServices services = TestServices.create(tempDir.resolve("private"));
        UserDao userDao = new UserDao(services.databaseManager());
        ChatDao chatDao = new ChatDao(services.databaseManager());
        ChatService chat = new ChatService(chatDao, userDao, null, null);

        long alice = user(userDao, "Alice", "alice-private-read@t.local").getId();
        long bob = user(userDao, "Bob", "bob-private-read@t.local").getId();
        long conversationId = chat.openPrivateConversation(alice, bob);
        chat.sendMessage(alice, conversationId, "Historique durable");

        assertEquals(1, chatDao.unreadCount(bob));
        assertEquals(1, chat.listMessages(bob, conversationId, 100).size());
        assertEquals(1, chatDao.markRead(conversationId, bob));
        assertEquals(0, chatDao.unreadCount(bob));
        assertEquals(1, chat.listMessages(alice, conversationId, 100).size(),
                "le marquage lu d'un utilisateur ne supprime pas l'historique");
    }

    private static long unreadFor(ChatDao chatDao, long userId, long conversationId) {
        return chatDao.listConversationsForUser(userId).stream()
                .filter(c -> c.id() == conversationId)
                .mapToLong(ChatConversation::unreadCount)
                .findFirst().orElseThrow();
    }

    private static User user(UserDao dao, String first, String email) {
        User user = new User();
        user.setFirstName(first);
        user.setLastName("Test");
        user.setEmail(email);
        user.setPasswordHash("x");
        user.setRole(Role.USER);
        user.setStatus(UserStatus.ACTIVE);
        user.setCreatedAt(DateTimeUtil.now());
        return dao.create(user);
    }
}
