package com.masalle.notification;

import java.rmi.Remote;
import java.rmi.RemoteException;

/**
 * Callback RMI implemente par les abonnes (client console, JavaFX, etc.).
 *
 * Le serveur conserve une reference distante vers cet objet et l'appelle
 * a chaque evenement. Une RemoteException signifie que l'abonne est parti :
 * le serveur le retire alors de sa liste.
 */
public interface NotificationListener extends Remote {

    void onNotification(NotificationEvent event) throws RemoteException;
}
