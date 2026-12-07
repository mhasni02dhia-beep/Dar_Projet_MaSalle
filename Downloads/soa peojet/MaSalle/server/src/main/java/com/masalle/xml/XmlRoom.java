package com.masalle.xml;

/**
 * Representation simplifiee d'une salle lue dans rooms.xml.
 */
public record XmlRoom(String id, String name, String roomType, String location,
                      String equipment, String status, int capacity) {
}
