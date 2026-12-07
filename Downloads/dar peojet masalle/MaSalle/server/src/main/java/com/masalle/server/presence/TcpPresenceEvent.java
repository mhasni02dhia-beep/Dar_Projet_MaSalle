package com.masalle.server.presence;

import java.time.Instant;

/**
 * Evenement de presence TCP emis lorsqu'un client se connecte, envoie un
 * heartbeat, ou se deconnecte.
 */
public record TcpPresenceEvent(
        Type type,
        String clientId,
        String role,
        String remoteAddress,
        Instant at,
        String detail) {

    public enum Type {
        CONNECTED,
        HEARTBEAT,
        DISCONNECTED
    }
}
