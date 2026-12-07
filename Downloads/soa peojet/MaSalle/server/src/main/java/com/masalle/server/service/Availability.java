package com.masalle.server.service;

/**
 * Resultat interne d'une verification de disponibilite.
 * Il sera converti en reponse JAXB par le service SOAP.
 */
public record Availability(long roomId, String roomName, int capacity,
                           boolean available, String message) {
}
