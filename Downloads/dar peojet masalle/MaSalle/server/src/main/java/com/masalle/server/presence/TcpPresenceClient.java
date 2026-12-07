package com.masalle.server.presence;

import java.time.Instant;

/**
 * Client presente au serveur de presence TCP. Les horodatages permettent de
 * detecter les clients disparus sans se reposer sur une fermeture propre.
 */
public record TcpPresenceClient(
        String clientId,
        String role,
        String remoteAddress,
        Instant connectedAt,
        Instant lastHeartbeat,
        String connectionId) {

    public TcpPresenceClient withHeartbeat(Instant at) {
        return new TcpPresenceClient(clientId, role, remoteAddress, connectedAt, at, connectionId);
    }
}
