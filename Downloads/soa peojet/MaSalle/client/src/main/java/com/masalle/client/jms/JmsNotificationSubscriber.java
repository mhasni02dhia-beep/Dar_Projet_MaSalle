package com.masalle.client.jms;

import com.masalle.jms.JmsDestinations;
import com.masalle.jms.JmsMessageCodec;
import com.masalle.jms.JmsNotificationMessage;
import org.apache.activemq.artemis.jms.client.ActiveMQConnectionFactory;

import jakarta.jms.Connection;
import jakarta.jms.ConnectionFactory;
import jakarta.jms.JMSException;
import jakarta.jms.MessageConsumer;
import jakarta.jms.Session;
import jakarta.jms.TextMessage;
import jakarta.jms.Topic;

import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Abonne JMS (Jakarta JMS) au Topic {@code room.notifications} sur Apache
 * ActiveMQ Artemis.
 *
 * Un thread d'arriere-plan recoit les messages ; le {@link Consumer} fourni
 * est appele hors du thread JavaFX (l'appelant utilise {@code Platform.runLater}
 * pour actualiser l'IHM). Reconnexion automatique ; ressources fermees au
 * {@link #close()}. Une panne du broker n'est pas silencieuse : elle est
 * journalisee et exposee via {@link #isConnected()} + {@link #getLastError()}.
 */
public final class JmsNotificationSubscriber implements AutoCloseable {

    private static final Logger LOGGER = Logger.getLogger(JmsNotificationSubscriber.class.getName());
    private static final long RECONNECT_DELAY_MILLIS = 5000L;

    private final String url;
    private final String user;
    private final String password;
    private final String topicName;
    private final Consumer<JmsNotificationMessage> consumer;
    private final ScheduledExecutorService reconnectScheduler;
    private final AtomicBoolean reconnectScheduled = new AtomicBoolean();

    private Connection connection;
    private Session session;
    private MessageConsumer jmsConsumer;
    private volatile boolean connected;
    private volatile boolean closed;
    private volatile String lastError;
    private volatile Consumer<Boolean> statusListener;

    public JmsNotificationSubscriber(String url, String user, String password, Consumer<JmsNotificationMessage> consumer) {
        this(url, user, password, JmsDestinations.ROOM_NOTIFICATIONS_TOPIC, consumer);
    }

    public JmsNotificationSubscriber(String url, String user, String password, String topicName,
                                     Consumer<JmsNotificationMessage> consumer) {
        this.url = url;
        this.user = user;
        this.password = password;
        this.topicName = topicName == null || topicName.isBlank()
                ? JmsDestinations.ROOM_NOTIFICATIONS_TOPIC : topicName;
        this.consumer = consumer == null ? message -> {
        } : consumer;
        this.reconnectScheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "masalle-jms-reconnect");
            thread.setDaemon(true);
            return thread;
        });
    }

    /** Optionnel : recoit chaque changement d'etat, sans dependre d'un thread JavaFX. */
    public void setStatusListener(Consumer<Boolean> statusListener) {
        this.statusListener = statusListener;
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
            ConnectionFactory factory = new ActiveMQConnectionFactory(url);
            if (factory instanceof ActiveMQConnectionFactory activeMq && user != null && !user.isBlank()) {
                activeMq.setUser(user);
                activeMq.setPassword(password == null ? "" : password);
            }
            Connection newConnection = factory.createConnection();
            this.connection = newConnection;
            newConnection.setExceptionListener(this::handleDisconnect);
            newConnection.start();
            Session newSession = newConnection.createSession(false, Session.AUTO_ACKNOWLEDGE);
            this.session = newSession;
            Topic topic = newSession.createTopic(topicName);
            MessageConsumer newConsumer = newSession.createConsumer(topic);
            this.jmsConsumer = newConsumer;
            newConsumer.setMessageListener(message -> {
                try {
                    if (closed) {
                        return;
                    }
                    if (message instanceof TextMessage text) {
                        JmsNotificationMessage parsed = JmsMessageCodec.fromJson(text.getText());
                        consumer.accept(parsed);
                    }
                } catch (Exception ex) {
                    LOGGER.log(Level.WARNING, "Message JMS illisible ignore : " + ex.getMessage(), ex);
                }
            });
            this.connected = true;
            this.lastError = null;
            LOGGER.info(() -> "Abonne JMS topic=" + topicName + " (" + url + ")");
            emitStatus(true);
            return true;
        } catch (JMSException | RuntimeException ex) {
            this.connected = false;
            this.lastError = ex.getMessage();
            LOGGER.log(Level.WARNING, "Connexion JMS impossible (" + url + ") : " + ex.getMessage(), ex);
            closeQuietly();
            emitStatus(false);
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
        LOGGER.log(Level.WARNING, "Connexion JMS interrompue (" + url + ") : " + lastError, ex);
        closeQuietly();
        emitStatus(false);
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

    private void emitStatus(boolean up) {
        Consumer<Boolean> listener = statusListener;
        if (listener == null) {
            return;
        }
        try {
            listener.accept(up);
        } catch (RuntimeException ex) {
            LOGGER.log(Level.WARNING, "Notification d'etat JMS impossible", ex);
        }
    }

    public boolean isConnected() {
        return connected;
    }

    public String getLastError() {
        return lastError;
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
