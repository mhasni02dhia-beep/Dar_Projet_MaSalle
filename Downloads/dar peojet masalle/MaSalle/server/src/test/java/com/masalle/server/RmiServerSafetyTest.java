package com.masalle.server;

import com.masalle.server.dao.NotificationDao;
import com.masalle.server.dao.SessionDao;
import com.masalle.server.dao.UserDao;
import com.masalle.server.rmi.RmiServer;
import com.masalle.server.service.AuthService;
import com.masalle.server.service.NotificationService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Regression : demarrer une deuxieme instance sur le meme registre RMI ne doit
 * jamais retirer les services de l'instance active (ancien bug : le deuxieme
 * serveur echouait sur les ports REST/SOAP puis desenregistrait RMI).
 */
class RmiServerSafetyTest {

    @TempDir
    Path tempDir;

    private RmiServer first;
    private RmiServer second;
    private String previousNotificationPort;
    private String previousReservationPort;

    @AfterEach
    void tearDown() {
        if (second != null) {
            second.stop();
        }
        if (first != null) {
            first.stop();
        }
        restore("masalle.rmi.notification.port", previousNotificationPort);
        restore("masalle.rmi.reservation.port", previousReservationPort);
    }

    @Test
    void secondServerCannotStealOrRemoveTheFirstServerBindings() throws Exception {
        previousNotificationPort = System.getProperty("masalle.rmi.notification.port");
        previousReservationPort = System.getProperty("masalle.rmi.reservation.port");
        System.setProperty("masalle.rmi.notification.port", String.valueOf(TestServices.freePort()));
        System.setProperty("masalle.rmi.reservation.port", String.valueOf(TestServices.freePort()));

        TestServices services = TestServices.create(tempDir);
        UserDao userDao = new UserDao(services.databaseManager());
        SessionDao sessionDao = new SessionDao(services.databaseManager());
        NotificationService notificationService =
                new NotificationService(new NotificationDao(services.databaseManager()), userDao);
        AuthService auth = new AuthService(userDao, sessionDao, notificationService);

        int port = TestServices.freePort();
        first = new RmiServer(port, services.bookingService(), services.roomService(), auth);
        first.start();

        Registry registry = LocateRegistry.getRegistry("localhost", port);
        assertTrue(List.of(registry.list()).contains("MaSalleNotifications"));
        assertTrue(List.of(registry.list()).contains("MaSalleReservationService"));

        // Deuxieme instance (meme registre) : refusee, mais doit laisser les
        // bindings et les objets distants du premier intactes.
        second = new RmiServer(port, services.bookingService(), services.roomService(), auth);
        assertThrows(RemoteException.class, second::start);
        second.stop();

        registry = LocateRegistry.getRegistry("localhost", port);
        assertTrue(List.of(registry.list()).contains("MaSalleNotifications"),
                "le hub du premier serveur doit rester enregistre");
        assertTrue(List.of(registry.list()).contains("MaSalleReservationService"),
                "le service reservation du premier serveur doit rester enregistre");
        assertNotNull(registry.lookup("MaSalleNotifications"));
        assertNotNull(registry.lookup("MaSalleReservationService"));
    }

    private static void restore(String name, String value) {
        if (value == null) {
            System.clearProperty(name);
        } else {
            System.setProperty(name, value);
        }
    }
}
