package com.masalle.server.notification;

import com.masalle.model.Booking;
import com.masalle.notification.NotificationEvent;
import com.masalle.notification.NotificationHub;
import com.masalle.notification.NotificationListener;
import com.masalle.notification.NotificationType;
import com.masalle.util.DateTimeUtil;

import java.rmi.NoSuchObjectException;
import java.rmi.RemoteException;
import java.rmi.server.UnicastRemoteObject;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Implementation RMI du service de notifications.
 *
 * Le hub est un objet distant exporte : les clients s'y abonnent en fournissant
 * un callback {@link NotificationListener}. Les evenements sont diffuses dans un
 * thread dedie pour ne jamais bloquer la transaction de reservation.
 *
 * Un historique borne (100 evenements par defaut) est conserve en memoire afin
 * qu'un client puisse consulter les derniers evenements via {@link #recent(int)}.
 */
public class RmiNotificationHub extends UnicastRemoteObject
        implements NotificationHub, BookingEventPublisher {

    private static final Logger LOGGER = Logger.getLogger(RmiNotificationHub.class.getName());
    private static final int DEFAULT_HISTORY_LIMIT = 100;

    private final CopyOnWriteArrayList<Subscriber> subscribers = new CopyOnWriteArrayList<>();
    private final Deque<NotificationEvent> history = new ArrayDeque<>();
    private final Object historyLock = new Object();
    private final AtomicLong sequence = new AtomicLong();
    private final ExecutorService dispatcher;
    private final int historyLimit;

    public RmiNotificationHub() throws RemoteException {
        this(DEFAULT_HISTORY_LIMIT);
    }

    public RmiNotificationHub(int historyLimit) throws RemoteException {
        this(historyLimit, 0);
    }

    /**
     * @param historyLimit taille de l'historique
     * @param exportPort port FIXE d'export de l'objet distant (0 = dynamique).
     *                   En multi-VM, utiliser un port fixe (ex. 1101) ouvert.
     */
    public RmiNotificationHub(int historyLimit, int exportPort) throws RemoteException {
        super(exportPort);
        this.historyLimit = Math.max(1, historyLimit);
        this.dispatcher = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "masalle-rmi-notifier");
            thread.setDaemon(true);
            return thread;
        });
    }

    @Override
    public void subscribe(String subscriberName, NotificationListener listener) throws RemoteException {
        if (listener == null) {
            throw new RemoteException("Le listener de notification est obligatoire");
        }
        String name = normalizeName(subscriberName);
        subscribers.removeIf(subscriber -> subscriber.name().equals(name));
        subscribers.add(new Subscriber(name, listener));
        LOGGER.info(() -> "Abonne RMI enregistre : " + name
                + " (" + subscribers.size() + " abonne(s))");
    }

    @Override
    public void unsubscribe(String subscriberName) {
        if (subscriberName == null || subscriberName.isBlank()) {
            return;
        }
        String name = subscriberName.trim();
        boolean removed = subscribers.removeIf(subscriber -> subscriber.name().equals(name));
        if (removed) {
            LOGGER.info(() -> "Abonne RMI retire : " + name);
        }
    }

    @Override
    public List<NotificationEvent> recent(int limit) {
        int max = limit <= 0 ? 20 : Math.min(limit, historyLimit);
        synchronized (historyLock) {
            if (history.isEmpty()) {
                return List.of();
            }
            List<NotificationEvent> all = new ArrayList<>(history);
            int from = Math.max(0, all.size() - max);
            return List.copyOf(all.subList(from, all.size()));
        }
    }

    @Override
    public String ping() {
        return "MaSalle RMI OK - " + subscribers.size() + " abonne(s)";
    }

    @Override
    public void bookingCreated(Booking booking) {
        boolean pending = booking.getStatus() != null
                && "PENDING".equalsIgnoreCase(booking.getStatus().name());
        NotificationType type = pending ? NotificationType.BOOKING_REQUEST : NotificationType.BOOKING_CREATED;
        String message = pending
                ? "Demande de reservation #" + booking.getId() + " (" + booking.getRoomName() + ") : "
                        + booking.getTitle() + ", " + booking.getParticipants() + " participant(s), "
                        + DateTimeUtil.display(booking.getStartDateTime()) + " -> "
                        + DateTimeUtil.display(booking.getEndDateTime()) + "."
                : "Nouvelle reservation #" + booking.getId()
                        + " (" + booking.getRoomName() + ") : " + booking.getTitle()
                        + ", " + booking.getParticipants() + " participant(s), "
                        + DateTimeUtil.display(booking.getStartDateTime()) + " -> "
                        + DateTimeUtil.display(booking.getEndDateTime()) + ".";
        publishEvent(type, message, booking);
    }

    @Override
    public void bookingCancelled(Booking booking) {
        String message = "Reservation #" + booking.getId() + " annulee ("
                + booking.getRoomName() + " : " + booking.getTitle() + ").";
        publishEvent(NotificationType.BOOKING_CANCELLED, message, booking);
    }

    @Override
    public void bookingAccepted(Booking booking) {
        String message = "Demande #" + booking.getId() + " acceptee ("
                + booking.getRoomName() + " : " + booking.getTitle() + ").";
        publishEvent(NotificationType.BOOKING_ACCEPTED, message, booking);
    }

    @Override
    public void bookingRefused(Booking booking) {
        String message = "Demande #" + booking.getId() + " refusee ("
                + booking.getRoomName() + " : " + booking.getTitle() + ").";
        publishEvent(NotificationType.BOOKING_REFUSED, message, booking);
    }

    /**
     * Publie un evenement deja construit (utile aux tests et aux integrations).
     * La sequence n'est pas modifiee : l'appelant la fournit.
     */
    public void publish(NotificationEvent event) {
        if (event == null) {
            return;
        }
        synchronized (historyLock) {
            history.addLast(event);
            while (history.size() > historyLimit) {
                history.removeFirst();
            }
        }
        dispatch(event);
    }

    private void publishEvent(NotificationType type, String message, Booking booking) {
        NotificationEvent event = new NotificationEvent(
                sequence.incrementAndGet(),
                type,
                message,
                booking.getId(),
                booking.getRoomId(),
                booking.getRoomName(),
                booking.getTitle(),
                booking.getOrganizer(),
                booking.getStartDateTime(),
                booking.getEndDateTime(),
                DateTimeUtil.now());
        publish(event);
    }

    private void dispatch(NotificationEvent event) {
        try {
            dispatcher.submit(() -> {
                for (Subscriber subscriber : new ArrayList<>(subscribers)) {
                    try {
                        subscriber.listener().onNotification(event);
                    } catch (RemoteException ex) {
                        subscribers.remove(subscriber);
                        LOGGER.warning("Abonne RMI retire (" + subscriber.name()
                                + ") : " + ex.getMessage());
                    } catch (RuntimeException ex) {
                        subscribers.remove(subscriber);
                        LOGGER.log(Level.WARNING,
                                "Erreur de notification pour " + subscriber.name(), ex);
                    }
                }
            });
        } catch (RejectedExecutionException ex) {
            LOGGER.fine("Diffusion RMI ignoree : le hub est arrete.");
        }
    }

    /**
     * Arrete le thread de diffusion et retire l'objet du runtime RMI.
     * Methode idempotente.
     */
    public synchronized void shutdown() {
        dispatcher.shutdownNow();
        try {
            dispatcher.awaitTermination(1, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
        subscribers.clear();
        try {
            UnicastRemoteObject.unexportObject(this, true);
        } catch (NoSuchObjectException ex) {
            // Objet deja non exporte : rien a faire.
        }
    }

    private String normalizeName(String subscriberName) {
        if (subscriberName == null || subscriberName.isBlank()) {
            return "anonyme-" + UUID.randomUUID();
        }
        return subscriberName.trim();
    }

    private record Subscriber(String name, NotificationListener listener) {
    }
}
