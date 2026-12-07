package com.masalle.client.notification;

import com.masalle.client.ClientTestSupport;
import com.masalle.notification.NotificationEvent;
import com.masalle.notification.NotificationType;
import com.masalle.server.notification.RmiNotificationServer;
import org.junit.jupiter.api.Test;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifie le client RMI de bout en bout : abonnement, reception du callback,
 * puis desabonnement propre.
 */
class RmiNotificationClientTest {

    @Test
    void clientReceivesPublishedEvent() throws Exception {
        int port = ClientTestSupport.freePort();
        String serviceName = "TestClientNotifications";
        RmiNotificationServer server = new RmiNotificationServer(port, serviceName);
        BlockingQueue<NotificationEvent> received = new LinkedBlockingQueue<>();
        try {
            server.start();
            try (RmiNotificationClient client = new RmiNotificationClient(
                    "localhost", port, serviceName, received::add)) {
                client.connect();
                assertTrue(client.isConnected());
                assertTrue(client.ping().contains("1 abonne"), client.ping());

                NotificationEvent event = new NotificationEvent(
                        1, NotificationType.BOOKING_CREATED, "message client",
                        1L, 2L, "Salle", "Titre", "Organisateur",
                        "2030-05-03T09:00:00", "2030-05-03T10:00:00",
                        "2030-05-03T08:00:00");
                server.getHub().publish(event);

                NotificationEvent receivedEvent = received.poll(3, TimeUnit.SECONDS);
                assertNotNull(receivedEvent, "Le client doit recevoir l'evenement RMI");
                assertEquals(event, receivedEvent);
            }
        } finally {
            server.stop();
        }
    }

    @Test
    void twoClientsOnSameMachineCoexistWithDistinctCallbackPorts() throws Exception {
        int port = ClientTestSupport.freePort();
        String serviceName = "TestClientNotificationsSharedCallback";
        RmiNotificationServer server = new RmiNotificationServer(port, serviceName);
        String previous = System.getProperty("masalle.rmi.callback.port");
        int sharedCallbackPort = ClientTestSupport.freePort();
        System.setProperty("masalle.rmi.callback.port", String.valueOf(sharedCallbackPort));
        BlockingQueue<NotificationEvent> first = new LinkedBlockingQueue<>();
        BlockingQueue<NotificationEvent> second = new LinkedBlockingQueue<>();
        try {
            server.start();
            try (RmiNotificationClient clientA = new RmiNotificationClient(
                    "localhost", port, serviceName, first::add);
                 RmiNotificationClient clientB = new RmiNotificationClient(
                         "localhost", port, serviceName, second::add)) {
                clientA.connect();
                clientB.connect();

                // Le 2e client ne peut pas reutiliser le port du 1er : il doit
                // basculer sur le port suivant sans perdre l'abonnement.
                assertTrue(clientA.ping().contains("2 abonne"), clientA.ping());

                NotificationEvent event = new NotificationEvent(
                        2, NotificationType.ROOM_UPDATED, "message partage",
                        1L, 2L, "Salle", "Titre", "Organisateur",
                        "2030-05-03T09:00:00", "2030-05-03T10:00:00",
                        "2030-05-03T08:00:00");
                server.getHub().publish(event);

                assertNotNull(first.poll(3, TimeUnit.SECONDS), "client A doit recevoir");
                assertNotNull(second.poll(3, TimeUnit.SECONDS), "client B doit recevoir");
            }
        } finally {
            server.stop();
            if (previous == null) {
                System.clearProperty("masalle.rmi.callback.port");
            } else {
                System.setProperty("masalle.rmi.callback.port", previous);
            }
        }
    }
}
