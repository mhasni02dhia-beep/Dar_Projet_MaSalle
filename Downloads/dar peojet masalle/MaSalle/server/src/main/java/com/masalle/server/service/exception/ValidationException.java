package com.masalle.server.service.exception;

/**
 * Erreur de validation fonctionnelle (champ manquant, date invalide, capacite...).
 * Le mapper REST la traduit en HTTP 400.
 */
public class ValidationException extends RuntimeException {
    public ValidationException(String message) {
        super(message);
    }
}
