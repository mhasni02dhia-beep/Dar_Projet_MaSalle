package com.masalle.server.service.exception;

/**
 * Ressource inexistante. Le mapper REST la traduit en HTTP 404.
 */
public class NotFoundException extends RuntimeException {
    public NotFoundException(String message) {
        super(message);
    }
}
