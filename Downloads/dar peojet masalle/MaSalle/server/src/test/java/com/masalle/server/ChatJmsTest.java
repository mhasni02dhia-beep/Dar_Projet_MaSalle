package com.masalle.server;

import com.masalle.chat.ChatMessage;
import com.masalle.model.Role;
import com.masalle.model.User;
import com.masalle.model.UserStatus;
import com.masalle.server.chat.ChatDao;
import com.masalle.server.chat.ChatMessagePublisher;
import com.masalle.server.chat.ChatService;
import com.masalle.server.dao.NotificationDao;
import com.masalle.server.dao.UserDao;
import com.masalle.server.service.NotificationService;
import com.masalle.util.DateTimeUtil;
import org.apache.activemq.artemis.jms.client.ActiveMQConnectionFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import jakarta.jms.Connection;
import jakarta.jms.MessageConsumer;
import jakarta.jms.Session;
import jakarta.jms.TextMessage;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests chat REELS : deux utilisateurs, JMS prive sur un broker Artemis
 * embarque, persistance SQLite, non-reception par un tiers, reconnexion,
 * panne broker. Rien n'est simule.
 */
class ChatJmsTest extends EmbeddedArtemisTest {

    @TempDir
    Path tempDir;

    @Test
    void privateMessageRealTimePersistencePrivacyAndReconnection() throws Exception {
        TestServices services = TestServices.create(tempDir);
        UserDao userDao = new UserDao(services.databaseManager());
        NotificationService notifications = new NotificationService(new NotificationDao(services.databaseManager()), userDao);
        ChatDao chatDao = new ChatDao(services.databaseManager());

        long alice = user(userDao, "Alice", "alice@t.local").getId();
        long bob = user(userDao, "Bob", "bob@t.local").getId();
        long carol = user(userDao, "Carol", "carol@t.local").getId();

        try (ChatMessagePublisher publisher = new ChatMessagePublisher(new ActiveMQConnectionFactory(VM_URL))) {
            ChatService chat = new ChatService(chatDao, userDao, publisher, notifications);

            // abonnes prives : bob (destinataire) + carol (tiers)
            Connection bobConn = new ActiveMQConnectionFactory(VM_URL).createConnection();
            Connection carolConn = new ActiveMQConnectionFactory(VM_URL).createConnection();
            bobConn.start();
            carolConn.start();
            Session bobSession = bobConn.createSession(false, Session.AUTO_ACKNOWLEDGE);
            Session carolSession = carolConn.createSession(false, Session.AUTO_ACKNOWLEDGE);
            CountDownLatch bobLatch = new CountDownLatch(1);
            CountDownLatch carolLatch = new CountDownLatch(1);
            List<String> bobReceived = new CopyOnWriteArrayList<>();
            List<String> carolReceived = new CopyOnWriteArrayList<>();
            MessageConsumer bobConsumer = bobSession.createConsumer(bobSession.createQueue("chat.user." + bob));
            MessageConsumer carolConsumer = carolSession.createConsumer(carolSession.createQueue("chat.user." + carol));
            bobConsumer.setMessageListener(m -> capture(m, bobReceived, bobLatch));
            carolConsumer.setMessageListener(m -> capture(m, carolReceived, carolLatch));
            Thread.sleep(500);

            // conversation privee alice<->bob
            long conversationId = chat.openPrivateConversation(alice, bob);
            assertTrue(chatDao.isParticipant(conversationId, alice));
            assertTrue(chatDao.isParticipant(conversationId, bob));
            assertFalse(chatDao.isParticipant(conversationId, carol), "un tiers n'est pas participant");

            // carol ne peut pas lire/ecrire
            assertThrows(Exception.class, () -> chat.listMessages(carol, conversationId, 100));
            assertThrows(Exception.class, () -> chat.sendMessage(carol, conversationId, "intrusion"));

            // envoi alice -> bob
            ChatMessage sent = chat.sendMessage(alice, conversationId, "Bonjour Bob");
            assertEquals("Bonjour Bob", sent.body());
            assertEquals(alice, sent.senderId());
            assertEquals(bob, sent.recipientId());

            // reception temps reel bob ; carol ne recoit rien
            assertTrue(bobLatch.await(15, TimeUnit.SECONDS), "bob recoit en temps reel");
            assertFalse(carolLatch.await(1, TimeUnit.SECONDS), "carol ne recoit PAS le contenu prive");
            assertEquals(1, bobReceived.size());
            assertTrue(bobReceived.get(0).contains("Bonjour Bob"));
            assertTrue(carolReceived.isEmpty());

            // persistance SQLite : historique recharge
            List<ChatMessage> history = chat.listMessages(bob, conversationId, 100);
            assertEquals(1, history.size());
            assertEquals("Bonjour Bob", history.get(0).body());
            assertEquals("Alice Test", history.get(0).senderName());

            // notification systeme CHAT_MESSAGE persistee pour bob
            assertTrue(notifications.listForUser(bob).stream()
                    .anyMatch(n -> n.getCategory() == com.masalle.model.NotificationCategory.CHAT_MESSAGE));

            // reconnexion : relire l'historique depuis un nouveau service
            ChatService afterRestart = new ChatService(chatDao, userDao, publisher, notifications);
            assertEquals(1, afterRestart.listMessages(bob, conversationId, 100).size());

            // conversation liee a une reservation
            // (booking inexistant ici : on teste la structure via une conversation booking reelle)
            bobConsumer.close();
            carolConsumer.close();
            bobSession.close();
            carolSession.close();
            bobConn.close();
            carolConn.close();
        }
    }

    @Test
    void brokerDownDoesNotLosePersistenceNorBlockSend() throws Exception {
        TestServices services = TestServices.create(tempDir.resolve("b"));
        UserDao userDao = new UserDao(services.databaseManager());
        NotificationService notifications = new NotificationService(new NotificationDao(services.databaseManager()), userDao);
        ChatDao chatDao = new ChatDao(services.databaseManager());
        long alice = user(userDao, "Alice", "a@t.local").getId();
        long bob = user(userDao, "Bob", "b@t.local").getId();

        ChatMessagePublisher publisher = new ChatMessagePublisher(new ActiveMQConnectionFactory(VM_URL));
        ChatService chat = new ChatService(chatDao, userDao, publisher, notifications);
        long conversationId = chat.openPrivateConversation(alice, bob);

        // arreter le broker avant l'envoi
        broker.stop();
        broker = null; // ne pas re-arreter

        long startedAt = System.nanoTime();
        ChatMessage sent = chat.sendMessage(alice, conversationId, "Message sans broker");
        long elapsedMillis = (System.nanoTime() - startedAt) / 1_000_000;
        assertNotNull(sent);
        assertTrue(elapsedMillis < 2000, "l'indisponibilite JMS ne bloque pas l'envoi chat");
        // meme sans broker JMS, le message reste persiste en SQLite
        assertEquals(1, chatDao.findMessages(conversationId, 100).size());
        assertEquals("Message sans broker", chatDao.findMessages(conversationId, 100).get(0).body());
        long deadline = System.currentTimeMillis() + 8000;
        while (publisher.getFailedCount() == 0 && System.currentTimeMillis() < deadline) {
            Thread.sleep(50);
        }
        assertTrue(publisher.getFailedCount() > 0, "l'echec JMS chat est comptabilise, pas silencieux");
        publisher.close();
    }

    @Test
    void bookingLinkedConversationStructure() throws Exception {
        TestServices services = TestServices.create(tempDir.resolve("c"));
        UserDao userDao = new UserDao(services.databaseManager());
        NotificationService notifications = new NotificationService(new NotificationDao(services.databaseManager()), userDao);
        ChatDao chatDao = new ChatDao(services.databaseManager());
        long alice = user(userDao, "Alice", "a@t.local").getId();
        long bob = user(userDao, "Bob", "b@t.local").getId();
        // creer une vraie reservation pour la cle etrangere
        var room = services.roomService().createRoom(TestServices.roomRequest("Salle", 10));
        services.roomService().updateRoom(room.getId(), roomRequestOwner(room, bob));
        var booking = services.bookingService().createBooking(
                new com.masalle.dto.BookingRequest(room.getId(), "Cours", "Alice", 5, "2026-12-10T09:00", "2026-12-10T10:00"));

        ChatMessagePublisher publisher = new ChatMessagePublisher(new ActiveMQConnectionFactory(VM_URL));
        ChatService chat = new ChatService(chatDao, userDao, publisher, notifications);
        long conv = chat.openBookingConversation(alice, booking.getId(), List.of(alice, bob));
        assertEquals(booking.getId().longValue(), chatDao.findBookingIdForConversation(conv));
        ChatMessage msg = chat.sendMessage(alice, conv, "Voir reservation");
        assertEquals(booking.getId(), msg.bookingId());
        publisher.close();
    }

    private com.masalle.dto.RoomRequest roomRequestOwner(com.masalle.model.Room room, long ownerId) {
        var r = TestServices.roomRequest(room.getName(), room.getCapacity());
        r.setOwnerId(ownerId);
        return r;
    }

    private static void capture(jakarta.jms.Message message, List<String> sink, CountDownLatch latch) {
        try {
            if (message instanceof TextMessage text) {
                sink.add(text.getText());
                latch.countDown();
            }
        } catch (Exception ignored) {
        }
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
