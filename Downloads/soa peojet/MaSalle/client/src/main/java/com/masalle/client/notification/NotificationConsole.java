package com.masalle.client.notification;

import com.masalle.config.AppConfig;
import com.masalle.notification.NotificationEvent;

import java.util.concurrent.CountDownLatch;

/**
 * Abonne RMI en mode console : affiche les notifications de reservation.
 *
 * Lancement :
 *   mvn -pl client exec:exec@rmi-listener
 * ou :
 *   scripts\07-run-notification-listener.bat
 *
 * Le serveur MaSalle doit etre demarre au prealable.
 */
public final class NotificationConsole {

    private NotificationConsole() {
    }

    public static void main(String[] args) {
        System.out.println("==========================================================");
        System.out.println(" MaSalle - abonne RMI aux notifications");
        System.out.println("==========================================================");

        CountDownLatch stopped = new CountDownLatch(1);
        RmiNotificationClient client = new RmiNotificationClient(NotificationConsole::print);
        try {
            client.connect();
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                client.close();
                stopped.countDown();
            }, "masalle-rmi-listener-stop"));

            System.out.println("[RMI] Connecte a " + AppConfig.rmiUrl());
            System.out.println("[RMI] En attente de notifications... (Ctrl+C pour quitter)");
            System.out.println();
            stopped.await();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        } catch (Exception ex) {
            System.err.println("[ERREUR] Connexion RMI impossible : " + ex.getMessage());
            System.err.println("Verifiez que le serveur est lance (scripts\\02-run-server.bat).");
            client.close();
            System.exit(1);
        }
    }

    private static void print(NotificationEvent event) {
        System.out.println("[" + event.occurredAt() + "] " + event.type()
                + " - " + event.message());
        System.out.flush();
    }
}
