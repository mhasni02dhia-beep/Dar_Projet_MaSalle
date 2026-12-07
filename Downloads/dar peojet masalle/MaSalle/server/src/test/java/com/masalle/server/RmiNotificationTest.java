package com.masalle.server;

import com.masalle.model.Booking;
import com.masalle.model.Room;
import com.masalle.notification.NotificationEvent;
import com.masalle.notification.NotificationListener;
import com.masalle.notification.NotificationType;
import com.masalle.server.notification.RmiNotificationHub;
import com.masalle.server.notification.RmiNotificationServer;
import com.masalle.server.service.BookingService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.rmi.RemoteException;
import java.rmi.server.UnicastRemoteObject;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests du canal de notifications RMI : abonnement, diffusion des evenements
 * de reservation et historique consultable.
 */
class RmiNotificationTest {

    @Test
    void bookingCreationAndCancellationArePublishedOverRmi(@TempDir Path tempDir) throws Exception {
        TestServices services = TestServices.create(tempDir);
        int port = TestServices.freePort();
        RmiNotificationServer server = new RmiNotificationServer(port, "TestNotifications");
        try {
            server.start();
            BookingService bookingService = new BookingService(
                    services.databaseManager(), services.roomDao(),
                    services.bookingDao(), server.getHub());

            try (RecordingListener listener = new RecordingListener()) {
                server.getHub().subscribe("test-listener", listener);

                Room room = services.roomService().createRoom(
                        TestServices.roomRequest("Salle RMI", 20));
                Booking booking = bookingService.createBooking(TestServices.bookingRequest(
                        room.getId(), "Cours RMI", "2030-05-01T09:00", "2030-05-01T10:00", 10));

                NotificationEvent created = listener.poll();
                assertNotNull(created, "La notification de creation doit arriver");
                assertEquals(NotificationType.BOOKING_CREATED, created.type());
                assertEquals(booking.getId(), created.bookingId());
                assertEquals(room.getId(), created.roomId());
                assertEquals(room.getName(), created.roomName());
                assertEquals("Cours RMI", created.title());
                assertTrue(created.message().contains("Nouvelle reservation"));

                bookingService.cancelBooking(booking.getId());

                NotificationEvent cancelled = listener.poll();
                assertNotNull(cancelled, "La notification d'annulation doit arriver");
                assertEquals(NotificationType.BOOKING_CANCELLED, cancelled.type());
                assertEquals(booking.getId(), cancelled.bookingId());
                assertTrue(cancelled.message().contains("annulee"));
            }
        } finally {
            server.stop();
        }
    }

    @Test
    void recentHistoryAndPingAreAvailable() throws Exception {
        int port = TestServices.freePort();
        RmiNotificationServer server = new RmiNotificationServer(port, "TestHistory");
        try {
            server.start();
            RmiNotificationHub hub = server.getHub();
            NotificationEvent event = new NotificationEvent(
                    1, NotificationType.BOOKING_CREATED, "evenement de test",
                    7L, 3L, "Salle test", "Titre", "Organisateur",
                    "2030-05-02T09:00:00", "2030-05-02T10:00:00",
                    "2030-05-02T08:00:00");
            hub.publish(event);

            List<NotificationEvent> recent = hub.recent(5);
            assertEquals(1, recent.size());
            assertEquals(event, recent.get(0));
            assertTrue(hub.ping().contains("0 abonne"), hub.ping());
        } finally {
            server.stop();
        }
    }

    /**
     * Listener de test exporte comme objet distant : il recoit les callbacks
     * RMI et les place dans une file pour que le test puisse les attendre.
     */
    private static final class RecordingListener implements NotificationListener, AutoCloseable {
        private final BlockingQueue<NotificationEvent> events = new LinkedBlockingQueue<>();

        private RecordingListener() throws RemoteException {
            UnicastRemoteObject.exportObject(this, 0);
        }

        @Override
        public void onNotification(NotificationEvent event) {
            events.add(event);
        }

        private NotificationEvent poll() throws InterruptedException {
            return events.poll(3, TimeUnit.SECONDS);
        }

        @Override
        public void close() {
            try {
                UnicastRemoteObject.unexportObject(this, true);
            } catch (Exception ignored) {
                // Le listener est deja retire.
            }
        }
    }
}
