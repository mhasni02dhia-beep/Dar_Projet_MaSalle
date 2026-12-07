package com.masalle.server;

import com.masalle.server.config.DatabaseManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifie la creation automatique du schema SQLite, les contraintes et les
 * triggers de defense en profondeur.
 */
class DatabaseManagerTest {

    @Test
    void initializeCreatesSchemaSeedAndTriggers(@TempDir Path tempDir) throws SQLException {
        DatabaseManager databaseManager = new DatabaseManager(tempDir.resolve("masalle.db"));
        databaseManager.initialize();

        assertTrue(java.nio.file.Files.isRegularFile(databaseManager.getDatabasePath()),
                "Le fichier SQLite doit etre cree automatiquement");

        try (Connection connection = databaseManager.openConnection();
             Statement statement = connection.createStatement()) {
            try (ResultSet rs = statement.executeQuery(
                    "SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name IN ('rooms','bookings')")) {
                assertTrue(rs.next());
                assertEquals(2, rs.getInt(1), "Les tables rooms et bookings doivent exister");
            }
            try (ResultSet rs = statement.executeQuery("SELECT COUNT(*) FROM rooms")) {
                assertTrue(rs.next());
                assertEquals(3, rs.getInt(1), "Trois salles de demonstration sont inserees");
            }
            try (ResultSet rs = statement.executeQuery(
                    "SELECT COUNT(*) FROM sqlite_master WHERE type='trigger' AND name LIKE 'trg_booking_%'")) {
                assertTrue(rs.next());
                assertTrue(rs.getInt(1) >= 5, "Les triggers de chevauchement/capacite doivent exister");
            }
        }
    }

    @Test
    void initializeIsIdempotent(@TempDir Path tempDir) throws SQLException {
        DatabaseManager databaseManager = new DatabaseManager(tempDir.resolve("masalle.db"));
        databaseManager.initialize();
        databaseManager.initialize();

        try (Connection connection = databaseManager.openConnection();
             Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery("SELECT COUNT(*) FROM rooms")) {
            assertTrue(rs.next());
            assertEquals(3, rs.getInt(1), "Une seconde initialisation ne doit pas dupliquer les salles");
        }
    }

    @Test
    void checkConstraintsAndForeignKeysAreEnforced(@TempDir Path tempDir) throws SQLException {
        DatabaseManager databaseManager = new DatabaseManager(tempDir.resolve("masalle.db"));
        databaseManager.initialize();

        try (Connection connection = databaseManager.openConnection();
             Statement statement = connection.createStatement()) {
            assertThrows(SQLException.class, () -> statement.executeUpdate("""
                    INSERT INTO rooms (name, room_type, location, equipment, status, capacity, created_at)
                    VALUES ('Capacite invalide', 'LAB', 'Test', '', 'AVAILABLE', 0, datetime('now'))
                    """), "La contrainte capacity > 0 doit refuser la ligne");

            assertThrows(SQLException.class, () -> statement.executeUpdate("""
                    INSERT INTO bookings (room_id, title, organizer, participants,
                                          start_date_time, end_date_time, status, created_at)
                    VALUES (9999, 'Salle inexistante', 'Test', 2,
                            '2030-01-01T09:00:00', '2030-01-01T10:00:00', 'CONFIRMED', datetime('now'))
                    """), "La cle etrangere doit refuser une salle inexistante");
        }
    }
}
