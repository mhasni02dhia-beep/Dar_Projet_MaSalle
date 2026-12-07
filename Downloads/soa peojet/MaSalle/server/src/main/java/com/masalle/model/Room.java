package com.masalle.model;

import java.io.Serial;
import java.io.Serializable;
import java.util.Objects;

/**
 * Representation d'une salle, partagee par REST, SOAP, JavaFX et les tests.
 * C'est un POJO (constructeur vide + getters/setters) pour que Jackson puisse
 * le serialiser en JSON et JAXB en XML sans configuration complexe.
 */
public class Room implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;

    private Long id;
    private String name;
    private RoomType roomType;
    private String location;
    private String equipment;
    private RoomStatus status;
    private Integer capacity;
    private Long ownerId;
    private String ownerName;

    public Room() {
        // Requis par les bibliotheques de serialisation (Jackson / JAXB).
    }

    public Room(Long id, String name, RoomType roomType, String location,
                String equipment, RoomStatus status, Integer capacity) {
        this.id = id;
        this.name = name;
        this.roomType = roomType;
        this.location = location;
        this.equipment = equipment;
        this.status = status;
        this.capacity = capacity;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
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

    /** Champ de confort rempli par jointure, non stocke dans la table rooms. */
    public String getOwnerName() {
        return ownerName;
    }

    public void setOwnerName(String ownerName) {
        this.ownerName = ownerName;
    }

    public boolean canBeBooked() {
        return status == RoomStatus.AVAILABLE;
    }

    @Override
    public String toString() {
        return name == null ? "Salle" : name;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Room room)) {
            return false;
        }
        return id != null && Objects.equals(id, room.id);
    }

    @Override
    public int hashCode() {
        return id == null ? System.identityHashCode(this) : Objects.hash(id);
    }
}
