package com.masalle.server.service;

import com.masalle.dto.RoomRequest;
import com.masalle.model.Room;
import com.masalle.model.RoomStatus;
import com.masalle.server.dao.BookingDao;
import com.masalle.server.dao.DataAccessException;
import com.masalle.server.dao.RoomDao;
import com.masalle.server.notification.BookingEventPublisher;
import com.masalle.server.notification.NoopBookingEventPublisher;
import com.masalle.server.service.exception.ConflictException;
import com.masalle.server.service.exception.NotFoundException;
import com.masalle.server.service.exception.ValidationException;

import java.util.List;

/**
 * Regles metier des salles, partagees par REST et SOAP.
 * La couche JavaFX ne contient aucune regle : elle consomme ces services via HTTP.
 */
public class RoomService {
    private final RoomDao roomDao;
    private final BookingDao bookingDao;
    private BookingEventPublisher eventPublisher = NoopBookingEventPublisher.INSTANCE;

    public RoomService(RoomDao roomDao, BookingDao bookingDao) {
        this.roomDao = roomDao;
        this.bookingDao = bookingDao;
    }

    /** Attache un transport de notifications (RMI/JMS) sans changer les regles. */
    public void setEventPublisher(BookingEventPublisher eventPublisher) {
        this.eventPublisher = eventPublisher == null
                ? NoopBookingEventPublisher.INSTANCE : eventPublisher;
    }

    public List<Room> getAllRooms() {
        return roomDao.findAll();
    }

    public Room getRoom(long id) {
        if (id <= 0) {
            throw new ValidationException("L'identifiant de la salle doit etre positif");
        }
        return roomDao.findById(id)
                .orElseThrow(() -> new NotFoundException("Salle introuvable : id=" + id));
    }

    public List<Room> getRoomsForOwner(long ownerId) {
        if (ownerId <= 0) {
            throw new ValidationException("L'identifiant du proprietaire doit etre positif");
        }
        return roomDao.findByOwnerId(ownerId);
    }

    /**
     * Un proprietaire ne peut lire que ses propres salles. Une salle d'un autre
     * proprietaire est traitee comme introuvable (404), pas comme interdite.
     */
    public Room getRoomForOwner(long ownerId, long id) {
        Room room = getRoom(id);
        if (room.getOwnerId() == null || room.getOwnerId() != ownerId) {
            throw new NotFoundException("Salle introuvable : id=" + id);
        }
        return room;
    }

    public Room createRoom(RoomRequest request) {
        Room room = buildValidatedRoom(request, null);
        if (roomDao.existsByName(room.getName(), null)) {
            throw new ConflictException("Une salle porte deja le nom : " + room.getName());
        }
        try {
            Room created = roomDao.create(room);
            publishRoomUpdated(created);
            return created;
        } catch (DataAccessException ex) {
            throw translate(ex);
        }
    }

    public Room createRoomForOwner(long ownerId, RoomRequest request) {
        Room room = buildValidatedRoom(request, null);
        room.setOwnerId(ownerId);
        if (roomDao.existsByName(room.getName(), null)) {
            throw new ConflictException("Une salle porte deja le nom : " + room.getName());
        }
        try {
            Room created = roomDao.create(room);
            publishRoomUpdated(created);
            return created;
        } catch (DataAccessException ex) {
            throw translate(ex);
        }
    }

    public Room updateRoom(long id, RoomRequest request) {
        Room existing = getRoom(id);
        Room room = buildValidatedRoom(request, id);
        room.setId(id);
        // Une mise a jour legacy sans ownerId explicite ne doit pas effacer le
        // proprietaire existant.
        room.setOwnerId(request != null && request.getOwnerId() != null
                ? request.getOwnerId() : existing.getOwnerId());

        if (roomDao.existsByName(room.getName(), id)) {
            throw new ConflictException("Une autre salle porte deja le nom : " + room.getName());
        }

        // Coherence : on ne peut pas reduire la capacite sous une reservation confirmee.
        int maxReserved = bookingDao.maxConfirmedParticipants(id);
        if (room.getCapacity() < maxReserved) {
            throw new ConflictException("Capacite insuffisante : une reservation confirmee compte deja "
                    + maxReserved + " participants. Choisissez au moins " + maxReserved + ".");
        }

        try {
            Room updated = roomDao.update(room);
            publishRoomUpdated(updated);
            return updated;
        } catch (DataAccessException ex) {
            throw translate(ex);
        }
    }

    public Room updateRoomForOwner(long ownerId, long id, RoomRequest request) {
        Room existing = getRoomForOwner(ownerId, id);
        Room room = buildValidatedRoom(request, id);
        room.setId(id);
        room.setOwnerId(existing.getOwnerId());

        if (roomDao.existsByName(room.getName(), id)) {
            throw new ConflictException("Une autre salle porte deja le nom : " + room.getName());
        }
        int maxReserved = bookingDao.maxConfirmedParticipants(id);
        if (room.getCapacity() < maxReserved) {
            throw new ConflictException("Capacite insuffisante : une reservation active compte deja "
                    + maxReserved + " participants. Choisissez au moins " + maxReserved + ".");
        }
        try {
            Room updated = roomDao.update(room);
            publishRoomUpdated(updated);
            return updated;
        } catch (DataAccessException ex) {
            throw translate(ex);
        }
    }

    /**
     * Supprime une salle uniquement si elle n'a aucun historique de reservation.
     * Les reservations annulees comptent comme historique : c'est volontaire.
     */
    public void deleteRoom(long id) {
        getRoom(id);
        deleteRoomInternal(id);
    }

    public void deleteRoomForOwner(long ownerId, long id) {
        getRoomForOwner(ownerId, id);
        deleteRoomInternal(id);
    }

    private void deleteRoomInternal(long id) {
        int bookings = bookingDao.countAllForRoom(id);
        if (bookings > 0) {
            throw new ConflictException("Suppression impossible : " + bookings
                    + " reservation(s), y compris annulees, constituent un historique. "
                    + "Passez plutot la salle en 'Hors service'.");
        }
        try {
            Room room = roomDao.findById(id).orElse(null);
            boolean deleted = roomDao.delete(id);
            if (!deleted) {
                throw new NotFoundException("Salle introuvable : id=" + id);
            }
            if (room != null) {
                publishRoomUpdated(room);
            }
        } catch (DataAccessException ex) {
            throw translate(ex);
        }
    }

    private void publishRoomUpdated(Room room) {
        try {
            eventPublisher.roomUpdated(room);
        } catch (RuntimeException ex) {
            // une notification ne doit jamais faire echouer l'operation metier
        }
    }

    private Room buildValidatedRoom(RoomRequest request, Long existingId) {
        if (request == null) {
            throw new ValidationException("Le corps de la requete est obligatoire");
        }
        String name = required(request.getName(), "Le nom de la salle", 2, 80);
        if (request.getRoomType() == null) {
            throw new ValidationException("Le type de salle est obligatoire");
        }
        String location = required(request.getLocation(), "La localisation", 2, 120);
        int capacity = requireCapacity(request.getCapacity());
        String equipment = request.getEquipment() == null ? "" : request.getEquipment().trim();
        if (equipment.length() > 255) {
            throw new ValidationException("L'equipement ne doit pas depasser 255 caracteres");
        }
        RoomStatus status = request.getStatus() == null ? RoomStatus.AVAILABLE : request.getStatus();
        Room room = new Room(existingId, name, request.getRoomType(), location, equipment, status, capacity);
        room.setOwnerId(request.getOwnerId());
        return room;
    }

    private int requireCapacity(Integer capacity) {
        if (capacity == null) {
            throw new ValidationException("La capacite est obligatoire");
        }
        if (capacity < 1 || capacity > 1000) {
            throw new ValidationException("La capacite doit etre comprise entre 1 et 1000");
        }
        return capacity;
    }

    private String required(String value, String label, int min, int max) {
        if (value == null || value.isBlank()) {
            throw new ValidationException(label + " est obligatoire");
        }
        String trimmed = value.trim();
        if (trimmed.length() < min || trimmed.length() > max) {
            throw new ValidationException(label + " doit contenir entre " + min + " et " + max + " caracteres");
        }
        return trimmed;
    }

    private RuntimeException translate(DataAccessException ex) {
        String message = ex.getMessage() == null ? "" : ex.getMessage();
        if (message.contains("UNIQUE") || message.contains("FOREIGN KEY")) {
            return new ConflictException("Conflit d'integrite : ce nom est deja utilise ou des donnees y font reference.");
        }
        return ex;
    }
}
