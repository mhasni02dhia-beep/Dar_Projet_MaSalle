package com.masalle.server.dao;

/**
 * Enveloppe non verifiee des erreurs JDBC, afin de ne pas polluer les signatures
 * de la couche metier avec des SQLException.
 */
public class DataAccessException extends RuntimeException {
    public DataAccessException(String message, Throwable cause) {
        super(message, cause);
    }
}
