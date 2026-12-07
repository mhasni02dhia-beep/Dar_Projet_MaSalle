package com.masalle.notification;

import java.rmi.Remote;
import java.rmi.RemoteException;
import java.util.List;

/**
 * Contrat RMI du service de notifications MaSalle.
 *
 * Le service est enregistre dans le registre RMI sous un nom stable
 * (par defaut MaSalleNotifications). Les clients s'abonnent en fournissant
 * un objet distant qui sera rappele par le serveur.
 */
public interface NotificationHub extends Remote {

    /**
     * Abonne un listener. Si un abonne porte deja ce nom, il est remplace.
     */
    void subscribe(String subscriberName, NotificationListener listener) throws RemoteException;

    /**
     * Retire un abonne par son nom. Sans effet s'il n'existe pas.
     */
    void unsubscribe(String subscriberName) throws RemoteException;

    /**
     * Retourne les derniers evenements (du plus ancien au plus recent).
     *
     * @param limit nombre maximum d'evenements, 20 par defaut si <= 0
     */
    List<NotificationEvent> recent(int limit) throws RemoteException;

    /**
     * Sonde de sante simple : permet au client de verifier la connexion RMI.
     */
    String ping() throws RemoteException;
}
