package com.masalle.server;

import com.masalle.config.AppConfig;
import com.masalle.server.config.DatabaseManager;
import com.masalle.server.dao.BookingDao;
import com.masalle.server.dao.NotificationDao;
import com.masalle.server.dao.RoomDao;
import com.masalle.server.dao.SessionDao;
import com.masalle.server.dao.UserDao;
import com.masalle.server.jms.JmsNotificationPublisher;
import com.masalle.server.notification.BookingEventPublisher;
import com.masalle.server.notification.CompositeBookingEventPublisher;
import com.masalle.server.notification.NoopBookingEventPublisher;
import com.masalle.server.presence.TcpPresenceEvent;
import com.masalle.server.presence.TcpPresenceServer;
import com.masalle.server.rest.RestServer;
import com.masalle.server.rmi.RmiServer;
import com.masalle.server.service.AuthService;
import com.masalle.server.service.BookingService;
import com.masalle.server.service.NotificationService;
import com.masalle.server.service.RoomService;
import com.masalle.server.service.UserService;
import com.masalle.server.soap.SoapServer;

import java.net.InetAddress;
import java.net.ServerSocket;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;

/**
 * Point d'entree du serveur MaSalle.
 *
 * Demarre dans le meme processus :
 *  - API REST :8080/api ;
 *  - SOAP :8081/ws/reservation ;
 *  - registre RMI :1099 + hub notifications + service reservation RMI ;
 *  - JMS Apache ActiveMQ Artemis (topic room.notifications + chat prive) ;
 *  - SQLite data/masalle.db.
 *
 * REST, SOAP, RMI et JMS utilisent les memes services metier et la meme base.
 */
public final class ServerApp {
    /** Adresse CORBA reelle pour JNDI : explicite, IOR, sinon corbaloc + object key. */
    private static String readCorbaReference(String serverHost, int corbaPort) {
        String explicit = firstNonBlankOr(
                System.getProperty("masalle.corba.url"),
                System.getenv("MASALLE_CORBA_URL"), null);
        if (explicit != null) {
            return explicit;
        }
        String iorFile = firstNonBlankOr(
                System.getProperty("masalle.corba.ior.file"),
                System.getenv("MASALLE_CORBA_IOR_FILE"), null);
        try {
            java.nio.file.Path iorPath = iorFile != null
                    ? java.nio.file.Path.of(iorFile)
                    : com.masalle.config.AppConfig.projectRoot().resolve("MaSalle.ior");
            if (java.nio.file.Files.isRegularFile(iorPath)) {
                String ior = java.nio.file.Files.readString(iorPath).trim();
                if (ior.startsWith("IOR:")) {
                    return ior;
                }
            }
        } catch (Exception ex) {
            System.err.println("[JNDI]  Lecture IOR CORBA impossible : " + ex.getMessage());
        }
        String objectKey = firstNonBlankOr(
                System.getProperty("masalle.corba.object.key"),
                System.getenv("MASALLE_CORBA_OBJECT_KEY"),
                "%FFMaSallePoa%00RoomService");
        return "corbaloc::" + serverHost + ":" + corbaPort + "/" + objectKey;
    }

    private static int readOptionalInt(String property, String env, int defaultValue) {
        String value = firstNonBlankOr(System.getProperty(property), System.getenv(env), null);
        if (value == null) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException ex) {
            return defaultValue;
        }
    }

    private static String firstNonBlankOr(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value.trim();
            }
        }
        return null;
    }

    private ServerApp() {
    }

    /**
     * Preflight : aucun port serveur ne doit deja etre ecoute. Cela evite de
     * demarrer partiellement une 2e instance qui, en s'arretant, pourrait
     * desenregistrer les services RMI de l'instance active.
     */
    private static boolean requirePortsFree() {
        int rmiPort = AppConfig.rmiPort();
        int[] ports = {
                AppConfig.restPort(), AppConfig.soapPort(), rmiPort,
                AppConfig.rmiReservationPort(), AppConfig.rmiNotificationPort(),
                TcpPresenceServer.defaultPort()
        };
        List<Integer> busy = new ArrayList<>();
        for (int port : ports) {
            try (ServerSocket ignored = new ServerSocket(port, 1,
                    InetAddress.getByName(AppConfig.bindHost()))) {
                // libre : le socket de test est referme immediatement
            } catch (Exception ex) {
                busy.add(port);
            }
        }
        if (busy.isEmpty()) {
            return true;
        }
        System.err.println("[ERREUR] Un serveur MaSalle (ou un autre service) ecoute deja sur : "
                + busy + ".");
        System.err.println("         Un seul serveur MaSalle doit tourner. Arretez l'ancienne instance :");
        System.err.println("         Get-CimInstance Win32_Process -Filter \"Name='java.exe'\" |");
        System.err.println("           Where-Object { $_.CommandLine -match 'ServerApp' } |");
        System.err.println("           ForEach-Object { Stop-Process -Id $_.ProcessId -Force }");
        System.err.println("         puis relancez. Les services RMI de l'instance active sont preserves.");
        return false;
    }

    public static void main(String[] args) {
        System.out.println("==========================================================");
        System.out.println(" MaSalle - Serveur SOA distribue");
        System.out.println(" REST + SOAP + RMI + JMS(Artemis) + SQLite");
        System.out.println("==========================================================");

        // Verifie TOUS les ports avant de toucher au registre RMI : demarrer un
        // 2e serveur ne doit jamais retirer les services du serveur actif.
        if (!requirePortsFree()) {
            return;
        }

        DatabaseManager databaseManager = new DatabaseManager(AppConfig.databasePath());
        databaseManager.initialize();
        System.out.println("[DB]    SQLite initialisee : " + databaseManager.getDatabasePath());

        RoomDao roomDao = new RoomDao(databaseManager);
        BookingDao bookingDao = new BookingDao(databaseManager);
        UserDao userDao = new UserDao(databaseManager);
        SessionDao sessionDao = new SessionDao(databaseManager);
        NotificationDao notificationDao = new NotificationDao(databaseManager);
        RoomService roomService = new RoomService(roomDao, bookingDao);

        NotificationService notificationService = new NotificationService(notificationDao, userDao);
        AuthService authService = new AuthService(userDao, sessionDao, notificationService);
        UserService userService = new UserService(userDao, sessionDao, notificationService);

        // BookingService cree sans transport ; on attache un composite apres le demarrage RMI/JMS.
        BookingService bookingService = new BookingService(
                databaseManager, roomDao, bookingDao, NoopBookingEventPublisher.INSTANCE, notificationService);

        // --------------------------------------------------------------
        // RMI multi-VM : adresse annoncee = IP reelle de VM1 (jamais localhost distant)
        if (System.getProperty("java.rmi.server.hostname") == null
                || System.getProperty("java.rmi.server.hostname").isBlank()) {
            String announced = AppConfig.rmiHost();
            if (announced != null && !announced.isBlank() && !announced.equals("localhost")) {
                System.setProperty("java.rmi.server.hostname", announced);
            }
        }

        // RMI : registre + hub notifications + service reservation distant
        // --------------------------------------------------------------
        RmiServer rmiServer = null;
        BookingEventPublisher rmiPublisher = NoopBookingEventPublisher.INSTANCE;
        try {
            rmiServer = new RmiServer(AppConfig.rmiPort(), AppConfig.rmiServiceName(),
                    com.masalle.rmi.ReservationRemote.SERVICE_NAME,
                    bookingService, roomService, authService);
            rmiServer.start();
            rmiPublisher = rmiServer.getHub();
            System.out.println("[RMI]   notifications : " + rmiServer.getNotificationUrl());
            System.out.println("[RMI]   reservation   : " + rmiServer.getReservationUrl());
        } catch (Exception ex) {
            System.err.println("[RMI]   Desactive : " + ex.getMessage());
        }

        // --------------------------------------------------------------
        // JMS : publisher Artemis sur le topic room.notifications
        // --------------------------------------------------------------
        JmsNotificationPublisher jmsPublisher = null;
        BookingEventPublisher jmsEventPublisher = NoopBookingEventPublisher.INSTANCE;
        if (AppConfig.jmsEnabled()) {
            try {
                jmsPublisher = new JmsNotificationPublisher();
                jmsEventPublisher = jmsPublisher;
                System.out.println("[JMS]   Artemis " + AppConfig.jmsUrl()
                        + " topic=" + AppConfig.jmsNotificationTopic());
            } catch (Exception ex) {
                System.err.println("[JMS]   Publisher indisponible : " + ex.getMessage());
            }
        } else {
            System.out.println("[JMS]   Desactive (masalle.jms.enabled=false).");
        }

        CompositeBookingEventPublisher composite =
                new CompositeBookingEventPublisher(rmiPublisher, jmsEventPublisher);
        bookingService.setEventPublisher(composite);
        roomService.setEventPublisher(composite);

        // --------------------------------------------------------------
        // TCP presence : sondes clients + heartbeats (en plus du JMS/RMI/REST/SOAP)
        // --------------------------------------------------------------
        TcpPresenceServer tcpPresenceServer = null;
        try {
            tcpPresenceServer = new TcpPresenceServer(
                    TcpPresenceServer.defaultPort(), TcpPresenceServer.defaultBindHost(),
                    TcpPresenceServer.defaultStaleTimeoutMillis());
            TcpPresenceServer presence = tcpPresenceServer;
            presence.addEventListener(event -> {
                if (event.type() != TcpPresenceEvent.Type.HEARTBEAT) {
                    System.out.println("[TCP]   " + event.type() + " client=" + event.clientId()
                            + " role=" + event.role() + " from=" + event.remoteAddress());
                }
            });
            presence.start();
            System.out.println("[TCP]   presence : port " + presence.getPort()
                    + " (heartbeat + connexions + deconnexions)");
        } catch (Exception ex) {
            System.err.println("[TCP]   Presence indisponible : " + ex.getMessage());
            tcpPresenceServer = null;
        }

        // --------------------------------------------------------------
        // JNDI LDAP (optionnel) : publie REST/SOAP/RMI/CORBA/JMS pour la
        // decouverte distante. Aucun impact si MASALLE_JNDI_LDAP_ENABLED=false.
        // --------------------------------------------------------------
        if (com.masalle.jndi.MaSalleServiceDiscovery.jndiEnabled()) {
            try (com.masalle.jndi.LdapServiceDirectory directory =
                         com.masalle.jndi.LdapServiceDirectory.fromEnvironment()) {
                String serverHost = AppConfig.serverHost();
                int corbaPort = readOptionalInt("masalle.corba.port", "MASALLE_CORBA_PORT", 2809);
                String corbaUrl = readCorbaReference(serverHost, corbaPort);
                com.masalle.jndi.MaSalleServiceAddresses addresses =
                        new com.masalle.jndi.MaSalleServiceAddresses(
                                AppConfig.restBaseUri(),
                                AppConfig.soapUrl(),
                                "rmi://" + AppConfig.rmiHost() + ":" + AppConfig.rmiPort() + "/"
                                        + com.masalle.rmi.ReservationRemote.SERVICE_NAME,
                                corbaUrl,
                                AppConfig.jmsUrl());
                directory.publish(addresses);
                System.out.println("[JNDI]  LDAP publie : " + directory.getServiceDn());
                System.out.println("[JNDI]  REST=" + addresses.restUrl());
                System.out.println("[JNDI]  SOAP=" + addresses.soapUrl());
                System.out.println("[JNDI]  RMI=" + addresses.rmiUrl());
                System.out.println("[JNDI]  CORBA=" + addresses.corbaUrl());
                System.out.println("[JNDI]  JMS=" + addresses.jmsUrl());
            } catch (Exception ex) {
                // La disponibilite metier ne depend pas de l'annuaire.
                System.err.println("[JNDI]  Publication LDAP indisponible : " + ex.getMessage());
            }
        }

        int restPort = AppConfig.restPort();
        int soapPort = AppConfig.soapPort();
        RestServer restServer = new RestServer(roomService, bookingService, databaseManager,
                restPort, authService, userService, notificationService);
        SoapServer soapServer = new SoapServer(bookingService, AppConfig.soapBindUrl(soapPort), AppConfig.soapUrl());

        final RmiServer rmiToStop = rmiServer;
        final JmsNotificationPublisher jmsToStop = jmsPublisher;
        final TcpPresenceServer tcpToStop = tcpPresenceServer;
        CountDownLatch shutdownLatch = new CountDownLatch(1);
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            System.out.println();
            System.out.println("[STOP] Arret des services MaSalle...");
            if (jmsToStop != null) {
                jmsToStop.close();
            }
            if (rmiToStop != null) {
                rmiToStop.stop();
            }
            if (tcpToStop != null) {
                tcpToStop.close();
            }
            soapServer.stop();
            restServer.stop();
            shutdownLatch.countDown();
        }, "masalle-shutdown"));

        try {
            restServer.start();
            System.out.println("[WEB]   " + restServer.getWebUrl());
            System.out.println("[REST]  " + restServer.getBaseUri());
            System.out.println("        Exemple : curl " + restServer.getBaseUri() + "/rooms");

            soapServer.start();
            System.out.println("[SOAP]  " + soapServer.getUrl());
            System.out.println("        WSDL   : " + soapServer.getWsdlUrl());

            long roomCount = roomService.getAllRooms().size();
            System.out.println("[INFO]  " + roomCount + " salle(s) disponible(s) en base.");
            System.out.println("[COMPTES] Demo (mots de passe haches en base) :");
            System.out.println("          ADMIN : " + DatabaseManager.DEMO_ADMIN_EMAIL
                    + " / " + DatabaseManager.DEMO_ADMIN_PASSWORD);
            System.out.println("          OWNER : " + DatabaseManager.DEMO_OWNER_EMAIL
                    + " / " + DatabaseManager.DEMO_OWNER_PASSWORD);
            System.out.println("          USER  : " + DatabaseManager.DEMO_USER_EMAIL
                    + " / " + DatabaseManager.DEMO_USER_PASSWORD);
            System.out.println("[CHAT]  /api/chat (conversations privees + liees a une reservation, JMS).");
            System.out.println("[INFO]  Appuyez sur Ctrl+C pour arreter proprement.");
            System.out.println("==========================================================");

            shutdownLatch.await();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException ex) {
            System.err.println("[ERREUR] Demarrage impossible : " + ex.getMessage());
            if (jmsPublisher != null) jmsPublisher.close();
            if (rmiServer != null) rmiServer.stop();
            if (tcpPresenceServer != null) tcpPresenceServer.close();
            soapServer.stop();
            restServer.stop();
        }
    }
}
