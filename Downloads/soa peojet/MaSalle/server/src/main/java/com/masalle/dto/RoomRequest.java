package com.masalle.dto;

import com.masalle.model.RoomStatus;
import com.masalle.model.RoomType;

/**
 * Corps JSON attendu par POST /api/rooms et PUT /api/rooms/{id}.
 * L'id n'est jamais fourni par le client : il est genere par SQLite.
 */
public class RoomRequest {
    private String name;
    private RoomType roomType;
    private String location;
    private String equipment;
    private RoomStatus status;
    private Integer capacity;
    private Long ownerId;

    public RoomRequest() {
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public RoomType getRoomType() {
        return roomType;
    }

    public void setRoomType(RoomType roomType) {
        this.roomType = roomType;
    }

    public String getLocation() {
        return location;
    }

    public void setLocation(String location) {
        this.location = location;
    }

    public String getEquipment() {
        return equipment;
    }

    public void setEquipment(String equipment) {
        this.equipment = equipment;
    }

    public RoomStatus getStatus() {
        return status;
    }

    public void setStatus(RoomStatus status) {
        this.status = status;
    }

    public Integer getCapacity() {
        return capacity;
    }

    public void setCapacity(Integer capacity) {
        this.capacity = capacity;
    }

    public Long getOwnerId() {
        return ownerId;
    }

    public void setOwnerId(Long ownerId) {
        this.ownerId = ownerId;
    }
}
