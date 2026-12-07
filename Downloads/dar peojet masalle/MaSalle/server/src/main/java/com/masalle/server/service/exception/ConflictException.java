package com.masalle.server.service.exception;

/**
 * Conflit metier : chevauchement, salle indisponible, doublon, historique existant.
 * Le mapper REST la traduit en HTTP 409.
 */
public class ConflictException extends RuntimeException {
    public ConflictException(String message) {
        super(message);
    }
}
