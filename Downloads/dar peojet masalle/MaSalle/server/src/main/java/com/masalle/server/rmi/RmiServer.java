package com.masalle.server.rmi;

import com.masalle.notification.NotificationHub;
import com.masalle.rmi.ReservationRemote;
import com.masalle.server.notification.RmiNotificationHub;
import com.masalle.server.service.AuthService;
import com.masalle.server.service.BookingService;
import com.masalle.server.service.RoomService;

import java.rmi.NoSuchObjectException;
import java.rmi.NotBoundException;
import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;
import java.util.logging.Logger;

/**
 * Serveur RMI MaSalle.
 *
 * Demarre UN registre ({@link LocateRegistry}) et enregistre :
 *  - {@link NotificationHub} sous un nom (defaut MaSalleNotifications) ;
 *  - {@link ReservationRemote} sous {@link ReservationRemote#SERVICE_NAME}
 *    (defaut {@code MaSalleReservationService}).
 *
 * Le {@link RmiNotificationHub} expose {@link com.masalle.server.notification.BookingEventPublisher}
 * (canal push) ET est conserve ; le hub de reservation partage les services metier.
 * Arret propre : unbind + {@link UnicastRemoteObject#unexportObject} + shutdown.
 * Le registre n'est arrete que si cette instance l'a cree.
 */
public final class RmiServer {

    private static final Logger LOGGER = Logger.getLogger(RmiServer.class.getName());

    public static final int DEFAULT_PORT = 1099;
    public static final String DEFAULT_NOTIFICATION_NAME = "MaSalleNotifications";

    private final int port;
    private final String notificationName;
    private final String reservationName;
    private final BookingService bookingService;
    private final RoomService roomService;
    private final AuthService authService;

    private Registry registry;
    private boolean ownsRegistry;
    private RmiNotificationHub hub;
    private ReservationRemoteImpl reservationRemote;
    private boolean started;
    private boolean notificationBound;
    private boolean reservationBound;

    public RmiServer(int port, BookingService bookingService, RoomService roomService, AuthService authService) {
        this(port, DEFAULT_NOTIFICATION_NAME, ReservationRemote.SERVICE_NAME,
                bookingService, roomService, authService);
    }

    public RmiServer(int port, String notificationName, String reservationName,
                     BookingService bookingService, RoomService roomService, AuthService authService) {
        this.port = port;
        this.notificationName = isBlank(notificationName) ? DEFAULT_NOTIFICATION_NAME : notificationName.trim();
        this.reservationName = isBlank(reservationName) ? ReservationRemote.SERVICE_NAME : reservationName.trim();
        this.bookingService = bookingService;
        this.roomService = roomService;
        this.authService = authService;
    }

    public synchronized void start() throws RemoteException {
        if (started) {
            return;
        }
        // Adresse annoncee dans les references RMI : IP reelle de cette machine
        // (jamais localhost pour un acces multi-VM). Si non defini, JDK choisit.
        if (System.getProperty("java.rmi.server.hostname") == null
                || System.getProperty("java.rmi.server.hostname").isBlank()) {
            String announced = com.masalle.config.AppConfig.rmiHost();
            if (announced != null && !announced.isBlank() && !announced.equals("localhost")) {
                System.setProperty("java.rmi.server.hostname", announced);
            }
        }
        try {
            registry = LocateRegistry.createRegistry(port);
            ownsRegistry = true;
        } catch (RemoteException createFailure) {
            // Un registre existe deja. On le reutilise UNIQUEMENT s'il est vide :
            // si un service MaSalle y est deja enregistre, un autre serveur est
            // actif. Dans ce cas on refuse de demarrer plutot que de voler ses
            // objets distants (ancien bug : un 2e serveur en echec faisait
            // disparaitre les services RMI du serveur actif).
            Registry existingRegistry = LocateRegistry.getRegistry(
                    com.masalle.config.AppConfig.rmiHost(), port);
            boolean busy;
            try {
                busy = isAlreadyBound(existingRegistry, notificationName)
                        || isAlreadyBound(existingRegistry, reservationName);
            } catch (RemoteException lookupFailure) {
                registry = null;
                ownsRegistry = false;
                throw new RemoteException("Registre RMI injoignable sur le port " + port
                        + " : " + lookupFailure.getMessage(), lookupFailure);
            }
            if (busy) {
                registry = null;
                ownsRegistry = false;
                throw new RemoteException(
                        "Un registre RMI ecoute deja sur le port " + port
                                + " avec les services MaSalle enregistres."
                                + " Un autre serveur MaSalle est probablement actif."
                                + " Arretez-le avant de relancer (ports 8080/8081/1099/1100/1101).");
            }
            registry = existingRegistry;
            ownsRegistry = false;
            LOGGER.info(() -> "Registre RMI existant reutilise sur le port " + port);
        }

        // Objets distants exportes sur des PORTS FIXES (multi-VM) :
        //   notification hub -> rmiNotificationPort ; reservation -> rmiReservationPort
        hub = new RmiNotificationHub(100, com.masalle.config.AppConfig.rmiNotificationPort());
        reservationRemote = new ReservationRemoteImpl(bookingService, roomService, authService,
                com.masalle.config.AppConfig.rmiReservationPort());

        registry.rebind(notificationName, hub);
        notificationBound = true;
        registry.rebind(reservationName, reservationRemote);
        reservationBound = true;
        started = true;
        LOGGER.info(() -> "Service RMI notifications : " + getNotificationUrl());
        LOGGER.info(() -> "Service RMI reservation   : " + getReservationUrl());
    }

    /** Le hub de notifications (a cabler comme BookingEventPublisher). */
    public synchronized RmiNotificationHub getHub() {
        return hub;
    }

    public synchronized ReservationRemoteImpl getReservationRemote() {
        return reservationRemote;
    }

    public int getPort() {
        return port;
    }

    public String getNotificationUrl() {
        return "rmi://" + com.masalle.config.AppConfig.rmiHost() + ":" + port + "/" + notificationName;
    }

    public String getReservationUrl() {
        return "rmi://" + com.masalle.config.AppConfig.rmiHost() + ":" + port + "/" + reservationName;
    }

    public synchronized boolean isStarted() {
        return started;
    }

    /** Arret idempotent. Ne retire que les noms que CETTE instance a enregistres. */
    public synchronized void stop() {
        if (registry != null) {
            if (notificationBound) {
                unbindQuietly(notificationName);
                notificationBound = false;
            }
            if (reservationBound) {
                unbindQuietly(reservationName);
                reservationBound = false;
            }
        }
        if (hub != null) {
            hub.shutdown();
            hub = null;
        }
        if (reservationRemote != null) {
            try {
                UnicastRemoteObject.unexportObject(reservationRemote, true);
            } catch (NoSuchObjectException ex) {
                // deja desexporte
            }
            reservationRemote = null;
        }
        if (registry != null && ownsRegistry) {
            try {
                UnicastRemoteObject.unexportObject(registry, true);
            } catch (NoSuchObjectException ex) {
                // deja arrete
            }
        }
        registry = null;
        ownsRegistry = false;
        started = false;
    }

    private static boolean isAlreadyBound(Registry registry, String name) throws RemoteException {
        try {
            registry.lookup(name);
            return true;
        } catch (NotBoundException ex) {
            return false;
        }
    }

    private void unbindQuietly(String name) {
        try {
            registry.unbind(name);
        } catch (RemoteException | NotBoundException ex) {
            LOGGER.fine("unbind ignore : " + name + " : " + ex.getMessage());
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
