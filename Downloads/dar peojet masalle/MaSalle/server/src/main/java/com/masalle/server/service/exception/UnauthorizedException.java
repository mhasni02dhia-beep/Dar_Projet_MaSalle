package com.masalle.server.service.exception;

/**
 * Absence de session valide : traduit en HTTP 401.
 */
public class UnauthorizedException extends RuntimeException {
    public UnauthorizedException(String message) {
        super(message);
    }
}
