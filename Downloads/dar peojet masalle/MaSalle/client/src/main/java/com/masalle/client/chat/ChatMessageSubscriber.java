package com.masalle.client.chat;

import com.masalle.chat.ChatMessage;
import com.masalle.jms.JmsDestinations;
import com.masalle.jms.JmsMessageCodec;
import com.masalle.jms.JmsNotificationMessage;
import org.apache.activemq.artemis.jms.client.ActiveMQConnectionFactory;

import jakarta.jms.Connection;
import jakarta.jms.JMSException;
import jakarta.jms.MessageConsumer;
import jakarta.jms.Queue;
import jakarta.jms.Session;
import jakarta.jms.TextMessage;

import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Abonne JMS a la FILE JMS PRIVEE de l'utilisateur
 * ({@link JmsDestinations#chatQueueForUser(long)}).
 *
 * Le serveur route chaque message uniquement vers cette file : aucun autre
 * utilisateur ne recoit le contenu. Thread d'arriere-plan ; l'appelant applique
 * {@code Platform.runLater}. Reconnexion automatique ; ressources fermees au
 * {@link #close()}. SQLite reste la source durable si le broker est indisponible.
 */
public final class ChatMessageSubscriber implements AutoCloseable {

    private static final Logger LOGGER = Logger.getLogger(ChatMessageSubscriber.class.getName());
    private static final long RECONNECT_DELAY_MILLIS = 5000L;

    private final String url;
    private final String user;
    private final String password;
    private final long userId;
    private final Consumer<ChatMessage> consumer;
    private final ScheduledExecutorService reconnectScheduler;
    private final AtomicBoolean reconnectScheduled = new AtomicBoolean();

    private Connection connection;
    private Session session;
    private MessageConsumer jmsConsumer;
    private volatile boolean connected;
    private volatile boolean closed;
    private volatile String lastError;

    public ChatMessageSubscriber(String url, String user, String password, long userId, Consumer<ChatMessage> consumer) {
        this.url = url;
        this.user = user;
        this.password = password;
        this.userId = userId;
        this.consumer = consumer == null ? message -> {
        } : consumer;
        this.reconnectScheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "masalle-chat-jms-reconnect");
            thread.setDaemon(true);
            return thread;
        });
    }

    /** Connecte + s'abonne. Sans effet si deja connecte. Reessaie automatiquement. */
    public synchronized boolean connect() {
        if (closed) {
            return false;
        }
        if (connected) {
            return true;
        }
        reconnectScheduled.set(false);
        try {
            ActiveMQConnectionFactory factory = new ActiveMQConnectionFactory(url);
            if (user != null && !user.isBlank()) {
                factory.setUser(user);
                factory.setPassword(password == null ? "" : password);
            }
            Connection newConnection = factory.createConnection();
            this.connection = newConnection;
            newConnection.setExceptionListener(this::handleDisconnect);
            newConnection.start();
            Session newSession = newConnection.createSession(false, Session.AUTO_ACKNOWLEDGE);
            this.session = newSession;
            Queue queue = newSession.createQueue(JmsDestinations.chatQueueForUser(userId));
            MessageConsumer newConsumer = newSession.createConsumer(queue);
            this.jmsConsumer = newConsumer;
            newConsumer.setMessageListener(message -> {
                try {
                    if (closed) {
                        return;
                    }
                    if (message instanceof TextMessage text) {
                        JmsNotificationMessage parsed = JmsMessageCodec.fromJson(text.getText());
                        consumer.accept(toChatMessage(parsed));
                    }
                } catch (Exception ex) {
                    LOGGER.log(Level.WARNING, "Message chat JMS illisible ignore : " + ex.getMessage(), ex);
                }
            });
            this.connected = true;
            this.lastError = null;
            return true;
        } catch (JMSException | RuntimeException ex) {
            this.connected = false;
            this.lastError = ex.getMessage();
            LOGGER.log(Level.WARNING, "Connexion JMS chat impossible : " + ex.getMessage(), ex);
            closeQuietly();
            scheduleReconnect();
            return false;
        }
    }

    private synchronized void handleDisconnect(JMSException ex) {
        if (closed) {
            return;
        }
        connected = false;
        lastError = ex == null ? "Connexion JMS interrompue" : ex.getMessage();
        LOGGER.log(Level.WARNING, "Connexion JMS chat interrompue : " + lastError, ex);
        closeQuietly();
        scheduleReconnect();
    }

    private void scheduleReconnect() {
        if (closed || connected || !reconnectScheduled.compareAndSet(false, true)) {
            return;
        }
        try {
            reconnectScheduler.schedule(this::connect, RECONNECT_DELAY_MILLIS, TimeUnit.MILLISECONDS);
        } catch (RejectedExecutionException ex) {
            reconnectScheduled.set(false);
        }
    }

    public boolean isConnected() {
        return connected;
    }

    public String getLastError() {
        return lastError;
    }

    private static ChatMessage toChatMessage(JmsNotificationMessage m) {
        String body = m.getBody() != null ? m.getBody()
                : (m.getDescription() == null ? "" : m.getDescription());
        String senderName = m.getSenderName() != null ? m.getSenderName()
                : (m.getOrganizer() == null ? "" : m.getOrganizer());
        long conversationId = m.getConversationId() == null ? 0L : m.getConversationId();
        long senderId = m.getSenderId() == null ? 0L : m.getSenderId();
        return new ChatMessage(
                m.getMessageId(),
                conversationId,
                senderId,
                senderName,
                m.getRecipientId(),
                body,
                m.getOccurredAt(), null, m.getBookingId());
    }

    @Override
    public synchronized void close() {
        if (closed) {
            return;
        }
        closed = true;
        connected = false;
        reconnectScheduler.shutdownNow();
        closeQuietly();
    }

    private synchronized void closeQuietly() {
        MessageConsumer consumerToClose = jmsConsumer;
        Session sessionToClose = session;
        Connection connectionToClose = connection;
        jmsConsumer = null;
        session = null;
        connection = null;
        if (consumerToClose != null) {
            try {
                consumerToClose.close();
            } catch (JMSException | RuntimeException ignored) {
            }
        }
        if (sessionToClose != null) {
            try {
                sessionToClose.close();
            } catch (JMSException | RuntimeException ignored) {
            }
        }
        if (connectionToClose != null) {
            try {
                connectionToClose.setExceptionListener(null);
            } catch (JMSException | RuntimeException ignored) {
            }
            try {
                connectionToClose.close();
            } catch (JMSException | RuntimeException ignored) {
            }
        }
    }
}
