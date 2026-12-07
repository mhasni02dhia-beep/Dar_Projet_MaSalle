package com.masalle.server;

import com.masalle.dto.BookingRequest;
import com.masalle.dto.RegisterRequest;
import com.masalle.jms.JmsEventType;
import com.masalle.jms.JmsNotificationMessage;
import com.masalle.model.BookingStatus;
import com.masalle.model.Role;
import com.masalle.rmi.ReservationRemote;
import com.masalle.server.dao.NotificationDao;
import com.masalle.server.dao.SessionDao;
import com.masalle.server.dao.UserDao;
import com.masalle.server.jms.JmsNotificationPublisher;
import com.masalle.server.notification.CompositeBookingEventPublisher;
import com.masalle.server.notification.RmiNotificationHub;
import com.masalle.server.rmi.RmiServer;
import com.masalle.server.service.AuthService;
import com.masalle.server.service.NotificationService;
import org.apache.activemq.artemis.jms.client.ActiveMQConnectionFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import jakarta.jms.Connection;
import jakarta.jms.MessageConsumer;
import jakarta.jms.Session;
import jakarta.jms.TextMessage;

import java.nio.file.Path;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Integration distribuee REELLE : RMI + JMS (Artemis embarque) + SQLite.
 * Une reservation distante RMI validee est persistee et produit un evenement
 * JMS apres commit ; l'annulation produit BOOKING_CANCELLED ; un conflit est
 * refuse ; les capacites et l'autorisation sont respectees.
 */
class DistributedIntegrationTest extends EmbeddedArtemisTest {

    @TempDir
    Path tempDir;

    @Test
    void rmiBookingPersistedAndJmsEventPublishedAfterCommit() throws Exception {
        TestServices services = TestServices.create(tempDir);
        var room = services.roomService().createRoom(TestServices.roomRequest("Salle Integ", 20));

        UserDao userDao = new UserDao(services.databaseManager());
        NotificationService notifications = new NotificationService(new NotificationDao(services.databaseManager()), userDao);
        AuthService auth = new AuthService(userDao, new SessionDao(services.databaseManager()), notifications);

        RegisterRequest reg = new RegisterRequest();
        reg.setFirstName("Int");
        reg.setLastName("Egration");
        reg.setEmail("int@t.local");
        reg.setPassword("Password123!");
        reg.setRole(Role.USER);
        String token = auth.register(reg).getToken();

        ActiveMQConnectionFactory jmsFactory = new ActiveMQConnectionFactory(VM_URL);

        // abonne JMS au topic
        Connection sub = jmsFactory.createConnection();
        sub.start();
        Session session = sub.createSession(false, Session.AUTO_ACKNOWLEDGE);
        CountDownLatch latch = new CountDownLatch(1);
        CopyOnWriteArrayList<JmsNotificationMessage> events = new CopyOnWriteArrayList<>();
        MessageConsumer consumer = session.createConsumer(session.createTopic("room.notifications"));
        consumer.setMessageListener(m -> {
            try {
                if (m instanceof TextMessage text) {
                    events.add(com.masalle.jms.JmsMessageCodec.fromJson(text.getText()));
                    latch.countDown();
                }
            } catch (Exception ignored) {
            }
        });
        Thread.sleep(500);

        try (JmsNotificationPublisher jms = new JmsNotificationPublisher(jmsFactory, "room.notifications")) {
            RmiNotificationHub hub;
            int port = TestServices.freePort();
            RmiServer rmiServer = new RmiServer(port, services.bookingService(), services.roomService(), auth);
            rmiServer.start();
            hub = rmiServer.getHub();
            CompositeBookingEventPublisher composite = new CompositeBookingEventPublisher(hub, jms);
            services.bookingService().setEventPublisher(composite);
            try {
                Registry registry = LocateRegistry.getRegistry("localhost", port);
                ReservationRemote reservation = (ReservationRemote) registry.lookup(ReservationRemote.SERVICE_NAME);

                // reservation distante RMI
                var booking = reservation.bookRoom(token, new BookingRequest(room.getId(), "Integ",
                        "Int Egration", 4, "2026-12-24T09:00", "2026-12-24T10:00"));
                assertEquals(BookingStatus.PENDING, booking.getStatus());

                // JMS apres commit
                assertTrue(latch.await(15, TimeUnit.SECONDS), "evenement JMS apres reservation");
                assertTrue(events.stream().anyMatch(e ->
                        (e.getEventType() == JmsEventType.BOOKING_REQUEST || e.getEventType() == JmsEventType.BOOKING_CREATED)
                                && e.getBookingId() != null && e.getBookingId().longValue() == booking.getId().longValue()));

                // visible en SQLite + coherent avec RMI
                assertEquals(BookingStatus.PENDING, services.bookingService().getBooking(booking.getId()).getStatus());
                assertEquals(booking.getId(), reservation.getBooking(token, booking.getId()).getId());

                // annulation distante -> BOOKING_CANCELLED
                CountDownLatch cancelLatch = new CountDownLatch(1);
                events.clear();
                consumer.setMessageListener(m -> {
                    try {
                        if (m instanceof TextMessage text) {
                            JmsNotificationMessage ev = com.masalle.jms.JmsMessageCodec.fromJson(text.getText());
                            events.add(ev);
                            if (ev.getEventType() == JmsEventType.BOOKING_CANCELLED) cancelLatch.countDown();
                        }
                    } catch (Exception ignored) {
                    }
                });
                reservation.cancelBooking(token, booking.getId());
                assertTrue(cancelLatch.await(15, TimeUnit.SECONDS), "JMS apres annulation");
                assertEquals(BookingStatus.CANCELLED, services.bookingService().getBooking(booking.getId()).getStatus());
            } finally {
                rmiServer.stop();
            }
        }
        consumer.close();
        session.close();
        sub.close();
    }

    @Test
    void conflictCapacityAndAuthorizationAcrossDistributedChannels() throws Exception {
        TestServices services = TestServices.create(tempDir.resolve("x"));
        var room = services.roomService().createRoom(TestServices.roomRequest("Petite", 5));
        // occupant CONFIRMED
        services.bookingService().createBooking(new BookingRequest(room.getId(), "Occupant", "XX", 1,
                "2026-12-25T09:00", "2026-12-25T10:00"));

        UserDao userDao = new UserDao(services.databaseManager());
        NotificationService notifications = new NotificationService(new NotificationDao(services.databaseManager()), userDao);
        AuthService auth = new AuthService(userDao, new SessionDao(services.databaseManager()), notifications);
        RegisterRequest reg = new RegisterRequest();
        reg.setFirstName("AA");
        reg.setLastName("BB");
        reg.setEmail("a@t.local");
        reg.setPassword("Password123!");
        reg.setRole(Role.USER);
        String token = auth.register(reg).getToken();

        int port = TestServices.freePort();
        RmiServer rmiServer = new RmiServer(port, services.bookingService(), services.roomService(), auth);
        rmiServer.start();
        try {
            Registry registry = LocateRegistry.getRegistry("localhost", port);
            ReservationRemote reservation = (ReservationRemote) registry.lookup(ReservationRemote.SERVICE_NAME);

            // conflit creneau
            assertThrows(java.rmi.RemoteException.class, () ->
                    reservation.bookRoom(token, new BookingRequest(room.getId(), "Chevauchement", "AA", 1,
                            "2026-12-25T09:30", "2026-12-25T10:30")));
            // capacite
            assertThrows(java.rmi.RemoteException.class, () ->
                    reservation.bookRoom(token, new BookingRequest(room.getId(), "Trop", "AA", 999,
                            "2026-12-26T09:00", "2026-12-26T10:00")));
            // autorisation : token invalide
            assertThrows(java.rmi.RemoteException.class, () ->
                    reservation.bookRoom("nope", new BookingRequest(room.getId(), "Non", "AA", 1,
                            "2026-12-26T09:00", "2026-12-26T10:00")));
            // pas de double reservation corrompue
            assertEquals(1, services.bookingService().getBookingsForRoom(room.getId()).size());
        } finally {
            rmiServer.stop();
        }
    }
}
