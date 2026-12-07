package com.masalle.server.chat;

import com.masalle.chat.ChatMessage;
import com.masalle.jms.JmsDestinations;
import com.masalle.jms.JmsEventType;
import com.masalle.jms.JmsMessageCodec;
import com.masalle.jms.JmsNotificationMessage;
import com.masalle.server.jms.JmsConnectionFactoryProvider;
import com.masalle.util.DateTimeUtil;

import jakarta.jms.Connection;
import jakarta.jms.ConnectionFactory;
import jakarta.jms.DeliveryMode;
import jakarta.jms.JMSException;
import jakarta.jms.MessageProducer;
import jakarta.jms.Queue;
import jakarta.jms.Session;
import jakarta.jms.TextMessage;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Publie chaque message chat sur une FILE JMS privee du destinataire
 * ({@link JmsDestinations#chatQueueForUser(long)}), pas sur un topic diffuse
 * a tous. Le contenu prive n'est donc JAMAIS envoye aux autres utilisateurs.
 *
 * Publication asynchrone mono-thread + best-effort : le message reste persiste
 * dans SQLite ; une panne du broker est journalisee, comptabilisee, jamais
 * silencieuse, sans bloquer ni faire echouer l'envoi chat.
 */
public final class ChatMessagePublisher implements AutoCloseable {

    private static final Logger LOGGER = Logger.getLogger(ChatMessagePublisher.class.getName());

    private final ConnectionFactory connectionFactory;
    private final ExecutorService executor;
    private final AtomicLong failedCount = new AtomicLong();
    private Connection connection;
    private Session session;
    private volatile boolean closed;

    public ChatMessagePublisher() {
        this(JmsConnectionFactoryProvider.create());
    }

    public ChatMessagePublisher(ConnectionFactory connectionFactory) {
        this.connectionFactory = connectionFactory;
        this.executor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "masalle-chat-jms-publisher");
            thread.setDaemon(true);
            return thread;
        });
    }

    /** Envoie au destinataire uniquement ; retourne sans attendre le broker. */
    public void publishToRecipient(ChatMessage message) {
        if (closed || message == null || message.recipientId() == null) {
            return;
        }
        Long recipientId = message.recipientId();
        try {
            String queueName = JmsDestinations.chatQueueForUser(recipientId);
            JmsNotificationMessage jmsMessage = toJmsMessage(message, recipientId);
            executor.execute(() -> publishToQueue(queueName, jmsMessage));
        } catch (RejectedExecutionException ex) {
            failedCount.incrementAndGet();
            LOGGER.fine("Publication JMS chat ignoree : publisher arrete.");
        } catch (RuntimeException ex) {
            failedCount.incrementAndGet();
            LOGGER.log(Level.WARNING, "Preparation JMS chat echouee. Message persiste en SQLite.", ex);
        }
    }

    private static JmsNotificationMessage toJmsMessage(ChatMessage message, Long recipientId) {
        JmsNotificationMessage jms = JmsNotificationMessage.builder(JmsEventType.CHAT_MESSAGE);
        jms.setBookingId(message.bookingId());
        jms.setOccurredAt(message.sentAt() == null ? DateTimeUtil.now() : message.sentAt());
        jms.setDescription(message.body());
        jms.setTitle("Message de " + message.senderName());
        jms.setOrganizer(message.senderName());
        if (message.id() != null) {
            jms.setEventId("chat-" + message.id());
        }
        jms.setMessageId(message.id());
        jms.setConversationId(message.conversationId());
        jms.setSenderId(message.senderId());
        jms.setSenderName(message.senderName());
        jms.setRecipientId(recipientId);
        jms.setBody(message.body());
        return jms;
    }

    private void publishToQueue(String queueName, JmsNotificationMessage message) {
        MessageProducer producer = null;
        try {
            Session session = ensureSession();
            Queue queue = session.createQueue(queueName);
            producer = session.createProducer(queue);
            producer.setDeliveryMode(DeliveryMode.PERSISTENT);
            TextMessage text = session.createTextMessage(JmsMessageCodec.toJson(message));
            text.setStringProperty("eventType", JmsEventType.CHAT_MESSAGE.name());
            producer.send(text);
        } catch (JMSException | RuntimeException ex) {
            failedCount.incrementAndGet();
            LOGGER.log(Level.WARNING, "Publication JMS chat echouee (queue=" + queueName
                    + "). Message persiste en SQLite. echecs=" + failedCount.get(), ex);
            reset();
        } finally {
            if (producer != null) {
                try {
                    producer.close();
                } catch (JMSException | RuntimeException ignored) {
                }
            }
        }
    }

    private Session ensureSession() throws JMSException {
        if (session != null && connection != null) {
            return session;
        }
        Connection newConnection = connectionFactory.createConnection();
        newConnection.start();
        this.connection = newConnection;
        this.session = newConnection.createSession(false, Session.AUTO_ACKNOWLEDGE);
        return session;
    }

    public long getFailedCount() {
        return failedCount.get();
    }

    private synchronized void reset() {
        try {
            if (session != null) session.close();
        } catch (JMSException | RuntimeException ignored) {
        }
        try {
            if (connection != null) connection.close();
        } catch (JMSException | RuntimeException ignored) {
        }
        session = null;
        connection = null;
    }

    @Override
    public synchronized void close() {
        if (closed) {
            return;
        }
        closed = true;
        executor.shutdownNow();
        try {
            executor.awaitTermination(1, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
        reset();
    }
}
