package com.masalle.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

/**
 * Configuration centrale, partagee par le serveur et le client.
 *
 * Chaque valeur peut etre fournie par une propriete systeme Java {@code -D...}
 * OU par une variable d'environnement, sans modifier le code. La propriete
 * systeme a priorite. Valeurs par defaut localhost pour le developpement local.
 *
 * <h2>Deploiement multi-VM</h2>
 * <pre>
 *   VM1 serveur : MASALLE_SERVER_HOST=IP_VM1  (adresse annoncee aux clients)
 *                 masalle.bind.host=0.0.0.0   (adresse d'ecoute ; defaut 0.0.0.0)
 *                 MASALLE_RMI_HOST=IP_VM1
 *                 -Djava.rmi.server.hostname=IP_VM1
 *                 MASALLE_JMS_URL=tcp://IP_VM1:61616
 *                 MASALLE_DATA_DIR=/var/lib/masalle/data
 *   VM2/VM3 client : MASALLE_SERVER_HOST=IP_VM1
 *                 ou MASALLE_REST_URL=http://IP_VM1:8080/api
 *                    MASALLE_SOAP_URL=http://IP_VM1:8081/ws/reservation
 *                    MASALLE_RMI_HOST=IP_VM1
 *                    MASALLE_JMS_URL=tcp://IP_VM1:61616
 *                    MASALLE_CLIENT_HOST=IP_VMn (IP du client pour callbacks RMI)
 *                    MASALLE_RMI_CALLBACK_PORT=1102 (distinct si plusieurs clients/machine)
 * </pre>
 *
 * Variables d'environnement correspondantes : MASALLE_SERVER_HOST,
 * MASALLE_REST_URL, MASALLE_SOAP_URL, MASALLE_RMI_HOST, MASALLE_RMI_PORT,
 * MASALLE_JMS_URL, MASALLE_JMS_USER, MASALLE_JMS_PASSWORD, MASALLE_DATA_DIR.
 */
public final class AppConfig {

    private static final int DEFAULT_REST_PORT = 8080;
    private static final int DEFAULT_SOAP_PORT = 8081;
    private static final int DEFAULT_RMI_PORT = 1099;
    private static final int DEFAULT_RMI_RESERVATION_PORT = 1100;
    private static final int DEFAULT_RMI_NOTIFICATION_PORT = 1101;
    private static final int DEFAULT_RMI_CALLBACK_PORT = 1102;
    private static final int DEFAULT_JMS_PORT = 61616;
    private static final String DEFAULT_RMI_SERVICE_NAME = "MaSalleNotifications";
    private static final String DEFAULT_BIND_HOST = "0.0.0.0";

    private AppConfig() {
    }

    // ------------------------------------------------------------------
    // Adresse du serveur
    // ------------------------------------------------------------------

    /** Adresse annoncee aux clients (IP reelle de VM1 ; defaut localhost). */
    public static String serverHost() {
        String value = firstNonBlank(
                System.getProperty("masalle.server.host"),
                System.getenv("MASALLE_SERVER_HOST"));
        return value == null ? "localhost" : value.trim();
    }

    /** Adresse d'ecoute du serveur (0.0.0.0 = toutes interfaces IPv4). */
    public static String bindHost() {
        String value = firstNonBlank(
                System.getProperty("masalle.bind.host"),
                System.getenv("MASALLE_BIND_HOST"));
        return value == null ? DEFAULT_BIND_HOST : value.trim();
    }

    /** Adresse propre du client, annoncee pour ses callbacks RMI. */
    public static String clientHost() {
        String value = firstNonBlank(
                System.getProperty("masalle.client.host"),
                System.getenv("MASALLE_CLIENT_HOST"));
        return value; // null = auto (java.rmi.server.hostname)
    }

    // ------------------------------------------------------------------
    // REST
    // ------------------------------------------------------------------

    public static int restPort() {
        return readInt("masalle.rest.port", DEFAULT_REST_PORT);
    }

    public static String restBaseUri() {
        String configured = firstNonBlank(
                System.getProperty("masalle.rest.url"),
                System.getenv("MASALLE_REST_URL"));
        if (configured != null) {
            return stripTrailingSlash(configured);
        }
        return "http://" + serverHost() + ":" + restPort() + "/api";
    }

    // ------------------------------------------------------------------
    // SOAP
    // ------------------------------------------------------------------

    public static int soapPort() {
        return readInt("masalle.soap.port", DEFAULT_SOAP_PORT);
    }

    public static String soapUrl() {
        String configured = firstNonBlank(
                System.getProperty("masalle.soap.url"),
                System.getenv("MASALLE_SOAP_URL"));
        if (configured != null) {
            return stripTrailingSlash(configured);
        }
        return "http://" + serverHost() + ":" + soapPort() + "/ws/reservation";
    }

    public static String soapWsdlUrl() {
        return soapUrl() + "?wsdl";
    }

    // ------------------------------------------------------------------
    // RMI
    // ------------------------------------------------------------------

    public static String rmiHost() {
        String value = firstNonBlank(
                System.getProperty("masalle.rmi.host"),
                System.getenv("MASALLE_RMI_HOST"),
                serverHost());
        return value == null ? "localhost" : value.trim();
    }

    public static int rmiPort() {
        return readInt("masalle.rmi.port", DEFAULT_RMI_PORT);
    }

    public static int rmiReservationPort() {
        return readInt("masalle.rmi.reservation.port", DEFAULT_RMI_RESERVATION_PORT);
    }

    public static int rmiNotificationPort() {
        return readInt("masalle.rmi.notification.port", DEFAULT_RMI_NOTIFICATION_PORT);
    }

    public static int rmiCallbackPort() {
        return readInt("masalle.rmi.callback.port", DEFAULT_RMI_CALLBACK_PORT);
    }

    /** Port serveur TCP presence + heartbeat. */
    public static int tcpPresencePort() {
        return readInt("masalle.tcp.presence.port", 1108);
    }

    /** Adresse du serveur presence TCP (defaut : serveur principal). */
    public static String tcpPresenceHost() {
        String value = firstNonBlank(
                System.getProperty("masalle.tcp.presence.host"),
                System.getenv("MASALLE_TCP_PRESENCE_HOST"),
                serverHost());
        return value == null ? "localhost" : value.trim();
    }

    public static String rmiServiceName() {
        String value = firstNonBlank(
                System.getProperty("masalle.rmi.name"),
                System.getenv("MASALLE_RMI_NAME"));
        return value == null || value.isBlank() ? DEFAULT_RMI_SERVICE_NAME : value.trim();
    }

    public static String rmiUrl() {
        String configured = firstNonBlank(
                System.getProperty("masalle.rmi.url"),
                System.getenv("MASALLE_RMI_URL"));
        if (configured != null) {
            return stripTrailingSlash(configured);
        }
        return "rmi://" + rmiHost() + ":" + rmiPort() + "/" + rmiServiceName();
    }

    // ---- URIs locales (bind), distinctes de l'adresse annoncee --------

    /** URI d'ecoute REST locale : toutes interfaces. */
    public static String restBindUri(int port) {
        return "http://" + bindHost() + ":" + port + "/api";
    }

    /** URI SOAP d'ecoute locale : toutes interfaces. */
    public static String soapBindUrl(int port) {
        return "http://" + bindHost() + ":" + port + "/ws/reservation";
    }

    /** Conserve pour compatibilite. */
    public static String restLocalBaseUri(int port) {
        return "http://localhost:" + port + "/api";
    }

    public static String soapLocalUrl(int port) {
        return "http://localhost:" + port + "/ws/reservation";
    }

    public static String rmiLocalUrl(int port) {
        return "rmi://localhost:" + port + "/" + rmiServiceName();
    }

    // ------------------------------------------------------------------
    // JMS (Apache ActiveMQ Artemis, API Jakarta JMS)
    // ------------------------------------------------------------------

    public static boolean jmsEnabled() {
        return Boolean.parseBoolean(firstNonBlank(
                System.getProperty("masalle.jms.enabled"),
                System.getenv("MASALLE_JMS_ENABLED"), "true"));
    }

    public static String jmsUrl() {
        String value = firstNonBlank(
                System.getProperty("masalle.jms.url"),
                System.getenv("MASALLE_JMS_URL"));
        if (value != null) {
            return value.trim();
        }
        return "tcp://" + serverHost() + ":" + DEFAULT_JMS_PORT;
    }

    public static String jmsUser() {
        return firstNonBlank(
                System.getProperty("masalle.jms.user"),
                System.getenv("MASALLE_JMS_USER"), "artemis");
    }

    public static String jmsPassword() {
        return firstNonBlank(
                System.getProperty("masalle.jms.password"),
                System.getenv("MASALLE_JMS_PASSWORD"), "artemis");
    }

    public static String jmsNotificationTopic() {
        String value = firstNonBlank(
                System.getProperty("masalle.jms.topic"),
                System.getenv("MASALLE_JMS_TOPIC"));
        return value == null ? "room.notifications" : value.trim();
    }

    // ------------------------------------------------------------------
    // Persistance
    // ------------------------------------------------------------------

    public static Path projectRoot() {
        Path current = Path.of(System.getProperty("user.dir", ".")).toAbsolutePath().normalize();
        Path candidate = current;
        for (int i = 0; i < 5 && candidate != null; i++) {
            if (isMaSalleRoot(candidate)) {
                return candidate;
            }
            candidate = candidate.getParent();
        }
        return current;
    }

    private static boolean isMaSalleRoot(Path directory) {
        Path pom = directory.resolve("pom.xml");
        if (!Files.isRegularFile(pom)) {
            return false;
        }
        try {
            String content = Files.readString(pom, StandardCharsets.UTF_8);
            return content.contains("masalle-parent");
        } catch (IOException ex) {
            return false;
        }
    }

    public static Path dataDir() {
        String configured = firstNonBlank(
                System.getProperty("masalle.data.dir"),
                System.getenv("MASALLE_DATA_DIR"));
        if (configured != null) {
            return Path.of(configured).toAbsolutePath().normalize();
        }
        return projectRoot().resolve("data");
    }

    public static Path databasePath() {
        String configured = firstNonBlank(
                System.getProperty("masalle.db.path"),
                System.getenv("MASALLE_DB_PATH"));
        if (configured != null) {
            return Path.of(configured).toAbsolutePath().normalize();
        }
        return dataDir().resolve("masalle.db");
    }

    // ------------------------------------------------------------------
    // Interne
    // ------------------------------------------------------------------

    private static int readInt(String property, int defaultValue) {
        String value = firstNonBlank(System.getProperty(property),
                System.getenv(property.replace('.', '_').toUpperCase()));
        if (value == null) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException ex) {
            return defaultValue;
        }
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
    }

    private static String stripTrailingSlash(String value) {
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }

    public static Optional<String> describe() {
        return Optional.of("REST=" + restBaseUri() + ", SOAP=" + soapUrl()
                + ", RMI=" + rmiUrl() + ", JMS=" + jmsUrl() + ", DB=" + databasePath());
    }
}
