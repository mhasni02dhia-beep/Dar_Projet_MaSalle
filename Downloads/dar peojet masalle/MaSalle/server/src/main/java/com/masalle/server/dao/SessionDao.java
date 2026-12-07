package com.masalle.server.dao;

import com.masalle.model.Role;
import com.masalle.model.User;
import com.masalle.model.UserStatus;
import com.masalle.server.config.DatabaseManager;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

/**
 * DAO JDBC des sessions Bearer. Le token est stocke en base : une session
 * survit donc a un redemarrage du serveur et reste revocable.
 */
public class SessionDao {
    private final DatabaseManager databaseManager;

    public SessionDao(DatabaseManager databaseManager) {
        this.databaseManager = databaseManager;
    }

    public void create(String token, long userId, String createdAt, String expiresAt) {
        String sql = "INSERT INTO sessions (token, user_id, created_at, expires_at) VALUES (?, ?, ?, ?)";
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, token);
            ps.setLong(2, userId);
            ps.setString(3, createdAt);
            ps.setString(4, expiresAt);
            ps.executeUpdate();
        } catch (SQLException ex) {
            throw new DataAccessException("Creation de la session impossible", ex);
        }
    }

    /**
     * Retourne l'utilisateur uniquement si le token existe, n'est pas expire et
     * si le compte est actif.
     */
    public Optional<User> findActiveUser(String token, String now) {
        String sql = """
                SELECT u.id, u.first_name, u.last_name, u.email, u.password_hash, u.phone,
                       u.role, u.status, u.created_at
                  FROM sessions s
                  JOIN users u ON u.id = s.user_id
                 WHERE s.token = ?
                   AND s.expires_at > ?
                   AND u.status = 'ACTIVE'
                """;
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, token);
            ps.setString(2, now);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                User user = new User();
                user.setId(rs.getLong("id"));
                user.setFirstName(rs.getString("first_name"));
                user.setLastName(rs.getString("last_name"));
                user.setEmail(rs.getString("email"));
                user.setPasswordHash(rs.getString("password_hash"));
                user.setPhone(rs.getString("phone"));
                user.setRole(Role.valueOf(rs.getString("role")));
                user.setStatus(UserStatus.valueOf(rs.getString("status")));
                user.setCreatedAt(rs.getString("created_at"));
                return Optional.of(user);
            }
        } catch (SQLException ex) {
            throw new DataAccessException("Lecture de la session impossible", ex);
        }
    }

    public void delete(String token) {
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement ps = connection.prepareStatement("DELETE FROM sessions WHERE token = ?")) {
            ps.setString(1, token);
            ps.executeUpdate();
        } catch (SQLException ex) {
            throw new DataAccessException("Suppression de la session impossible", ex);
        }
    }

    public void deleteByUserId(long userId) {
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement ps = connection.prepareStatement("DELETE FROM sessions WHERE user_id = ?")) {
            ps.setLong(1, userId);
            ps.executeUpdate();
        } catch (SQLException ex) {
            throw new DataAccessException("Revocation des sessions impossible", ex);
        }
    }

    public void deleteExpired(String now) {
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement ps = connection.prepareStatement("DELETE FROM sessions WHERE expires_at <= ?")) {
            ps.setString(1, now);
            ps.executeUpdate();
        } catch (SQLException ex) {
            throw new DataAccessException("Nettoyage des sessions impossible", ex);
        }
    }
}
