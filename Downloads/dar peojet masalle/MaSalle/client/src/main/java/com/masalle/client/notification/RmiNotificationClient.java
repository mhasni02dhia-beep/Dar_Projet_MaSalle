package com.masalle.client.notification;

import com.masalle.config.AppConfig;
import com.masalle.notification.NotificationEvent;
import com.masalle.notification.NotificationHub;
import com.masalle.notification.NotificationListener;

import java.rmi.NoSuchObjectException;
import java.rmi.NotBoundException;
import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Client RMI de notifications.
 *
 * Il se connecte au registre RMI, recupere le hub distant, exporte un callback
 * local puis s'abonne. Les evenements arrivent dans un thread RMI et sont
 * transmis au consumer fourni (console, JavaFX via Platform.runLater, etc.).
 */
public final class RmiNotificationClient implements AutoCloseable {

    private final String host;
    private final int port;
    private final String serviceName;
    private final Consumer<NotificationEvent> consumer;
    private final String subscriberId;

    private NotificationHub hub;
    private NotificationListener listener;

    public RmiNotificationClient(Consumer<NotificationEvent> consumer) {
        this(AppConfig.rmiHost(), AppConfig.rmiPort(), AppConfig.rmiServiceName(), consumer);
    }

    public RmiNotificationClient(String host, int port, String serviceName,
                                 Consumer<NotificationEvent> consumer) {
        this.host = host;
        this.port = port;
        this.serviceName = serviceName;
        this.consumer = consumer == null ? event -> {
        } : consumer;
        this.subscriberId = "masalle-" + host + "-"
                + ProcessHandle.current().pid() + "-" + UUID.randomUUID();
    }

    /**
     * Se connecte et s'abonne. Sans effet si la connexion est deja etablie.
     */
    public synchronized void connect() throws RemoteException, NotBoundException {
        if (hub != null) {
            return;
        }
        // Callback RMI : IP propre du client (jamais localhost en multi-VM)
        String announce = com.masalle.config.AppConfig.clientHost();
        if ((System.getProperty("java.rmi.server.hostname") == null
                || System.getProperty("java.rmi.server.hostname").isBlank()) && announce != null && !announce.isBlank()) {
            System.setProperty("java.rmi.server.hostname", announce);
        }
        Registry registry = LocateRegistry.getRegistry(host, port);
        NotificationHub remoteHub = (NotificationHub) registry.lookup(serviceName);
        ClientListener clientListener = new ClientListener(consumer);
        int callbackPort = com.masalle.config.AppConfig.rmiCallbackPort();
        int chosenPort = exportWithFallback(clientListener, callbackPort);
        if (chosenPort != callbackPort && callbackPort > 0) {
            System.out.println("[RMI] Port callback " + callbackPort + " indisponible : "
                    + "port " + chosenPort + " utilise (2e client sur la meme machine).");
        }
        try {
            remoteHub.subscribe(subscriberId, clientListener);
        } catch (RemoteException ex) {
            try {
                UnicastRemoteObject.unexportObject(clientListener, true);
            } catch (NoSuchObjectException ignored) {
                // L'objet n'a pas pu etre exporte durablement.
            }
            throw ex;
        }
        this.hub = remoteHub;
        this.listener = clientListener;
    }

    public synchronized boolean isConnected() {
        return hub != null;
    }

    public synchronized String ping() throws RemoteException {
        return hub == null ? "non connecte" : hub.ping();
    }

    @Override
    public synchronized void close() {
        if (hub != null && listener != null) {
            try {
                hub.unsubscribe(subscriberId);
            } catch (RemoteException ignored) {
                // Le serveur est peut-etre deja arrete.
            }
        }
        if (listener != null) {
            try {
                UnicastRemoteObject.unexportObject(listener, true);
            } catch (NoSuchObjectException ignored) {
                // Callback deja retire.
            }
        }
        hub = null;
        listener = null;
    }

    public String getSubscriberId() {
        return subscriberId;
    }

    /**
     * Exporte le callback en essayant le port demande puis les suivants
     * (1102, 1103, ...) : deux clients sur la meme machine doivent pouvoir
     * coexister, et les ports restent previsibles pour les regles de pare-feu.
     * Un port <= 0 demande un port ephemeral choisi par le JDK.
     */
    private static int exportWithFallback(NotificationListener listener, int preferredPort)
            throws RemoteException {
        if (preferredPort <= 0) {
            UnicastRemoteObject.exportObject(listener, 0);
            return 0;
        }
        RemoteException lastFailure = null;
        for (int offset = 0; offset < 10; offset++) {
            int candidate = preferredPort + offset;
            try {
                UnicastRemoteObject.exportObject(listener, candidate);
                return candidate;
            } catch (RemoteException ex) {
                lastFailure = ex;
            }
        }
        throw lastFailure == null
                ? new RemoteException("Aucun port callback RMI disponible")
                : lastFailure;
    }

    private static final class ClientListener implements NotificationListener {
        private final Consumer<NotificationEvent> consumer;

        private ClientListener(Consumer<NotificationEvent> consumer) {
            this.consumer = consumer;
        }

        @Override
        public void onNotification(NotificationEvent event) {
            try {
                consumer.accept(event);
            } catch (RuntimeException ex) {
                // Une erreur d'affichage ne doit pas faire retirer l'abonne.
                ex.printStackTrace();
            }
        }
    }
}
