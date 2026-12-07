package com.masalle.client.api;

/**
 * Exception levee par les clients REST et SOAP.
 * Pour REST, status contient le code HTTP renvoye par le serveur.
 */
public class ApiException extends RuntimeException {
    private final int status;

    public ApiException(int status, String message) {
        super(message);
        this.status = status;
    }

    public ApiException(String message, Throwable cause) {
        super(message, cause);
        this.status = 0;
    }

    public int getStatus() {
        return status;
    }
}
