package com.masalle.server;

import com.masalle.jms.JmsEventType;
import com.masalle.jms.JmsMessageCodec;
import com.masalle.jms.JmsNotificationMessage;
import com.masalle.model.Booking;
import com.masalle.model.BookingStatus;
import com.masalle.model.Room;
import com.masalle.model.RoomStatus;
import com.masalle.model.RoomType;
import com.masalle.server.jms.JmsNotificationPublisher;
import org.apache.activemq.artemis.jms.client.ActiveMQConnectionFactory;
import org.junit.jupiter.api.Test;

import jakarta.jms.Connection;
import jakarta.jms.ConnectionFactory;
import jakarta.jms.MessageConsumer;
import jakarta.jms.Session;
import jakarta.jms.TextMessage;
import jakarta.jms.Topic;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests JMS REELS contre un broker Apache ActiveMQ Artemis embarque.
 * Pas de simulation : vraie connexion Jakarta JMS, vrai topic, vrais messages.
 */
class JmsMessagingTest extends EmbeddedArtemisTest {

    private ConnectionFactory connectionFactory() {
        return new ActiveMQConnectionFactory(VM_URL);
    }

    @Test
    void connectionToBrokerSucceeds() throws Exception {
        try (Connection connection = connectionFactory().createConnection()) {
            connection.start();
            assertNotNull(connection.createSession(false, Session.AUTO_ACKNOWLEDGE));
        }
    }

    @Test
    void publishedMessageReceivedByMultipleSubscribersWithTypeAndContent() throws Exception {
        String topicName = "room.notifications";
        int subscribers = 2;
        CountDownLatch received = new CountDownLatch(subscribers);
        List<JmsNotificationMessage> receivedMessages = new CopyOnWriteArrayList<>();

        // Deux abonnes independants sur le meme topic
        Connection c1 = connectionFactory().createConnection();
        Connection c2 = connectionFactory().createConnection();
        c1.start();
        c2.start();
        Session s1 = c1.createSession(false, Session.AUTO_ACKNOWLEDGE);
        Session s2 = c2.createSession(false, Session.AUTO_ACKNOWLEDGE);
        Topic topic = s1.createTopic(topicName);
        MessageConsumer consumer1 = s1.createConsumer(topic);
        MessageConsumer consumer2 = s2.createConsumer(s2.createTopic(topicName));
        consumer1.setMessageListener(m -> capture(m, receivedMessages, received));
        consumer2.setMessageListener(m -> capture(m, receivedMessages, received));

        // Petit delai pour s'assurer que les abonnements sont enregistres
        Thread.sleep(500);

        try (JmsNotificationPublisher publisher = new JmsNotificationPublisher(connectionFactory(), topicName)) {
            Booking booking = new Booking();
            booking.setId(42L);
            booking.setRoomId(7L);
            booking.setRoomName("Amphi A");
            booking.setTitle("Reunion SOA");
            booking.setOrganizer("Alice");
            booking.setStartDateTime("2026-12-10T09:00:00");
            booking.setEndDateTime("2026-12-10T10:00:00");
            booking.setStatus(BookingStatus.CONFIRMED);
            publisher.bookingCreated(booking);

            assertTrue(received.await(15, TimeUnit.SECONDS), "les deux abonnes doivent recevoir le message");
        }

        assertEquals(subscribers * 1, receivedMessages.size(), "exactement un message par abonne");
        JmsNotificationMessage first = receivedMessages.get(0);
        assertEquals(JmsEventType.BOOKING_CREATED, first.getEventType());
        assertEquals(42L, first.getBookingId());
        assertEquals(7L, first.getRoomId());
        assertEquals("Amphi A", first.getRoomName());
        assertNotNull(first.getEventId());
        assertNotNull(first.getOccurredAt());
        assertNotNull(first.getDescription());
        // chaque abonne a recu une copie du meme evenement
        assertEquals(2, receivedMessages.size(), "une copie par abonne");
        assertEquals(1, receivedMessages.stream().map(JmsNotificationMessage::getEventId).distinct().count(),
                "meme evenement diffuse a tous les abonnes");

        consumer1.close();
        consumer2.close();
        s1.close();
        s2.close();
        c1.close();
        c2.close();
    }

    @Test
    void roomUpdatedAndCancellationEventsArePublished() throws Exception {
        CountDownLatch latch = new CountDownLatch(2);
        List<JmsNotificationMessage> messages = new CopyOnWriteArrayList<>();
        try (Connection connection = connectionFactory().createConnection()) {
            connection.start();
            Session session = connection.createSession(false, Session.AUTO_ACKNOWLEDGE);
            MessageConsumer consumer = session.createConsumer(session.createTopic("room.notifications"));
            consumer.setMessageListener(m -> capture(m, messages, latch));
            Thread.sleep(500);
            try (JmsNotificationPublisher publisher = new JmsNotificationPublisher(connectionFactory(), "room.notifications")) {
                Booking booking = new Booking();
                booking.setId(5L);
                booking.setRoomId(3L);
                booking.setRoomName("Labo");
                booking.setTitle("X");
                publisher.bookingCancelled(booking);
                Room room = new Room(3L, "Labo", RoomType.LAB, "X", "", RoomStatus.AVAILABLE, 30);
                publisher.roomUpdated(room);
                assertTrue(latch.await(15, TimeUnit.SECONDS));
            }
        }
        List<JmsEventType> types = messages.stream().map(JmsNotificationMessage::getEventType).toList();
        assertTrue(types.contains(JmsEventType.BOOKING_CANCELLED));
        assertTrue(types.contains(JmsEventType.ROOM_UPDATED));
    }

    @Test
    void brokerShutdownDoesNotLoseSilentlyNorThrowFromPublisher() throws Exception {
        JmsNotificationPublisher publisher = new JmsNotificationPublisher(connectionFactory(), "room.notifications");
        // arreter le broker : la publication suivante doit etre comptabilisee, pas silencieuse, pas bloquante
        broker.stop();
        broker = null; // empeche stopBroker de re-arreter
        Booking booking = new Booking();
        booking.setId(1L);
        booking.setRoomId(1L);
        booking.setRoomName("X");
        booking.setTitle("Y");
        // ne doit pas lever vers l'appelant metier
        publisher.bookingCreated(booking);
        // attendre que le thread asynchrone tente la publication
        long deadline = System.currentTimeMillis() + 8000;
        while (publisher.getFailedCount() == 0 && System.currentTimeMillis() < deadline) {
            Thread.sleep(50);
        }
        assertTrue(publisher.getFailedCount() > 0, "l'echec JMS doit etre comptabilise, pas silencieux");
        publisher.close();
    }

    private static void capture(jakarta.jms.Message message, List<JmsNotificationMessage> sink, CountDownLatch latch) {
        try {
            if (message instanceof TextMessage text) {
                sink.add(JmsMessageCodec.fromJson(text.getText()));
                latch.countDown();
            }
        } catch (Exception ex) {
            // ignore message illisible dans le test
        }
    }
}
