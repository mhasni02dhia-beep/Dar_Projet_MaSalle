package com.masalle.server.presence;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Client TCP de presence : connexion + heartbeat periodique + ping, avec
 * fermeture propre (DISCONNECT + close socket + arret scheduler).
 */
public final class TcpPresenceConnector implements AutoCloseable {

    private final String host;
    private final int port;
    private final String clientId;
    private final String role;
    private final long heartbeatIntervalMillis;

    private Socket socket;
    private BufferedReader in;
    private BufferedWriter out;
    private ScheduledExecutorService scheduler;
    private final ReentrantLock ioLock = new ReentrantLock();
    private volatile boolean connected;

    public TcpPresenceConnector(String host, int port, String clientId, String role, long heartbeatIntervalMillis) {
        this.host = host == null || host.isBlank() ? "localhost" : host.trim();
        this.port = port;
        this.clientId = clientId;
        this.role = role == null || role.isBlank() ? "UNKNOWN" : role.trim();
        this.heartbeatIntervalMillis = heartbeatIntervalMillis > 0 ? heartbeatIntervalMillis : 5_000L;
    }

    public synchronized void connect() throws IOException {
        if (connected) {
            return;
        }
        socket = new Socket();
        socket.connect(new InetSocketAddress(host, port), 5_000);
        socket.setKeepAlive(true);
        in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        out = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
        readLine(); // HELLO
        String welcome = sendRequest("CLIENT " + clientId + " " + role + " " + hostNameSafe(), null);
        if (welcome == null || !welcome.startsWith("WELCOME")) {
            close();
            throw new IOException("Enregistrement presence refuse : " + welcome);
        }
        connected = true;
        scheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "masalle-presence-heartbeat");
            thread.setDaemon(true);
            return thread;
        });
        scheduler.scheduleWithFixedDelay(this::heartbeat,
                heartbeatIntervalMillis, heartbeatIntervalMillis, TimeUnit.MILLISECONDS);
    }

    public void heartbeat() {
        if (!connected) {
            return;
        }
        try {
            sendRequest("HEARTBEAT " + clientId, "OK");
        } catch (IOException ex) {
            // reconnexion geree par appelant / prochain heartbeat
        }
    }

    /** Envoie PING, attend PONG, retourne le timestamp serveur (epochMillis) ou -1. */
    public long ping() throws IOException {
        if (!connected) {
            return -1;
        }
        String response = sendRequest("PING", "PONG");
        if (response == null || !response.startsWith("PONG")) {
            return -1;
        }
        try {
            String[] parts = response.split("\\s+");
            return Long.parseLong(parts[1]);
        } catch (NumberFormatException | ArrayIndexOutOfBoundsException ex) {
            return -1;
        }
    }

    /** Retourne la reponse STATUS du serveur. */
    public String status() throws IOException {
        if (!connected) {
            return "STATUS KO non connecte";
        }
        return sendRequest("STATUS", "STATUS");
    }

    public boolean isConnected() {
        return connected && socket != null && !socket.isClosed();
    }

    public String getClientId() {
        return clientId;
    }

    /**
     * Envoie une requete synchronisee et renvoie la premiere ligne lue.
     * Le paramètre expectedPrefix est conservé pour la clarté ; la vérification
     * du préfixe est laissée à l'appelant.
     */
    private String sendRequest(String request, String expectedPrefix) throws IOException {
        ioLock.lock();
        try {
            if (out == null || in == null) {
                throw new IOException("Socket non connectee");
            }
            writeLine(request);
            String line = readLine();
            if (line == null) {
                throw new IOException("Connexion fermee par le serveur");
            }
            return line;
        } finally {
            ioLock.unlock();
        }
    }

    private String readLine() throws IOException {
        if (in == null) {
            return null;
        }
        return in.readLine();
    }

    private void writeLine(String line) throws IOException {
        if (out == null) {
            throw new IOException("Sortie non connectee");
        }
        out.write(line);
        out.write("\n");
        out.flush();
    }

    private static String hostNameSafe() {
        try {
            return java.net.InetAddress.getLocalHost().getHostName();
        } catch (IOException ex) {
            return "unknown-host";
        }
    }

    @Override
    public synchronized void close() {
        boolean wasConnected = connected;
        connected = false;
        if (scheduler != null) {
            scheduler.shutdownNow();
            scheduler = null;
        }
        if (wasConnected && out != null) {
            try {
                ioLock.lock();
                writeLine("DISCONNECT " + clientId);
                readLine(); // BYE
            } catch (IOException ignored) {
                // serveur peut-etre arrete
            } finally {
                ioLock.unlock();
            }
        }
        if (in != null) {
            try {
                in.close();
            } catch (IOException ignored) {
                // deja ferme
            }
            in = null;
        }
        if (out != null) {
            try {
                out.close();
            } catch (IOException ignored) {
                // deja ferme
            }
            out = null;
        }
        if (socket != null) {
            try {
                socket.close();
            } catch (IOException ignored) {
                // deja ferme
            }
            socket = null;
        }
    }
}
