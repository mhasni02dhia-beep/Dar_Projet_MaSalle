package com.masalle.server.presence;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Serveur TCP de presence / heartbeat, reel (ServerSocket + Socket, un thread
 * daemon par connexion), independant du chat JMS.
 *
 * Protocole ligne par ligne (UTF-8, termine par \n) :
 * <ul>
 *   <li>Serveur -&gt; {@code HELLO MaSalle-presence v1}</li>
 *   <li>{@code PING} -&gt; {@code PONG <epochMillis>}</li>
 *   <li>{@code STATUS} -&gt; {@code STATUS OK clients=N service=MaSalle}</li>
 *   <li>{@code CLIENT <id> [role] [host]} -&gt; {@code WELCOME <id>} ; enregistre la connexion + emet CONNECTED</li>
 *   <li>{@code HEARTBEAT <id>} -&gt; {@code OK} ; met a jour lastHeartbeat + emet HEARTBEAT</li>
 *   <li>{@code DISCONNECT <id>} -&gt; {@code BYE} ; retire le client + emet DISCONNECTED</li>
 *   <li>{@code QUIT} -&gt; {@code BYE} ; retire le client lie a cette connexion + emet DISCONNECTED</li>
 *   <li>Toute autre ligne -&gt; {@code ERROR commande inconnue}</li>
 * </ul>
 * Une connexion fermee retire automatiquement les clients enregistres dessus.
 * Un reaper periodique retire les clients dont le dernier heartbeat est trop
 * vieux ({@code staleTimeoutMillis}). Arret propre : ferme sockets, threads,
 * scheduler ; evenements DISCONNECTED emis pour les clients encore presents.
 */
public final class TcpPresenceServer implements AutoCloseable {

    private static final Logger LOGGER = Logger.getLogger(TcpPresenceServer.class.getName());
    private static final String HELLO = "HELLO MaSalle-presence v1";

    private final int port;
    private final String bindHost;
    private final long staleTimeoutMillis;
    private final long reapIntervalMillis;

    /** id client -> infos. */
    private final Map<String, TcpPresenceClient> clients = new ConcurrentHashMap<>();
    /** connexion -> id client (pour retrait a la fermeture de socket). */
    private final Map<String, String> clientByConnection = new ConcurrentHashMap<>();
    /** connexion -> socket, pour fermeture propre. */
    private final Map<String, Socket> sockets = new ConcurrentHashMap<>();
    private final List<Consumer<TcpPresenceEvent>> listeners = new CopyOnWriteArrayList<>();

    private final AtomicBoolean running = new AtomicBoolean();
    private ServerSocket serverSocket;
    private ExecutorService executor;
    private ScheduledExecutorService scheduler;
    private Thread acceptThread;
    private int actualPort = -1;

    public TcpPresenceServer() {
        this(defaultPort(), defaultBindHost(), defaultStaleTimeoutMillis());
    }

    public TcpPresenceServer(int port, String bindHost, long staleTimeoutMillis) {
        this.port = port;
        this.bindHost = bindHost == null || bindHost.isBlank() ? "0.0.0.0" : bindHost.trim();
        this.staleTimeoutMillis = staleTimeoutMillis > 0 ? staleTimeoutMillis : 30_000L;
        this.reapIntervalMillis = Math.max(500L, Math.min(5_000L, this.staleTimeoutMillis / 3));
    }

    public static int defaultPort() {
        return readInt("masalle.tcp.presence.port", "MASALLE_TCP_PRESENCE_PORT", 1108);
    }

    public static String defaultBindHost() {
        String v = firstNonBlank(System.getProperty("masalle.bind.host"),
                System.getenv("MASALLE_BIND_HOST"), "0.0.0.0");
        return v;
    }

    public static long defaultStaleTimeoutMillis() {
        return readInt("masalle.tcp.presence.timeoutMillis", "MASALLE_TCP_PRESENCE_TIMEOUT_MS", 30_000);
    }

    /** Ajoute un ecouteur d'evenements (CONNECTED / HEARTBEAT / DISCONNECTED). */
    public void addEventListener(Consumer<TcpPresenceEvent> listener) {
        if (listener != null) {
            listeners.add(listener);
        }
    }

    public synchronized void start() throws IOException {
        if (running.get()) {
            return;
        }
        serverSocket = new ServerSocket();
        serverSocket.setReuseAddress(true);
        serverSocket.bind(new InetSocketAddress(bindHost, port));
        actualPort = serverSocket.getLocalPort();
        running.set(true);

        executor = Executors.newCachedThreadPool(runnable -> {
            Thread thread = new Thread(runnable, "masalle-tcp-presence-conn");
            thread.setDaemon(true);
            return thread;
        });
        scheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "masalle-tcp-presence-reaper");
            thread.setDaemon(true);
            return thread;
        });
        scheduler.scheduleWithFixedDelay(this::reapStaleClients,
                reapIntervalMillis, reapIntervalMillis, TimeUnit.MILLISECONDS);

        acceptThread = new Thread(this::acceptLoop, "masalle-tcp-presence-accept");
        acceptThread.setDaemon(true);
        acceptThread.start();
        LOGGER.info(() -> "Serveur presence TCP ecoute sur "
                + bindHost + ":" + actualPort + " (staleTimeout=" + staleTimeoutMillis + "ms)");
    }

    public int getPort() {
        return actualPort > 0 ? actualPort : port;
    }

    public int getConnectedClientCount() {
        return clients.size();
    }

    public List<TcpPresenceClient> getConnectedClients() {
        List<TcpPresenceClient> snapshot = new ArrayList<>(clients.values());
        snapshot.sort(Comparator.comparing(TcpPresenceClient::connectedAt));
        return snapshot;
    }

    /** Verifie que le socket serveur est ouvert. */
    public boolean isUp() {
        ServerSocket s = serverSocket;
        return running.get() && s != null && !s.isClosed();
    }

    // ------------------------------------------------------------------

    private void acceptLoop() {
        while (running.get()) {
            try {
                Socket socket = serverSocket.accept();
                socket.setKeepAlive(true);
                String connectionId = UUID.randomUUID().toString();
                sockets.put(connectionId, socket);
                Socket clientSocket = socket;
                String connId = connectionId;
                Thread t = new Thread(() -> handleConnection(clientSocket, connId),
                        "masalle-tcp-presence-" + connectionId);
                t.setDaemon(true);
                t.start();
            } catch (SocketException ex) {
                if (running.get()) {
                    LOGGER.log(Level.WARNING, "Erreur accept TCP presence", ex);
                }
                break;
            } catch (IOException ex) {
                if (running.get()) {
                    LOGGER.log(Level.WARNING, "Erreur accept TCP presence", ex);
                }
            }
        }
    }

    private void handleConnection(Socket socket, String connectionId) {
        String remote = socket.getInetAddress() == null ? "" : socket.getInetAddress().getHostAddress();
        try (BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
             BufferedWriter out = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8))) {
            writeLine(out, HELLO);
            // On laisse le reaper gerer les inactifs ; pas de SO_TIMEOUT dur qui
            // tuerait une connexion saine silencieuse.
            socket.setSoTimeout(10_000);
            String line;
            while (running.get() && !socket.isClosed()) {
                try {
                    line = in.readLine();
                } catch (SocketTimeoutException timeout) {
                    continue;
                }
                if (line == null) {
                    break; // client ferme
                }
                String response = processLine(line.trim(), connectionId, remote);
                writeLine(out, response);
                if ("BYE".equals(response)) {
                    break;
                }
            }
        } catch (IOException ex) {
            // deconnexion brutale : traitee dans le finally
        } finally {
            removeConnectionClients(connectionId, remote, "socket fermee");
            sockets.remove(connectionId);
            try {
                socket.close();
            } catch (IOException ignored) {
                // deja ferme
            }
        }
    }

    private String processLine(String line, String connectionId, String remoteAddress) {
        if (line.isEmpty()) {
            return "ERROR commande vide";
        }
        String[] parts = line.split("\\s+", 3);
        String command = parts[0].toUpperCase();
        return switch (command) {
            case "PING" -> "PONG " + System.currentTimeMillis();
            case "STATUS" -> "STATUS OK clients=" + clients.size() + " service=MaSalle tcpPort=" + getPort();
            case "CLIENT" -> handleClientRegister(parts, connectionId, remoteAddress);
            case "HEARTBEAT" -> handleHeartbeat(parts, connectionId, remoteAddress);
            case "DISCONNECT" -> handleDisconnect(parts, connectionId, remoteAddress);
            case "QUIT" -> handleQuit(connectionId, remoteAddress);
            default -> "ERROR commande inconnue";
        };
    }

    private String handleClientRegister(String[] parts, String connectionId, String remoteAddress) {
        if (parts.length < 2 || parts[1].isBlank()) {
            return "ERROR CLIENT attendu : CLIENT <id> [role] [host]";
        }
        String clientId = parts[1].trim();
        String rest = parts.length >= 3 ? parts[2].trim() : "";
        String[] roleHost = rest.isEmpty() ? new String[0] : rest.split("\\s+", 2);
        String role = roleHost.length >= 1 && !roleHost[0].isBlank() ? roleHost[0] : "UNKNOWN";
        String host = roleHost.length >= 2 && !roleHost[1].isBlank() ? roleHost[1].trim() : remoteAddress;

        // Si le client reapparait sous le meme id sur une autre connexion, on
        // retire d'abord l'entree precedente proprement.
        TcpPresenceClient previous = clients.remove(clientId);
        if (previous != null) {
            String oldConn = previous.connectionId();
            clientByConnection.remove(oldConn, clientId);
            emit(new TcpPresenceEvent(TcpPresenceEvent.Type.DISCONNECTED, clientId, previous.role(),
                    previous.remoteAddress(), Instant.now(), "re-register"));
        }
        // Si cette connexion avait deja enregistre un autre id, on le retire.
        String existingOnConnection = clientByConnection.put(connectionId, clientId);
        if (existingOnConnection != null && !existingOnConnection.equals(clientId)) {
            TcpPresenceClient removed = clients.remove(existingOnConnection);
            if (removed != null) {
                emit(new TcpPresenceEvent(TcpPresenceEvent.Type.DISCONNECTED, existingOnConnection,
                        removed.role(), removed.remoteAddress(), Instant.now(), "re-register same connection"));
            }
        }

        Instant now = Instant.now();
        clients.put(clientId, new TcpPresenceClient(clientId, role, host, now, now, connectionId));
        emit(new TcpPresenceEvent(TcpPresenceEvent.Type.CONNECTED, clientId, role, host, now, "registered"));
        return "WELCOME " + clientId;
    }

    private String handleHeartbeat(String[] parts, String connectionId, String remoteAddress) {
        String clientId = parts.length >= 2 ? parts[1].trim() : clientByConnection.get(connectionId);
        if (clientId == null || clientId.isBlank()) {
            return "ERROR HEARTBEAT attendu : HEARTBEAT <id>";
        }
        Instant now = Instant.now();
        TcpPresenceClient existing = clients.get(clientId);
        if (existing == null) {
            // Heartbeat d'un client inconnu : on l'enregistre implicitement.
            clients.put(clientId, new TcpPresenceClient(clientId, "UNKNOWN", remoteAddress, now, now, connectionId));
            clientByConnection.put(connectionId, clientId);
            emit(new TcpPresenceEvent(TcpPresenceEvent.Type.CONNECTED, clientId, "UNKNOWN", remoteAddress, now,
                    "implicit register via heartbeat"));
        } else {
            clients.put(clientId, existing.withHeartbeat(now));
        }
        TcpPresenceClient current = clients.get(clientId);
        emit(new TcpPresenceEvent(TcpPresenceEvent.Type.HEARTBEAT, clientId,
                current == null ? "UNKNOWN" : current.role(),
                current == null ? remoteAddress : current.remoteAddress(), now, "heartbeat"));
        return "OK";
    }

    private String handleDisconnect(String[] parts, String connectionId, String remoteAddress) {
        String clientId = parts.length >= 2 ? parts[1].trim() : clientByConnection.get(connectionId);
        if (clientId == null || clientId.isBlank()) {
            return "ERROR DISCONNECT attendu : DISCONNECT <id>";
        }
        removeClient(clientId, remoteAddress, "disconnect");
        return "BYE";
    }

    private String handleQuit(String connectionId, String remoteAddress) {
        removeConnectionClients(connectionId, remoteAddress, "quit");
        return "BYE";
    }

    private void removeClient(String clientId, String remoteAddress, String reason) {
        TcpPresenceClient removed = clients.remove(clientId);
        if (removed != null) {
            clientByConnection.remove(removed.connectionId(), clientId);
            emit(new TcpPresenceEvent(TcpPresenceEvent.Type.DISCONNECTED, clientId, removed.role(),
                    removed.remoteAddress(), Instant.now(), reason));
        } else {
            clientByConnection.values().removeIf(clientId::equals);
        }
    }

    private void removeConnectionClients(String connectionId, String remoteAddress, String reason) {
        String clientId = clientByConnection.remove(connectionId);
        if (clientId != null) {
            removeClient(clientId, remoteAddress, reason);
        }
    }

    private void reapStaleClients() {
        long cutoff = System.currentTimeMillis() - staleTimeoutMillis;
        for (TcpPresenceClient client : clients.values()) {
            if (client.lastHeartbeat().toEpochMilli() < cutoff) {
                LOGGER.info(() -> "Client presence inactif retire : " + client.clientId());
                removeClient(client.clientId(), client.remoteAddress(), "heartbeat timeout");
            }
        }
    }

    private void emit(TcpPresenceEvent event) {
        for (Consumer<TcpPresenceEvent> listener : listeners) {
            try {
                listener.accept(event);
            } catch (RuntimeException ex) {
                LOGGER.log(Level.WARNING, "Erreur ecouteur presence", ex);
            }
        }
    }

    private static void writeLine(BufferedWriter out, String line) throws IOException {
        out.write(line);
        out.write("\n");
        out.flush();
    }

    // ------------------------------------------------------------------

    @Override
    public synchronized void close() {
        if (!running.getAndSet(false)) {
            return;
        }
        // Ferme socket serveur + clients.
        try {
            if (serverSocket != null) {
                serverSocket.close();
            }
        } catch (IOException ignored) {
            // arret
        }
        for (Socket socket : new ArrayList<>(sockets.values())) {
            try {
                socket.close();
            } catch (IOException ignored) {
                // arret
            }
        }
        sockets.clear();
        if (scheduler != null) {
            scheduler.shutdownNow();
        }
        if (executor != null) {
            executor.shutdownNow();
        }
        // Emet DISCONNECTED pour les clients encore presents.
        for (TcpPresenceClient client : clients.values()) {
            emit(new TcpPresenceEvent(TcpPresenceEvent.Type.DISCONNECTED, client.clientId(), client.role(),
                    client.remoteAddress(), Instant.now(), "server shutdown"));
        }
        clients.clear();
        clientByConnection.clear();
        if (acceptThread != null) {
            acceptThread.interrupt();
        }
        LOGGER.info("Serveur presence TCP arrete.");
    }

    // ------------------------------------------------------------------

    private static int readInt(String property, String env, int defaultValue) {
        String value = firstNonBlank(System.getProperty(property), System.getenv(env));
        if (value == null) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException ex) {
            return defaultValue;
        }
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value.trim();
            }
        }
        return null;
    }
}
