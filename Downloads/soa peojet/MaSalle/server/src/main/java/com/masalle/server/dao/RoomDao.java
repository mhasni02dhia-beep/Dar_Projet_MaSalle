package com.masalle.server.dao;

import com.masalle.model.Room;
import com.masalle.model.RoomStatus;
import com.masalle.model.RoomType;
import com.masalle.server.config.DatabaseManager;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * DAO JDBC de la table rooms. Aucune requete SQL ne doit apparaitre dans les
 * controleurs REST, les endpoints SOAP ou l'interface JavaFX : tout passe ici.
 */
public class RoomDao {
    private static final String SELECT_COLUMNS = """
            SELECT r.id, r.name, r.room_type, r.location, r.equipment, r.status,
                   r.capacity, r.owner_id,
                   (u.first_name || ' ' || u.last_name) AS owner_name
              FROM rooms r
              LEFT JOIN users u ON u.id = r.owner_id
            """;

    private final DatabaseManager databaseManager;

    public RoomDao(DatabaseManager databaseManager) {
        this.databaseManager = databaseManager;
    }

    public List<Room> findAll() {
        String sql = SELECT_COLUMNS + " ORDER BY r.name COLLATE NOCASE";
        return query(sql, null);
    }

    public List<Room> findByOwnerId(long ownerId) {
        String sql = SELECT_COLUMNS + " WHERE r.owner_id = ? ORDER BY r.name COLLATE NOCASE";
        return query(sql, ownerId);
    }

    public Optional<Room> findById(long id) {
        try (Connection connection = databaseManager.openConnection()) {
            return findById(connection, id);
        } catch (SQLException ex) {
            throw new DataAccessException("Lecture de la salle impossible", ex);
        }
    }

    /** Variante transactionnelle : reutilise la connexion de l'appelant. */
    public Optional<Room> findById(Connection connection, long id) throws SQLException {
        String sql = SELECT_COLUMNS + " WHERE r.id = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        }
    }

    public boolean existsByName(String name, Long excludedId) {
        String sql = "SELECT COUNT(*) FROM rooms WHERE name = ? COLLATE NOCASE AND (? IS NULL OR id <> ?)";
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, name);
            if (excludedId == null) {
                ps.setNull(2, Types.INTEGER);
                ps.setNull(3, Types.INTEGER);
            } else {
                ps.setLong(2, excludedId);
                ps.setLong(3, excludedId);
            }
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getLong(1) > 0;
            }
        } catch (SQLException ex) {
            throw new DataAccessException("Verification du nom de salle impossible", ex);
        }
    }

    public Room create(Room room) {
        String sql = """
                INSERT INTO rooms (name, room_type, location, equipment, status, capacity,
                                   owner_id, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, strftime('%Y-%m-%dT%H:%M:%S','now'))
                """;
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            bindRoom(ps, room);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    room.setId(keys.getLong(1));
                }
            }
            return room;
        } catch (SQLException ex) {
            throw new DataAccessException("Creation de la salle impossible : " + ex.getMessage(), ex);
        }
    }

    public Room update(Room room) {
        String sql = """
                UPDATE rooms
                   SET name = ?, room_type = ?, location = ?, equipment = ?, status = ?,
                       capacity = ?, owner_id = ?
                 WHERE id = ?
                """;
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            bindRoom(ps, room);
            ps.setLong(8, room.getId());
            int updated = ps.executeUpdate();
            if (updated == 0) {
                throw new DataAccessException("Salle introuvable pour la mise a jour", null);
            }
            return room;
        } catch (SQLException ex) {
            throw new DataAccessException("Modification de la salle impossible : " + ex.getMessage(), ex);
        }
    }

    public boolean delete(long id) {
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement ps = connection.prepareStatement("DELETE FROM rooms WHERE id = ?")) {
            ps.setLong(1, id);
            return ps.executeUpdate() > 0;
        } catch (SQLException ex) {
            throw new DataAccessException("Suppression de la salle impossible : " + ex.getMessage(), ex);
        }
    }

    public long countAll() {
        return count("SELECT COUNT(*) FROM rooms");
    }

    public long countAvailable() {
        return count("SELECT COUNT(*) FROM rooms WHERE status = 'AVAILABLE'");
    }

    private long count(String sql) {
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement ps = connection.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getLong(1) : 0;
        } catch (SQLException ex) {
            throw new DataAccessException("Comptage des salles impossible", ex);
        }
    }

    private List<Room> query(String sql, Long ownerId) {
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            if (ownerId != null) {
                ps.setLong(1, ownerId);
            }
            try (ResultSet rs = ps.executeQuery()) {
                List<Room> rooms = new ArrayList<>();
                while (rs.next()) {
                    rooms.add(map(rs));
                }
                return rooms;
            }
        } catch (SQLException ex) {
            throw new DataAccessException("Lecture des salles impossible", ex);
        }
    }

    private void bindRoom(PreparedStatement ps, Room room) throws SQLException {
        ps.setString(1, room.getName());
        ps.setString(2, room.getRoomType().name());
        ps.setString(3, room.getLocation());
        ps.setString(4, room.getEquipment() == null ? "" : room.getEquipment());
        ps.setString(5, room.getStatus().name());
        ps.setInt(6, room.getCapacity());
        if (room.getOwnerId() == null) {
            ps.setNull(7, Types.INTEGER);
        } else {
            ps.setLong(7, room.getOwnerId());
        }
    }

    private Room map(ResultSet rs) throws SQLException {
        Room room = new Room(
                rs.getLong("id"),
                rs.getString("name"),
                RoomType.valueOf(rs.getString("room_type")),
                rs.getString("location"),
                rs.getString("equipment"),
                RoomStatus.valueOf(rs.getString("status")),
                rs.getInt("capacity")
        );
        long ownerId = rs.getLong("owner_id");
        room.setOwnerId(rs.wasNull() ? null : ownerId);
        room.setOwnerName(rs.getString("owner_name"));
        return room;
    }
}
