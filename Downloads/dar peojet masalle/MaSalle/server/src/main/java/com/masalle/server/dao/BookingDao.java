package com.masalle.server.dao;

import com.masalle.model.Booking;
import com.masalle.model.BookingStatus;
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
 * DAO JDBC de la table bookings.
 * Les lectures font une jointure avec rooms (nom de salle) et users (nom du
 * demandeur) pour exposer des champs de confort sans dupliquer ces informations
 * dans la base.
 */
public class BookingDao {
    private static final String SELECT_BOOKINGS = """
            SELECT b.id, b.room_id, r.name AS room_name, b.title, b.organizer,
                   b.participants, b.start_date_time, b.end_date_time, b.status,
                   b.created_at, b.cancelled_at, b.user_id, b.decided_at,
                   b.decision_comment,
                   (u.first_name || ' ' || u.last_name) AS requester_name
              FROM bookings b
              JOIN rooms r ON r.id = b.room_id
              LEFT JOIN users u ON u.id = b.user_id
            """;

    private final DatabaseManager databaseManager;

    public BookingDao(DatabaseManager databaseManager) {
        this.databaseManager = databaseManager;
    }

    public List<Booking> findAll() {
        String sql = SELECT_BOOKINGS + " ORDER BY b.start_date_time DESC, b.id DESC";
        return query(sql, null, null);
    }

    public List<Booking> findByRoomId(long roomId) {
        String sql = SELECT_BOOKINGS + " WHERE b.room_id = ? ORDER BY b.start_date_time DESC";
        return query(sql, roomId, null);
    }

    public List<Booking> findByUserId(long userId) {
        String sql = SELECT_BOOKINGS + " WHERE b.user_id = ? ORDER BY b.start_date_time DESC, b.id DESC";
        return query(sql, userId, null);
    }

    public List<Booking> findByOwnerId(long ownerId) {
        String sql = SELECT_BOOKINGS + " WHERE r.owner_id = ? ORDER BY b.start_date_time DESC, b.id DESC";
        return query(sql, ownerId, null);
    }

    public List<Booking> findPendingByOwnerId(long ownerId) {
        String sql = SELECT_BOOKINGS
                + " WHERE r.owner_id = ? AND b.status = 'PENDING' ORDER BY b.start_date_time, b.id";
        return query(sql, ownerId, null);
    }

    public Optional<Booking> findById(long id) {
        try (Connection connection = databaseManager.openConnection()) {
            return findById(connection, id);
        } catch (SQLException ex) {
            throw new DataAccessException("Lecture de la reservation impossible", ex);
        }
    }

    public Optional<Booking> findById(Connection connection, long id) throws SQLException {
        String sql = SELECT_BOOKINGS + " WHERE b.id = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        }
    }

    /**
     * Recherche les reservations actives (CONFIRMED ou ACCEPTED) qui chevauchent
     * [start, end[. Les demandes PENDING ne bloquent pas les autres demandes.
     */
    public List<Booking> findOverlapping(Connection connection, long roomId,
                                         String start, String end, Long excludedId) throws SQLException {
        String sql = SELECT_BOOKINGS + """
                 WHERE b.room_id = ?
                   AND b.status IN ('CONFIRMED','ACCEPTED')
                   AND b.start_date_time < ?
                   AND b.end_date_time > ?
                   AND (? IS NULL OR b.id <> ?)
                 ORDER BY b.start_date_time
                """;
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, roomId);
            ps.setString(2, end);
            ps.setString(3, start);
            if (excludedId == null) {
                ps.setNull(4, Types.INTEGER);
                ps.setNull(5, Types.INTEGER);
            } else {
                ps.setLong(4, excludedId);
                ps.setLong(5, excludedId);
            }
            try (ResultSet rs = ps.executeQuery()) {
                List<Booking> bookings = new ArrayList<>();
                while (rs.next()) {
                    bookings.add(map(rs));
                }
                return bookings;
            }
        }
    }

    /** Insertion dans une transaction deja ouverte par BookingService. */
    public long insert(Connection connection, Booking booking) throws SQLException {
        String sql = """
                INSERT INTO bookings
                    (room_id, user_id, title, organizer, participants, start_date_time,
                     end_date_time, status, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        try (PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, booking.getRoomId());
            if (booking.getUserId() == null) {
                ps.setNull(2, Types.INTEGER);
            } else {
                ps.setLong(2, booking.getUserId());
            }
            ps.setString(3, booking.getTitle());
            ps.setString(4, booking.getOrganizer());
            ps.setInt(5, booking.getParticipants());
            ps.setString(6, booking.getStartDateTime());
            ps.setString(7, booking.getEndDateTime());
            ps.setString(8, booking.getStatus().name());
            ps.setString(9, booking.getCreatedAt());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getLong(1);
                }
            }
            throw new SQLException("Aucun identifiant genere pour la reservation");
        }
    }

    /** Annulation logique : la ligne est conservee pour l'historique. */
    public void markCancelled(Connection connection, long id, String cancelledAt) throws SQLException {
        String sql = "UPDATE bookings SET status = 'CANCELLED', cancelled_at = ? WHERE id = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, cancelledAt);
            ps.setLong(2, id);
            ps.executeUpdate();
        }
    }

    /** Decision du proprietaire (acceptation ou refus), conservee en base. */
    public void markDecision(Connection connection, long id, BookingStatus status,
                             String decidedAt, String comment) throws SQLException {
        String sql = """
                UPDATE bookings
                   SET status = ?, decided_at = ?, decision_comment = ?
                 WHERE id = ?
                """;
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, status.name());
            ps.setString(2, decidedAt);
            ps.setString(3, comment);
            ps.setLong(4, id);
            ps.executeUpdate();
        }
    }

    public long countAll() {
        return count("SELECT COUNT(*) FROM bookings");
    }

    public long countByStatus(BookingStatus status) {
        return count("SELECT COUNT(*) FROM bookings WHERE status = '" + status.name() + "'");
    }

    public int countAllForRoom(long roomId) {
        return countForRoom("SELECT COUNT(*) FROM bookings WHERE room_id = ?", roomId);
    }

    public int countConfirmedForRoom(long roomId) {
        return countForRoom("SELECT COUNT(*) FROM bookings WHERE room_id = ? AND status = 'CONFIRMED'", roomId);
    }

    public int maxConfirmedParticipants(long roomId) {
        String sql = """
                SELECT COALESCE(MAX(participants), 0)
                  FROM bookings
                 WHERE room_id = ? AND status IN ('CONFIRMED','ACCEPTED')
                """;
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, roomId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        } catch (SQLException ex) {
            throw new DataAccessException("Calcul de la capacite maximale reservee impossible", ex);
        }
    }

    private List<Booking> query(String sql, Long firstParam, Long secondParam) {
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            int index = 1;
            if (firstParam != null) {
                ps.setLong(index++, firstParam);
            }
            if (secondParam != null) {
                ps.setLong(index, secondParam);
            }
            try (ResultSet rs = ps.executeQuery()) {
                List<Booking> bookings = new ArrayList<>();
                while (rs.next()) {
                    bookings.add(map(rs));
                }
                return bookings;
            }
        } catch (SQLException ex) {
            throw new DataAccessException("Lecture des reservations impossible", ex);
        }
    }

    private long count(String sql) {
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement ps = connection.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getLong(1) : 0;
        } catch (SQLException ex) {
            throw new DataAccessException("Comptage des reservations impossible", ex);
        }
    }

    private int countForRoom(String sql, long roomId) {
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, roomId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        } catch (SQLException ex) {
            throw new DataAccessException("Comptage des reservations impossible", ex);
        }
    }

    private Booking map(ResultSet rs) throws SQLException {
        Booking booking = new Booking();
        booking.setId(rs.getLong("id"));
        booking.setRoomId(rs.getLong("room_id"));
        booking.setRoomName(rs.getString("room_name"));
        booking.setTitle(rs.getString("title"));
        booking.setOrganizer(rs.getString("organizer"));
        booking.setParticipants(rs.getInt("participants"));
        booking.setStartDateTime(rs.getString("start_date_time"));
        booking.setEndDateTime(rs.getString("end_date_time"));
        booking.setStatus(BookingStatus.valueOf(rs.getString("status")));
        booking.setCreatedAt(rs.getString("created_at"));
        booking.setCancelledAt(rs.getString("cancelled_at"));
        long userId = rs.getLong("user_id");
        booking.setUserId(rs.wasNull() ? null : userId);
        booking.setRequesterName(rs.getString("requester_name"));
        booking.setDecidedAt(rs.getString("decided_at"));
        booking.setDecisionComment(rs.getString("decision_comment"));
        return booking;
    }
}
