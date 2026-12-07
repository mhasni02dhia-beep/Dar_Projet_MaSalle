package com.masalle.server.notification;

import java.rmi.NoSuchObjectException;
import java.rmi.NotBoundException;
import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;
import java.util.logging.Logger;

/**
 * Demarre le registre RMI et publie le hub de notifications.
 *
 * Le registre ecoute sur le port configure (1099 par defaut) et le service est
 * enregistre sous un nom stable. Si un registre existe deja sur ce port, il est
 * reutilise au lieu d'echouer.
 */
public final class RmiNotificationServer {

    private static final Logger LOGGER = Logger.getLogger(RmiNotificationServer.class.getName());

    private final int port;
    private final String serviceName;
    private final RmiNotificationHub hub;

    private Registry registry;
    private boolean ownsRegistry;

    public RmiNotificationServer(int port, String serviceName) {
        this.port = port;
        this.serviceName = serviceName == null || serviceName.isBlank()
                ? "MaSalleNotifications" : serviceName.trim();
        try {
            this.hub = new RmiNotificationHub();
        } catch (RemoteException ex) {
            throw new IllegalStateException("Impossible d'exporter le hub RMI", ex);
        }
    }

    public RmiNotificationServer(int port, int notificationPort, String serviceName) {
        this.port = port;
        this.serviceName = serviceName == null || serviceName.isBlank() ? "MaSalleNotifications" : serviceName.trim();
        try {
            this.hub = new RmiNotificationHub(100, notificationPort);
        } catch (RemoteException ex) {
            throw new IllegalStateException("Impossible d'exporter le hub RMI", ex);
        }
    }

    public synchronized void start() {
        if (registry != null) {
            return;
        }
        try {
            registry = LocateRegistry.createRegistry(port);
            ownsRegistry = true;
        } catch (RemoteException createFailure) {
            // Un registre ecoute peut-etre deja sur ce port : on le reutilise.
            try {
                registry = LocateRegistry.getRegistry(com.masalle.config.AppConfig.rmiHost(), port);
            } catch (RemoteException lookupFailure) {
                throw new IllegalStateException(
                        "Impossible de demarrer le registre RMI sur le port " + port,
                        createFailure);
            }
            ownsRegistry = false;
            LOGGER.info(() -> "Registre RMI existant reutilise sur le port " + port);
        }
        try {
            registry.rebind(serviceName, hub);
            LOGGER.info(() -> "Service RMI publie : " + getUrl());
        } catch (RemoteException ex) {
            registry = null;
            throw new IllegalStateException(
                    "Impossible de publier le service RMI sur le port " + port, ex);
        }
    }

    public synchronized void stop() {
        if (registry != null) {
            try {
                registry.unbind(serviceName);
            } catch (RemoteException | NotBoundException ex) {
                LOGGER.fine("Service RMI deja retire : " + ex.getMessage());
            }
            if (ownsRegistry) {
                try {
                    UnicastRemoteObject.unexportObject(registry, true);
                } catch (NoSuchObjectException ex) {
                    LOGGER.fine("Registre RMI deja arrete.");
                }
            }
            registry = null;
        }
        hub.shutdown();
    }

    public RmiNotificationHub getHub() {
        return hub;
    }

    public int getPort() {
        return port;
    }

    public String getServiceName() {
        return serviceName;
    }

    public String getUrl() {
        return "rmi://" + com.masalle.config.AppConfig.rmiHost() + ":" + port + "/" + serviceName;
    }
}
