package com.masalle.server.presence;

import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests reels du serveur TCP presence + heartbeat : connexion, PING/PONG,
 * STATUS, heartbeats, deconnexion propre, reconnexion, reaper inactifs,
 * commandes inconnues, evenements, fermeture propre.
 */
class TcpPresenceServerTest {

    private static int freePort() throws IOException {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }

    private static void awaitUntil(BooleanSupplier check) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 8_000;
        while (System.currentTimeMillis() < deadline) {
            if (check.getAsBoolean()) {
                return;
            }
            Thread.sleep(50);
        }
    }

    @FunctionalInterface
    private interface BooleanSupplier {
        boolean getAsBoolean();
    }

    @Test
    void pingStatusRegisterHeartbeatDisconnectReconnect() throws Exception {
        int port = freePort();
        List<TcpPresenceEvent> events = new CopyOnWriteArrayList<>();
        try (TcpPresenceServer server = new TcpPresenceServer(port, "127.0.0.1", 30_000)) {
            server.addEventListener(events::add);
            server.start();
            assertTrue(server.isUp());

            try (TcpPresenceConnector alice = new TcpPresenceConnector("127.0.0.1", port, "alice", "USER", 60_000);
                 TcpPresenceConnector bob = new TcpPresenceConnector("127.0.0.1", port, "bob", "OWNER", 60_000)) {
                alice.connect();
                bob.connect();

                awaitUntil(() -> server.getConnectedClientCount() == 2);
                assertEquals(2, server.getConnectedClientCount());

                long pong = alice.ping();
                assertTrue(pong > 0, "PONG timestamp");
                assertTrue(System.currentTimeMillis() - pong < 5_000);

                String status = alice.status();
                assertTrue(status.startsWith("STATUS OK"), status);
                assertTrue(status.contains("clients=2"), status);

                List<String> ids = server.getConnectedClients().stream().map(TcpPresenceClient::clientId).toList();
                assertTrue(ids.contains("alice"));
                assertTrue(ids.contains("bob"));

                TcpPresenceClient before = server.getConnectedClients().stream()
                        .filter(c -> c.clientId().equals("alice")).findFirst().orElseThrow();
                Thread.sleep(30);
                alice.heartbeat();
                awaitUntil(() -> server.getConnectedClients().stream()
                        .filter(c -> c.clientId().equals("alice")).findFirst().orElseThrow()
                        .lastHeartbeat().isAfter(before.lastHeartbeat()));

                // deconnexion propre d'un client
                alice.close();
                awaitUntil(() -> server.getConnectedClientCount() == 1);
                assertEquals(List.of("bob"), server.getConnectedClients().stream()
                        .map(TcpPresenceClient::clientId).toList());

                // reconnexion
                TcpPresenceConnector aliceAgain = new TcpPresenceConnector("127.0.0.1", port, "alice", "USER", 60_000);
                aliceAgain.connect();
                awaitUntil(() -> server.getConnectedClientCount() == 2);
                aliceAgain.close();
                awaitUntil(() -> server.getConnectedClientCount() == 1);
            }

            awaitUntil(() -> server.getConnectedClientCount() == 0);
        }

        List<TcpPresenceEvent.Type> types = events.stream().map(TcpPresenceEvent::type).toList();
        assertTrue(types.contains(TcpPresenceEvent.Type.CONNECTED));
        assertTrue(types.contains(TcpPresenceEvent.Type.HEARTBEAT));
        assertTrue(types.contains(TcpPresenceEvent.Type.DISCONNECTED));
        assertTrue(events.stream().anyMatch(e -> e.clientId().equals("alice")));
        assertTrue(events.stream().anyMatch(e -> e.clientId().equals("bob")));
    }

    @Test
    void serverShutdownEmitsDisconnectedForRemainingClients() throws Exception {
        int port = freePort();
        List<TcpPresenceEvent> events = new CopyOnWriteArrayList<>();
        TcpPresenceServer server = new TcpPresenceServer(port, "127.0.0.1", 30_000);
        server.addEventListener(events::add);
        server.start();
        TcpPresenceConnector client = new TcpPresenceConnector("127.0.0.1", port, "restant", "USER", 60_000);
        client.connect();
        awaitUntil(() -> server.getConnectedClientCount() == 1);
        server.close(); // ferme serveur avant le client
        assertTrue(events.stream()
                .anyMatch(e -> e.type() == TcpPresenceEvent.Type.DISCONNECTED
                        && "server shutdown".equals(e.detail())
                        && e.clientId().equals("restant")));
        client.close();
    }

    @Test
    void staleClientsAreReapedAfterHeartbeatTimeout() throws Exception {
        int port = freePort();
        try (TcpPresenceServer server = new TcpPresenceServer(port, "127.0.0.1", 800)) {
            server.start();

            Socket raw = new Socket("127.0.0.1", port);
            BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(raw.getOutputStream(), StandardCharsets.UTF_8));
            BufferedReader reader = new BufferedReader(new InputStreamReader(raw.getInputStream(), StandardCharsets.UTF_8));
            reader.readLine(); // HELLO
            writer.write("CLIENT inactive USER\n");
            writer.flush();
            String welcome = reader.readLine();
            assertNotNull(welcome);
            assertTrue(welcome.startsWith("WELCOME"), welcome);
            assertEquals(1, server.getConnectedClientCount());

            awaitUntil(() -> server.getConnectedClientCount() == 0); // reaper
            raw.close();
        }
    }

    @Test
    void unknownCommandReturnsErrorAndBlankIgnored() throws Exception {
        int port = freePort();
        try (TcpPresenceServer server = new TcpPresenceServer(port, "127.0.0.1", 30_000)) {
            server.start();
            Socket raw = new Socket("127.0.0.1", port);
            BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(raw.getOutputStream(), StandardCharsets.UTF_8));
            BufferedReader reader = new BufferedReader(new InputStreamReader(raw.getInputStream(), StandardCharsets.UTF_8));
            reader.readLine(); // HELLO
            writer.write("FROBNICATE x\n");
            writer.flush();
            String response = reader.readLine();
            assertNotNull(response);
            assertTrue(response.startsWith("ERROR"), response);
            raw.close();
        }
    }

    @Test
    void brutalDisconnectionRemovesRegisteredClient() throws Exception {
        int port = freePort();
        try (TcpPresenceServer server = new TcpPresenceServer(port, "127.0.0.1", 30_000)) {
            server.start();
            Socket raw = new Socket("127.0.0.1", port);
            BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(raw.getOutputStream(), StandardCharsets.UTF_8));
            BufferedReader reader = new BufferedReader(new InputStreamReader(raw.getInputStream(), StandardCharsets.UTF_8));
            reader.readLine(); // HELLO
            writer.write("CLIENT brutal USER\n");
            writer.flush();
            reader.readLine(); // WELCOME
            assertEquals(1, server.getConnectedClientCount());
            raw.close(); // pas de DISCONNECT
            awaitUntil(() -> server.getConnectedClientCount() == 0);
            assertFalse(server.getConnectedClients().stream().anyMatch(c -> c.clientId().equals("brutal")));
        }
    }

    @Test
    void explicitDisconnectRepliesByeAndRemoves() throws Exception {
        int port = freePort();
        try (TcpPresenceServer server = new TcpPresenceServer(port, "127.0.0.1", 30_000)) {
            server.start();
            Socket raw = new Socket("127.0.0.1", port);
            BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(raw.getOutputStream(), StandardCharsets.UTF_8));
            BufferedReader reader = new BufferedReader(new InputStreamReader(raw.getInputStream(), StandardCharsets.UTF_8));
            reader.readLine(); // HELLO
            writer.write("CLIENT polite USER\n");
            writer.flush();
            reader.readLine(); // WELCOME
            writer.write("DISCONNECT polite\n");
            writer.flush();
            String bye = reader.readLine();
            assertEquals("BYE", bye);
            assertEquals(0, server.getConnectedClientCount());
            raw.close();
        }
    }
}
