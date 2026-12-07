package com.masalle.server.service.exception;

/**
 * Session valide mais role ou ressource interdit : traduit en HTTP 403.
 */
public class ForbiddenException extends RuntimeException {
    public ForbiddenException(String message) {
        super(message);
    }
}
