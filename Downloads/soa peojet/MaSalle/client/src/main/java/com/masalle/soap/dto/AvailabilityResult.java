package com.masalle.soap.dto;

import jakarta.xml.bind.annotation.XmlAccessType;
import jakarta.xml.bind.annotation.XmlAccessorType;
import jakarta.xml.bind.annotation.XmlType;

/**
 * Reponse JAXB de l'operation SOAP checkRoomAvailability.
 * Les annotations JAXB indiquent comment l'objet Java est serialise en XML.
 */
@XmlAccessorType(XmlAccessType.FIELD)
@XmlType(name = "AvailabilityResult", propOrder = {
        "available", "roomId", "roomName", "capacity", "message"
})
public class AvailabilityResult {
    private boolean available;
    private Long roomId;
    private String roomName;
    private Integer capacity;
    private String message;

    public AvailabilityResult() {
    }

    public AvailabilityResult(boolean available, Long roomId, String roomName,
                              Integer capacity, String message) {
        this.available = available;
        this.roomId = roomId;
        this.roomName = roomName;
        this.capacity = capacity;
        this.message = message;
    }

    public boolean isAvailable() {
        return available;
    }

    public void setAvailable(boolean available) {
        this.available = available;
    }

    public Long getRoomId() {
        return roomId;
    }

    public void setRoomId(Long roomId) {
        this.roomId = roomId;
    }

    public String getRoomName() {
        return roomName;
    }

    public void setRoomName(String roomName) {
        this.roomName = roomName;
    }

    public Integer getCapacity() {
        return capacity;
    }

    public void setCapacity(Integer capacity) {
        this.capacity = capacity;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }
}
