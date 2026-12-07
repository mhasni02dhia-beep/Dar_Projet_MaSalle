package com.masalle.server.dao;

import com.masalle.model.Notification;
import com.masalle.model.NotificationCategory;
import com.masalle.server.config.DatabaseManager;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * DAO JDBC des notifications persistees. Les notifications sont conservees
 * apres deconnexion et redemarrage du serveur.
 */
public class NotificationDao {
    private final DatabaseManager databaseManager;

    public NotificationDao(DatabaseManager databaseManager) {
        this.databaseManager = databaseManager;
    }

    public Notification insert(Notification notification) {
        String sql = """
                INSERT INTO notifications (user_id, title, message, category, booking_id,
                                           room_id, is_read, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """;
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, notification.getUserId());
            ps.setString(2, notification.getTitle());
            ps.setString(3, notification.getMessage());
            ps.setString(4, notification.getCategory().name());
            if (notification.getBookingId() == null) {
                ps.setNull(5, java.sql.Types.INTEGER);
            } else {
                ps.setLong(5, notification.getBookingId());
            }
            if (notification.getRoomId() == null) {
                ps.setNull(6, java.sql.Types.INTEGER);
            } else {
                ps.setLong(6, notification.getRoomId());
            }
            ps.setInt(7, notification.isRead() ? 1 : 0);
            ps.setString(8, notification.getCreatedAt());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    notification.setId(keys.getLong(1));
                }
            }
            return notification;
        } catch (SQLException ex) {
            throw new DataAccessException("Creation de la notification impossible", ex);
        }
    }

    public List<Notification> findByUser(long userId, int limit) {
        String sql = """
                SELECT id, user_id, title, message, category, booking_id, room_id,
                       is_read, created_at
                  FROM notifications
                 WHERE user_id = ?
                 ORDER BY created_at DESC, id DESC
                 LIMIT ?
                """;
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, userId);
            ps.setInt(2, limit <= 0 ? 200 : limit);
            try (ResultSet rs = ps.executeQuery()) {
                List<Notification> notifications = new ArrayList<>();
                while (rs.next()) {
                    notifications.add(map(rs));
                }
                return notifications;
            }
        } catch (SQLException ex) {
            throw new DataAccessException("Lecture des notifications impossible", ex);
        }
    }

    public long countUnread(long userId) {
        String sql = "SELECT COUNT(*) FROM notifications WHERE user_id = ? AND is_read = 0";
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0;
            }
        } catch (SQLException ex) {
            throw new DataAccessException("Comptage des notifications impossible", ex);
        }
    }

    public long countUnreadAll() {
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement ps = connection.prepareStatement(
                     "SELECT COUNT(*) FROM notifications WHERE is_read = 0");
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getLong(1) : 0;
        } catch (SQLException ex) {
            throw new DataAccessException("Comptage global des notifications impossible", ex);
        }
    }

    public boolean markRead(long id, long userId) {
        String sql = "UPDATE notifications SET is_read = 1 WHERE id = ? AND user_id = ?";
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, id);
            ps.setLong(2, userId);
            return ps.executeUpdate() > 0;
        } catch (SQLException ex) {
            throw new DataAccessException("Marquage de la notification impossible", ex);
        }
    }

    public int markAllRead(long userId) {
        String sql = "UPDATE notifications SET is_read = 1 WHERE user_id = ? AND is_read = 0";
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, userId);
            return ps.executeUpdate();
        } catch (SQLException ex) {
            throw new DataAccessException("Marquage global des notifications impossible", ex);
        }
    }

    private Notification map(ResultSet rs) throws SQLException {
        Notification notification = new Notification();
        notification.setId(rs.getLong("id"));
        notification.setUserId(rs.getLong("user_id"));
        notification.setTitle(rs.getString("title"));
        notification.setMessage(rs.getString("message"));
        notification.setCategory(NotificationCategory.valueOf(rs.getString("category")));
        long bookingId = rs.getLong("booking_id");
        notification.setBookingId(rs.wasNull() ? null : bookingId);
        long roomId = rs.getLong("room_id");
        notification.setRoomId(rs.wasNull() ? null : roomId);
        notification.setRead(rs.getInt("is_read") == 1);
        notification.setCreatedAt(rs.getString("created_at"));
        return notification;
    }
}
