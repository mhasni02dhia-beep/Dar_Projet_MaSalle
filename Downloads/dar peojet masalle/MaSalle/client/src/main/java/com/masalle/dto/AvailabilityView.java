package com.masalle.dto;

import java.io.Serial;
import java.io.Serializable;

/**
 * Resultat de verification de disponibilite renvoye par RMI (et reutilisable
 * par REST/SOAP). Version Serializable du type interne serveur.
 */
public class AvailabilityView implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private long roomId;
    private String roomName;
    private int capacity;
    private boolean available;
    private String message;

    public AvailabilityView() {
    }

    public AvailabilityView(long roomId, String roomName, int capacity, boolean available, String message) {
        this.roomId = roomId;
        this.roomName = roomName;
        this.capacity = capacity;
        this.available = available;
        this.message = message;
    }

    public long getRoomId() {
        return roomId;
    }

    public void setRoomId(long roomId) {
        this.roomId = roomId;
    }

    public String getRoomName() {
        return roomName;
    }

    public void setRoomName(String roomName) {
        this.roomName = roomName;
    }

    public int getCapacity() {
        return capacity;
    }

    public void setCapacity(int capacity) {
        this.capacity = capacity;
    }

    public boolean isAvailable() {
        return available;
    }

    public void setAvailable(boolean available) {
        this.available = available;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }
}
