package com.masalle.server.jms;

import com.masalle.config.AppConfig;
import com.masalle.jms.JmsDestinations;
import com.masalle.jms.JmsEventType;
import com.masalle.jms.JmsMessageCodec;
import com.masalle.jms.JmsNotificationMessage;
import com.masalle.model.Booking;
import com.masalle.model.BookingStatus;
import com.masalle.model.Room;
import com.masalle.server.notification.BookingEventPublisher;
import com.masalle.util.DateTimeUtil;

import jakarta.jms.Connection;
import jakarta.jms.ConnectionFactory;
import jakarta.jms.DeliveryMode;
import jakarta.jms.JMSException;
import jakarta.jms.MessageProducer;
import jakarta.jms.Session;
import jakarta.jms.TextMessage;
import jakarta.jms.Topic;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Publie les evenements metier sur un Topic JMS (Apache ActiveMQ Artemis).
 *
 * Semantique FIABLE et NON BLOQUANTE :
 *  - appele uniquement APRES le COMMIT SQLite (cf. BookingService/RoomService) ;
 *  - publication asynchrone dans un thread dedie : ne bloque jamais la
 *    transaction ni l'appelant ;
 *  - en cas d'indisponibilite du broker : on ne perd PAS l'evenement en
 *    silence. La notification reste persistee dans SQLite, l'echec est
 *    journalise, comptabilise ({@link #getFailedCount()}) et la connexion est
 *    retentee au prochain evenement (reconnexion automatique) ;
 *  - les connexions/sessions/producteurs sont fermees au {@link #close()}.
 *
 * La strategie durable reste : base SQLite = source de verite ; JMS = push
 * temps reel best-effort. Voir docs/fonctionnement-jms.md.
 */
public final class JmsNotificationPublisher implements BookingEventPublisher, AutoCloseable {

    private static final Logger LOGGER = Logger.getLogger(JmsNotificationPublisher.class.getName());

    private final ConnectionFactory connectionFactory;
    private final String topicName;
    private final ExecutorService executor;
    private final AtomicLong publishedCount = new AtomicLong();
    private final AtomicLong failedCount = new AtomicLong();

    private Connection connection;
    private Session session;
    private MessageProducer producer;
    private volatile boolean closed;

    public JmsNotificationPublisher() {
        this(JmsConnectionFactoryProvider.create(), AppConfig.jmsNotificationTopic());
    }

    public JmsNotificationPublisher(ConnectionFactory connectionFactory, String topicName) {
        this.connectionFactory = connectionFactory;
        this.topicName = topicName == null || topicName.isBlank()
                ? JmsDestinations.ROOM_NOTIFICATIONS_TOPIC : topicName.trim();
        this.executor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "masalle-jms-publisher");
            thread.setDaemon(true);
            return thread;
        });
    }

    // ---- BookingEventPublisher ------------------------------------------

    @Override
    public void bookingCreated(Booking booking) {
        JmsEventType type = booking.getStatus() == BookingStatus.PENDING
                ? JmsEventType.BOOKING_REQUEST : JmsEventType.BOOKING_CREATED;
        publish(toMessage(type, booking, type == JmsEventType.BOOKING_REQUEST
                ? "Demande de reservation creee" : "Reservation creee"));
    }

    @Override
    public void bookingCancelled(Booking booking) {
        publish(toMessage(JmsEventType.BOOKING_CANCELLED, booking, "Reservation annulee"));
    }

    @Override
    public void bookingAccepted(Booking booking) {
        publish(toMessage(JmsEventType.BOOKING_ACCEPTED, booking, "Demande acceptee par le proprietaire"));
    }

    @Override
    public void bookingRefused(Booking booking) {
        publish(toMessage(JmsEventType.BOOKING_REFUSED, booking, "Demande refusee par le proprietaire"));
    }

    @Override
    public void roomUpdated(Room room) {
        JmsNotificationMessage message = JmsNotificationMessage.builder(JmsEventType.ROOM_UPDATED);
        if (room != null) {
            message.setRoomId(room.getId());
            message.setRoomName(room.getName());
        }
        message.setOccurredAt(DateTimeUtil.now());
        message.setDescription("Salle creee, modifiee ou supprimee : "
                + (room == null ? "" : room.getName()));
        publish(message);
    }

    /** Publication generique (aussi pour les tests). */
    public void publish(JmsNotificationMessage message) {
        if (closed || message == null) {
            return;
        }
        try {
            executor.submit(() -> doPublish(message));
        } catch (RejectedExecutionException ex) {
            failedCount.incrementAndGet();
            LOGGER.fine("Publication JMS ignoree : publisher arrete.");
        }
    }

    public long getPublishedCount() {
        return publishedCount.get();
    }

    public long getFailedCount() {
        return failedCount.get();
    }

    // ---- Interne --------------------------------------------------------

    private void doPublish(JmsNotificationMessage message) {
        try {
            MessageProducer producer = ensureProducer();
            Session session = this.session;
            String json = JmsMessageCodec.toJson(message);
            TextMessage textMessage = session.createTextMessage(json);
            String type = message.getEventType() == null ? "UNKNOWN" : message.getEventType().name();
            textMessage.setStringProperty("eventType", type);
            if (message.getBookingId() != null) {
                textMessage.setLongProperty("bookingId", message.getBookingId());
            }
            if (message.getRoomId() != null) {
                textMessage.setLongProperty("roomId", message.getRoomId());
            }
            producer.send(textMessage);
            publishedCount.incrementAndGet();
        } catch (JMSException | RuntimeException ex) {
            failedCount.incrementAndGet();
            LOGGER.log(Level.WARNING, "Publication JMS echouee (topic=" + topicName
                    + ", type=" + message.getEventType() + "). L'evenement reste persiste en SQLite ;"
                    + " nouvelle tentative au prochain message. echecs=" + failedCount.get(), ex);
            resetConnection();
        }
    }

    private MessageProducer ensureProducer() throws JMSException {
        if (producer != null && connection != null && session != null) {
            return producer;
        }
        Connection newConnection = connectionFactory.createConnection();
        newConnection.start();
        Session newSession = newConnection.createSession(false, Session.AUTO_ACKNOWLEDGE);
        Topic topic = newSession.createTopic(topicName);
        MessageProducer newProducer = newSession.createProducer(topic);
        newProducer.setDeliveryMode(DeliveryMode.PERSISTENT);
        this.connection = newConnection;
        this.session = newSession;
        this.producer = newProducer;
        return newProducer;
    }

    private void resetConnection() {
        try {
            if (producer != null) {
                producer.close();
            }
        } catch (JMSException ignored) {
        }
        try {
            if (session != null) {
                session.close();
            }
        } catch (JMSException ignored) {
        }
        try {
            if (connection != null) {
                connection.close();
            }
        } catch (JMSException ignored) {
        }
        producer = null;
        session = null;
        connection = null;
    }

    private JmsNotificationMessage toMessage(JmsEventType type, Booking booking, String description) {
        JmsNotificationMessage message = JmsNotificationMessage.builder(type);
        if (booking != null) {
            message.setBookingId(booking.getId());
            message.setRoomId(booking.getRoomId());
            message.setRoomName(booking.getRoomName());
            message.setTitle(booking.getTitle());
            message.setOrganizer(booking.getOrganizer());
            message.setStartDateTime(booking.getStartDateTime());
            message.setEndDateTime(booking.getEndDateTime());
            message.setStatus(booking.getStatus() == null ? null : booking.getStatus().name());
        }
        message.setOccurredAt(DateTimeUtil.now());
        message.setDescription(description);
        return message;
    }

    @Override
    public void close() {
        closed = true;
        executor.shutdownNow();
        try {
            executor.awaitTermination(1, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
        resetConnection();
    }
}
