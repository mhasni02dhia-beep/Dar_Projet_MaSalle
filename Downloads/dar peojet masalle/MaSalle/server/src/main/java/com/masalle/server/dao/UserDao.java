package com.masalle.server.dao;

import com.masalle.model.Role;
import com.masalle.model.User;
import com.masalle.model.UserStatus;
import com.masalle.server.config.DatabaseManager;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * DAO JDBC de la table users. Le hash du mot de passe ne quitte jamais cette
 * couche : les ressources REST exposent toujours un UserView.
 */
public class UserDao {
    private static final String COLUMNS = """
            SELECT id, first_name, last_name, email, password_hash, phone,
                   role, status, created_at
              FROM users
            """;

    private final DatabaseManager databaseManager;

    public UserDao(DatabaseManager databaseManager) {
        this.databaseManager = databaseManager;
    }

    public List<User> findAll() {
        String sql = COLUMNS + " ORDER BY last_name COLLATE NOCASE, first_name COLLATE NOCASE";
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement ps = connection.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            List<User> users = new ArrayList<>();
            while (rs.next()) {
                users.add(map(rs));
            }
            return users;
        } catch (SQLException ex) {
            throw new DataAccessException("Lecture des utilisateurs impossible", ex);
        }
    }

    public List<User> findByRole(Role role) {
        String sql = COLUMNS + " WHERE role = ? ORDER BY last_name COLLATE NOCASE";
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, role.name());
            try (ResultSet rs = ps.executeQuery()) {
                List<User> users = new ArrayList<>();
                while (rs.next()) {
                    users.add(map(rs));
                }
                return users;
            }
        } catch (SQLException ex) {
            throw new DataAccessException("Lecture des utilisateurs par role impossible", ex);
        }
    }

    public Optional<User> findById(long id) {
        String sql = COLUMNS + " WHERE id = ?";
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        } catch (SQLException ex) {
            throw new DataAccessException("Lecture de l'utilisateur impossible", ex);
        }
    }

    public Optional<User> findByEmail(String email) {
        String sql = COLUMNS + " WHERE email = ? COLLATE NOCASE";
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, email);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        } catch (SQLException ex) {
            throw new DataAccessException("Lecture de l'utilisateur par email impossible", ex);
        }
    }

    public boolean existsByEmail(String email, Long excludedId) {
        String sql = "SELECT COUNT(*) FROM users WHERE email = ? COLLATE NOCASE AND (? IS NULL OR id <> ?)";
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, email);
            if (excludedId == null) {
                ps.setNull(2, java.sql.Types.INTEGER);
                ps.setNull(3, java.sql.Types.INTEGER);
            } else {
                ps.setLong(2, excludedId);
                ps.setLong(3, excludedId);
            }
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getLong(1) > 0;
            }
        } catch (SQLException ex) {
            throw new DataAccessException("Verification de l'email impossible", ex);
        }
    }

    public User create(User user) {
        String sql = """
                INSERT INTO users (first_name, last_name, email, password_hash, phone,
                                   role, status, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """;
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, user.getFirstName());
            ps.setString(2, user.getLastName());
            ps.setString(3, user.getEmail());
            ps.setString(4, user.getPasswordHash());
            ps.setString(5, user.getPhone());
            ps.setString(6, user.getRole().name());
            ps.setString(7, user.getStatus().name());
            ps.setString(8, user.getCreatedAt());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    user.setId(keys.getLong(1));
                }
            }
            return user;
        } catch (SQLException ex) {
            throw new DataAccessException("Creation de l'utilisateur impossible : " + ex.getMessage(), ex);
        }
    }

    public void update(User user) {
        String sql = """
                UPDATE users
                   SET first_name = ?, last_name = ?, email = ?, phone = ?,
                       role = ?, status = ?
                 WHERE id = ?
                """;
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, user.getFirstName());
            ps.setString(2, user.getLastName());
            ps.setString(3, user.getEmail());
            ps.setString(4, user.getPhone());
            ps.setString(5, user.getRole().name());
            ps.setString(6, user.getStatus().name());
            ps.setLong(7, user.getId());
            if (ps.executeUpdate() == 0) {
                throw new DataAccessException("Utilisateur introuvable pour la mise a jour", null);
            }
        } catch (SQLException ex) {
            throw new DataAccessException("Modification de l'utilisateur impossible : " + ex.getMessage(), ex);
        }
    }

    public void updateProfile(long id, String firstName, String lastName, String phone) {
        String sql = "UPDATE users SET first_name = ?, last_name = ?, phone = ? WHERE id = ?";
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, firstName);
            ps.setString(2, lastName);
            ps.setString(3, phone);
            ps.setLong(4, id);
            ps.executeUpdate();
        } catch (SQLException ex) {
            throw new DataAccessException("Modification du profil impossible", ex);
        }
    }

    public void updatePassword(long id, String passwordHash) {
        String sql = "UPDATE users SET password_hash = ? WHERE id = ?";
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, passwordHash);
            ps.setLong(2, id);
            ps.executeUpdate();
        } catch (SQLException ex) {
            throw new DataAccessException("Modification du mot de passe impossible", ex);
        }
    }

    public void updateStatus(long id, UserStatus status) {
        String sql = "UPDATE users SET status = ? WHERE id = ?";
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, status.name());
            ps.setLong(2, id);
            ps.executeUpdate();
        } catch (SQLException ex) {
            throw new DataAccessException("Modification du statut utilisateur impossible", ex);
        }
    }

    public boolean delete(long id) {
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement ps = connection.prepareStatement("DELETE FROM users WHERE id = ?")) {
            ps.setLong(1, id);
            return ps.executeUpdate() > 0;
        } catch (SQLException ex) {
            throw new DataAccessException("Suppression de l'utilisateur impossible : " + ex.getMessage(), ex);
        }
    }

    public long countAll() {
        return count("SELECT COUNT(*) FROM users", null);
    }

    public long countByRole(Role role) {
        return count("SELECT COUNT(*) FROM users WHERE role = ?", role);
    }

    private long count(String sql, Role role) {
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            if (role != null) {
                ps.setString(1, role.name());
            }
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0;
            }
        } catch (SQLException ex) {
            throw new DataAccessException("Comptage des utilisateurs impossible", ex);
        }
    }

    private User map(ResultSet rs) throws SQLException {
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
        return user;
    }
}
