package com.masalle.client.presence;

import org.junit.jupiter.api.Test;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Test reel du connecteur TCP presence : connexion, PING/PONG, STATUS,
 * heartbeat, DISCONNECT, connexion refusee, fermeture propre.
 */
class TcpPresenceConnectorTest {

    @Test
    void connectPingHeartbeatStatusDisconnect() throws Exception {
        ServerSocket server = new ServerSocket(0);
        CopyOnWriteArrayList<String> received = new CopyOnWriteArrayList<>();
        CountDownLatch disconnected = new CountDownLatch(1);
        Thread serverThread = new Thread(() -> serveOnce(server, received, disconnected), "stub-presence");
        serverThread.setDaemon(true);
        serverThread.start();

        try (TcpPresenceConnector connector =
                     new TcpPresenceConnector("127.0.0.1", server.getLocalPort(), "test-client", "USER", 60_000)) {
            connector.connect();
            assertTrue(connector.isConnected());

            long pong = connector.ping();
            assertTrue(pong > 0, "PONG attendu");

            connector.heartbeat(); // un heartbeat renvoie OK ; pas d'exception
            String status = connector.status();
            assertTrue(status.startsWith("STATUS"), status);
        }
        // close() a envoye DISCONNECT + BYE
        assertTrue(disconnected.await(5, TimeUnit.SECONDS));
        assertTrue(received.stream().anyMatch(l -> l.startsWith("CLIENT test-client")));
        assertTrue(received.stream().anyMatch(l -> l.startsWith("HEARTBEAT test-client")));
        server.close();
    }

    @Test
    void connectRefusedOnClosedPortThrows() throws Exception {
        int port;
        try (ServerSocket probe = new ServerSocket(0)) {
            port = probe.getLocalPort();
        }
        TcpPresenceConnector connector = new TcpPresenceConnector("127.0.0.1", port, "x", "USER", 60_000);
        boolean failed = false;
        try {
            connector.connect();
        } catch (IOException expected) {
            failed = true;
        }
        assertTrue(failed);
        assertFalse(connector.isConnected());
        connector.close(); // idempotent, ne bloque pas
    }

    @Test
    void pingWhenNotConnectedReturnsMinusOne() throws Exception {
        TcpPresenceConnector connector = new TcpPresenceConnector("127.0.0.1", 1, "x", "USER", 60_000);
        assertTrue(connector.ping() == -1);
        connector.close();
    }

    private static void serveOnce(ServerSocket server, CopyOnWriteArrayList<String> received,
                                  CountDownLatch disconnected) {
        try (Socket socket = server.accept();
             BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
             BufferedWriter out = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8))) {
            out.write("HELLO MaSalle-presence v1\n");
            out.flush();
            String line;
            boolean registered = false;
            while ((line = in.readLine()) != null) {
                received.add(line);
                String command = line.isEmpty() ? "" : line.split("\\s+", 2)[0];
                switch (command) {
                    case "CLIENT" -> {
                        out.write("WELCOME test-client\n");
                        out.flush();
                        registered = true;
                    }
                    case "PING" -> {
                        out.write("PONG " + System.currentTimeMillis() + "\n");
                        out.flush();
                    }
                    case "HEARTBEAT" -> {
                        out.write("OK\n");
                        out.flush();
                    }
                    case "STATUS" -> {
                        out.write("STATUS OK clients=1\n");
                        out.flush();
                    }
                    case "DISCONNECT" -> {
                        out.write("BYE\n");
                        out.flush();
                        disconnected.countDown();
                        return;
                    }
                    default -> {
                        out.write("ERROR\n");
                        out.flush();
                    }
                }
            }
        } catch (IOException ex) {
            disconnected.countDown();
        }
    }
}
