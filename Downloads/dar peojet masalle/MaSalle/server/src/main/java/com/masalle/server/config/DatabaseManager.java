package com.masalle.server.config;

import com.masalle.model.RoomStatus;
import com.masalle.model.RoomType;
import com.masalle.server.security.PasswordHasher;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

/**
 * Gestionnaire de la base SQLite locale.
 *
 * Responsabilites :
 *  - creer le dossier et le fichier data/masalle.db au premier demarrage ;
 *  - activer les cles etrangeres et le mode WAL ;
 *  - creer / migrer les tables, index et triggers sans perte de donnees ;
 *  - inserer trois salles et trois comptes de demonstration une seule fois.
 *
 * La migration est idempotente : une base creee par une version anterieure est
 * reconstruite proprement (table bookings) en conservant toutes les lignes.
 */
public final class DatabaseManager {
    /** Comptes de demonstration reels (mots de passe haches en base). */
    public static final String DEMO_ADMIN_EMAIL = "admin@masalle.local";
    public static final String DEMO_OWNER_EMAIL = "proprietaire@masalle.local";
    public static final String DEMO_USER_EMAIL = "utilisateur@masalle.local";
    public static final String DEMO_ADMIN_PASSWORD = "Admin123!";
    public static final String DEMO_OWNER_PASSWORD = "Owner123!";
    public static final String DEMO_USER_PASSWORD = "User123!";

    private static final List<String> BOOKING_TRIGGERS = List.of(
            "trg_booking_no_overlap_insert",
            "trg_booking_no_overlap_update",
            "trg_booking_capacity_insert",
            "trg_booking_capacity_update",
            "trg_booking_room_available_insert",
            "trg_booking_room_available_update"
    );

    private final Path databasePath;
    private volatile boolean initialized;

    public DatabaseManager(Path databasePath) {
        this.databasePath = databasePath.toAbsolutePath().normalize();
    }

    public Path getDatabasePath() {
        return databasePath;
    }

    /**
     * Execute le schema de facon idempotente.
     * La methode est synchronized pour eviter deux initialisations simultanees.
     */
    public synchronized void initialize() {
        if (initialized) {
            return;
        }
        try {
            Class.forName("org.sqlite.JDBC");
            Path parent = databasePath.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            try (Connection connection = openConnection()) {
                configureConnection(connection);
                try (Statement statement = connection.createStatement()) {
                    statement.execute("PRAGMA journal_mode=WAL");
                }
                createUsersTable(connection);
                createRoomsTable(connection);
                ensureRoomOwnerColumn(connection);
                migrateBookings(connection);
                createSessionsTable(connection);
                createNotificationsTable(connection);
                createChatTables(connection);
                createIndexes(connection);
                recreateBookingTriggers(connection);
                seedDemoRooms(connection);
                seedDemoUsers(connection);
                assignDemoOwners(connection);
            }
            initialized = true;
        } catch (Exception ex) {
            throw new IllegalStateException("Impossible d'initialiser la base SQLite : " + databasePath, ex);
        }
    }

    /**
     * Ouvre une connexion pret a l'emploi. L'appelant doit la fermer (try-with-resources).
     */
    public Connection openConnection() throws SQLException {
        Connection connection = DriverManager.getConnection("jdbc:sqlite:" + databasePath);
        configureConnection(connection);
        return connection;
    }

    private void configureConnection(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA foreign_keys=ON");
            statement.execute("PRAGMA busy_timeout=10000");
        }
    }

    private void createUsersTable(Connection connection) throws SQLException {
        execute(connection, """
                CREATE TABLE IF NOT EXISTS users (
                    id            INTEGER PRIMARY KEY AUTOINCREMENT,
                    first_name    TEXT NOT NULL,
                    last_name     TEXT NOT NULL,
                    email         TEXT NOT NULL COLLATE NOCASE UNIQUE,
                    password_hash TEXT NOT NULL,
                    phone         TEXT,
                    role          TEXT NOT NULL DEFAULT 'USER'
                                  CHECK (role IN ('USER','OWNER','ADMIN')),
                    status        TEXT NOT NULL DEFAULT 'ACTIVE'
                                  CHECK (status IN ('ACTIVE','DISABLED')),
                    created_at    TEXT NOT NULL
                )
                """);
    }

    private void createRoomsTable(Connection connection) throws SQLException {
        execute(connection, """
                CREATE TABLE IF NOT EXISTS rooms (
                    id          INTEGER PRIMARY KEY AUTOINCREMENT,
                    name        TEXT NOT NULL UNIQUE,
                    room_type   TEXT NOT NULL CHECK (room_type IN
                                  ('AMPHITHEATER','CLASSROOM','MEETING_ROOM','LAB','CONFERENCE_ROOM')),
                    location    TEXT NOT NULL,
                    equipment   TEXT NOT NULL DEFAULT '',
                    status      TEXT NOT NULL DEFAULT 'AVAILABLE'
                                  CHECK (status IN ('AVAILABLE','OUT_OF_SERVICE')),
                    capacity    INTEGER NOT NULL CHECK (capacity > 0 AND capacity <= 1000),
                    owner_id    INTEGER,
                    created_at  TEXT NOT NULL,
                    FOREIGN KEY (owner_id) REFERENCES users(id) ON DELETE SET NULL
                )
                """);
    }

    private void ensureRoomOwnerColumn(Connection connection) throws SQLException {
        if (!columnExists(connection, "rooms", "owner_id")) {
            execute(connection, "ALTER TABLE rooms ADD COLUMN owner_id INTEGER REFERENCES users(id) ON DELETE SET NULL");
        }
    }

    private void migrateBookings(Connection connection) throws SQLException {
        if (!tableExists(connection, "bookings")) {
            createBookingsTable(connection);
            return;
        }
        String tableSql = tableSql(connection, "bookings");
        boolean supportsNewStatuses = tableSql != null && tableSql.contains("PENDING");
        boolean hasUserId = columnExists(connection, "bookings", "user_id");
        if (!supportsNewStatuses || !hasUserId) {
            rebuildBookingsTable(connection);
        } else {
            if (!columnExists(connection, "bookings", "decided_at")) {
                execute(connection, "ALTER TABLE bookings ADD COLUMN decided_at TEXT");
            }
            if (!columnExists(connection, "bookings", "decision_comment")) {
                execute(connection, "ALTER TABLE bookings ADD COLUMN decision_comment TEXT");
            }
        }
    }

    private void createBookingsTable(Connection connection) throws SQLException {
        execute(connection, """
                CREATE TABLE IF NOT EXISTS bookings (
                    id               INTEGER PRIMARY KEY AUTOINCREMENT,
                    room_id          INTEGER NOT NULL,
                    user_id          INTEGER,
                    title            TEXT NOT NULL,
                    organizer        TEXT NOT NULL,
                    participants     INTEGER NOT NULL CHECK (participants > 0),
                    start_date_time  TEXT NOT NULL,
                    end_date_time    TEXT NOT NULL,
                    status           TEXT NOT NULL DEFAULT 'PENDING'
                                       CHECK (status IN
                                         ('PENDING','ACCEPTED','REFUSED','CONFIRMED','CANCELLED')),
                    created_at       TEXT NOT NULL,
                    cancelled_at     TEXT,
                    decided_at       TEXT,
                    decision_comment TEXT,
                    FOREIGN KEY (room_id) REFERENCES rooms(id) ON DELETE RESTRICT,
                    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE SET NULL,
                    CHECK (end_date_time > start_date_time)
                )
                """);
    }

    /**
     * Reconstruit la table bookings pour elargir la contrainte CHECK sur le
     * statut et ajouter user_id. SQLite ne sait pas modifier un CHECK : on
     * renomme, on recree, on recopie, puis on supprime l'ancienne table.
     */
    private void rebuildBookingsTable(Connection connection) throws SQLException {
        dropBookingTriggers(connection);
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA foreign_keys=OFF");
        }
        try {
            execute(connection, "ALTER TABLE bookings RENAME TO bookings_legacy");
            createBookingsTable(connection);
            execute(connection, """
                    INSERT INTO bookings (id, room_id, title, organizer, participants,
                                          start_date_time, end_date_time, status,
                                          created_at, cancelled_at)
                    SELECT id, room_id, title, organizer, participants,
                           start_date_time, end_date_time, status,
                           created_at, cancelled_at
                      FROM bookings_legacy
                    """);
            execute(connection, "DROP TABLE bookings_legacy");
        } finally {
            try (Statement statement = connection.createStatement()) {
                statement.execute("PRAGMA foreign_keys=ON");
            }
        }
    }

    private void createSessionsTable(Connection connection) throws SQLException {
        execute(connection, """
                CREATE TABLE IF NOT EXISTS sessions (
                    token      TEXT PRIMARY KEY,
                    user_id    INTEGER NOT NULL,
                    created_at TEXT NOT NULL,
                    expires_at TEXT NOT NULL,
                    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
                )
                """);
    }

    private void createNotificationsTable(Connection connection) throws SQLException {
        execute(connection, """
                CREATE TABLE IF NOT EXISTS notifications (
                    id         INTEGER PRIMARY KEY AUTOINCREMENT,
                    user_id    INTEGER NOT NULL,
                    title      TEXT NOT NULL,
                    message    TEXT NOT NULL,
                    category   TEXT NOT NULL DEFAULT 'SYSTEM',
                    booking_id INTEGER,
                    room_id    INTEGER,
                    is_read    INTEGER NOT NULL DEFAULT 0 CHECK (is_read IN (0,1)),
                    created_at TEXT NOT NULL,
                    FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
                    FOREIGN KEY (booking_id) REFERENCES bookings(id) ON DELETE SET NULL,
                    FOREIGN KEY (room_id) REFERENCES rooms(id) ON DELETE SET NULL
                )
                """);
    }

    private void createChatTables(Connection connection) throws SQLException {
        execute(connection, """
                CREATE TABLE IF NOT EXISTS conversations (
                    id         INTEGER PRIMARY KEY AUTOINCREMENT,
                    type       TEXT NOT NULL DEFAULT 'PRIVATE'
                               CHECK (type IN ('PRIVATE','BOOKING')),
                    booking_id INTEGER REFERENCES bookings(id) ON DELETE SET NULL,
                    created_at TEXT NOT NULL
                )
                """);
        execute(connection, """
                CREATE TABLE IF NOT EXISTS conversation_participants (
                    conversation_id INTEGER NOT NULL REFERENCES conversations(id) ON DELETE CASCADE,
                    user_id         INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
                    joined_at       TEXT NOT NULL,
                    PRIMARY KEY (conversation_id, user_id)
                )
                """);
        execute(connection, """
                CREATE TABLE IF NOT EXISTS chat_messages (
                    id              INTEGER PRIMARY KEY AUTOINCREMENT,
                    conversation_id INTEGER NOT NULL REFERENCES conversations(id) ON DELETE CASCADE,
                    sender_id       INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
                    sender_name     TEXT NOT NULL,
                    recipient_id    INTEGER REFERENCES users(id) ON DELETE SET NULL,
                    body            TEXT NOT NULL,
                    sent_at         TEXT NOT NULL,
                    read_at         TEXT,
                    booking_id      INTEGER REFERENCES bookings(id) ON DELETE SET NULL
                )
                """);
        execute(connection, """
                CREATE TABLE IF NOT EXISTS chat_message_reads (
                    message_id INTEGER NOT NULL REFERENCES chat_messages(id) ON DELETE CASCADE,
                    user_id    INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
                    read_at    TEXT NOT NULL,
                    PRIMARY KEY (message_id, user_id)
                )
                """);
        // Migration additive : conserve les etats lus deja enregistres pour les
        // conversations privees ; les nouveaux etats sont suivis par utilisateur.
        execute(connection, """
                INSERT OR IGNORE INTO chat_message_reads(message_id, user_id, read_at)
                SELECT id, recipient_id, read_at FROM chat_messages
                 WHERE read_at IS NOT NULL AND recipient_id IS NOT NULL
                """);
    }

    private void createIndexes(Connection connection) throws SQLException {
        execute(connection, "CREATE INDEX IF NOT EXISTS idx_bookings_room ON bookings(room_id)");
        execute(connection, "CREATE INDEX IF NOT EXISTS idx_bookings_dates ON bookings(start_date_time, end_date_time)");
        execute(connection, "CREATE INDEX IF NOT EXISTS idx_bookings_status ON bookings(status)");
        execute(connection, "CREATE INDEX IF NOT EXISTS idx_bookings_user ON bookings(user_id)");
        execute(connection, "CREATE INDEX IF NOT EXISTS idx_rooms_owner ON rooms(owner_id)");
        execute(connection, "CREATE INDEX IF NOT EXISTS idx_sessions_user ON sessions(user_id)");
        execute(connection, "CREATE INDEX IF NOT EXISTS idx_notifications_user ON notifications(user_id, is_read)");
        execute(connection, "CREATE INDEX IF NOT EXISTS idx_conversation_participants_user ON conversation_participants(user_id)");
        execute(connection, "CREATE INDEX IF NOT EXISTS idx_chat_messages_conversation ON chat_messages(conversation_id, id)");
        execute(connection, "CREATE INDEX IF NOT EXISTS idx_chat_messages_recipient ON chat_messages(recipient_id, read_at)");
        execute(connection, "CREATE INDEX IF NOT EXISTS idx_chat_message_reads_user ON chat_message_reads(user_id, message_id)");
    }

    private void recreateBookingTriggers(Connection connection) throws SQLException {
        dropBookingTriggers(connection);
        execute(connection, """
                CREATE TRIGGER trg_booking_no_overlap_insert
                BEFORE INSERT ON bookings
                WHEN NEW.status IN ('CONFIRMED','ACCEPTED')
                     AND EXISTS (
                        SELECT 1 FROM bookings b
                        WHERE b.room_id = NEW.room_id
                          AND b.status IN ('CONFIRMED','ACCEPTED')
                          AND NEW.start_date_time < b.end_date_time
                          AND NEW.end_date_time > b.start_date_time
                     )
                BEGIN
                    SELECT RAISE(ABORT, 'BOOKING_OVERLAP');
                END
                """);
        execute(connection, """
                CREATE TRIGGER trg_booking_no_overlap_update
                BEFORE UPDATE OF room_id, start_date_time, end_date_time, status ON bookings
                WHEN NEW.status IN ('CONFIRMED','ACCEPTED')
                     AND EXISTS (
                        SELECT 1 FROM bookings b
                        WHERE b.room_id = NEW.room_id
                          AND b.id <> NEW.id
                          AND b.status IN ('CONFIRMED','ACCEPTED')
                          AND NEW.start_date_time < b.end_date_time
                          AND NEW.end_date_time > b.start_date_time
                     )
                BEGIN
                    SELECT RAISE(ABORT, 'BOOKING_OVERLAP');
                END
                """);
        execute(connection, """
                CREATE TRIGGER trg_booking_capacity_insert
                BEFORE INSERT ON bookings
                WHEN NEW.participants > (SELECT capacity FROM rooms WHERE id = NEW.room_id)
                BEGIN
                    SELECT RAISE(ABORT, 'CAPACITY_EXCEEDED');
                END
                """);
        execute(connection, """
                CREATE TRIGGER trg_booking_capacity_update
                BEFORE UPDATE OF participants, room_id ON bookings
                WHEN NEW.participants > (SELECT capacity FROM rooms WHERE id = NEW.room_id)
                BEGIN
                    SELECT RAISE(ABORT, 'CAPACITY_EXCEEDED');
                END
                """);
        execute(connection, """
                CREATE TRIGGER trg_booking_room_available_insert
                BEFORE INSERT ON bookings
                WHEN NEW.status IN ('CONFIRMED','ACCEPTED')
                     AND (SELECT status FROM rooms WHERE id = NEW.room_id) <> 'AVAILABLE'
                BEGIN
                    SELECT RAISE(ABORT, 'ROOM_NOT_AVAILABLE');
                END
                """);
        execute(connection, """
                CREATE TRIGGER trg_booking_room_available_update
                BEFORE UPDATE OF room_id, status ON bookings
                WHEN NEW.status IN ('CONFIRMED','ACCEPTED')
                     AND (SELECT status FROM rooms WHERE id = NEW.room_id) <> 'AVAILABLE'
                BEGIN
                    SELECT RAISE(ABORT, 'ROOM_NOT_AVAILABLE');
                END
                """);
    }

    private void dropBookingTriggers(Connection connection) throws SQLException {
        for (String trigger : BOOKING_TRIGGERS) {
            execute(connection, "DROP TRIGGER IF EXISTS " + trigger);
        }
    }

    private void seedDemoRooms(Connection connection) throws SQLException {
        try (Statement countStatement = connection.createStatement();
             ResultSet rs = countStatement.executeQuery("SELECT COUNT(*) FROM rooms")) {
            if (rs.next() && rs.getLong(1) > 0) {
                return;
            }
        }

        String insert = """
                INSERT INTO rooms (name, room_type, location, equipment, status, capacity, created_at)
                VALUES (?, ?, ?, ?, ?, ?, datetime('now'))
                """;
        connection.setAutoCommit(false);
        try (PreparedStatement ps = connection.prepareStatement(insert)) {
            addSeedRoom(ps, "Amphi A", RoomType.AMPHITHEATER,
                    "Batiment A - Rez-de-chaussee",
                    "Projecteur, sonorisation, tableau blanc", 120);
            addSeedRoom(ps, "Salle B204", RoomType.MEETING_ROOM,
                    "Batiment B - 2eme etage",
                    "Ecran, visioconference, tableau blanc", 20);
            addSeedRoom(ps, "Labo Informatique 1", RoomType.LAB,
                    "Batiment C - 1er etage",
                    "30 postes, projecteur, reseau gigabit", 30);
            connection.commit();
        } catch (SQLException ex) {
            connection.rollback();
            throw ex;
        } finally {
            connection.setAutoCommit(true);
        }
    }

    private void addSeedRoom(PreparedStatement ps, String name, RoomType type,
                             String location, String equipment, int capacity) throws SQLException {
        ps.setString(1, name);
        ps.setString(2, type.name());
        ps.setString(3, location);
        ps.setString(4, equipment);
        ps.setString(5, RoomStatus.AVAILABLE.name());
        ps.setInt(6, capacity);
        ps.executeUpdate();
    }

    private void seedDemoUsers(Connection connection) throws SQLException {
        try (Statement countStatement = connection.createStatement();
             ResultSet rs = countStatement.executeQuery("SELECT COUNT(*) FROM users")) {
            if (rs.next() && rs.getLong(1) > 0) {
                return;
            }
        }
        String insert = """
                INSERT INTO users (first_name, last_name, email, password_hash, phone,
                                   role, status, created_at)
                VALUES (?, ?, ?, ?, ?, ?, 'ACTIVE', datetime('now'))
                """;
        connection.setAutoCommit(false);
        try (PreparedStatement ps = connection.prepareStatement(insert)) {
            addDemoUser(ps, "Administrateur", "MaSalle", DEMO_ADMIN_EMAIL,
                    DEMO_ADMIN_PASSWORD, "0600000001", "ADMIN");
            addDemoUser(ps, "Proprietaire", "Demo", DEMO_OWNER_EMAIL,
                    DEMO_OWNER_PASSWORD, "0600000002", "OWNER");
            addDemoUser(ps, "Utilisateur", "Demo", DEMO_USER_EMAIL,
                    DEMO_USER_PASSWORD, "0600000003", "USER");
            connection.commit();
        } catch (SQLException ex) {
            connection.rollback();
            throw ex;
        } finally {
            connection.setAutoCommit(true);
        }
    }

    private void addDemoUser(PreparedStatement ps, String firstName, String lastName,
                             String email, String password, String phone,
                             String role) throws SQLException {
        ps.setString(1, firstName);
        ps.setString(2, lastName);
        ps.setString(3, email);
        ps.setString(4, PasswordHasher.hash(password));
        ps.setString(5, phone);
        ps.setString(6, role);
        ps.executeUpdate();
    }

    /**
     * Les salles historiques n'ont pas de proprietaire. On les rattache au
     * compte OWNER de demonstration pour que l'espace proprietaire soit
     * immediatement utilisable. Les salles creees ensuite gardent leur owner_id.
     */
    private void assignDemoOwners(Connection connection) throws SQLException {
        String sql = """
                UPDATE rooms
                   SET owner_id = (SELECT id FROM users WHERE email = ? COLLATE NOCASE)
                 WHERE owner_id IS NULL
                """;
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, DEMO_OWNER_EMAIL);
            ps.executeUpdate();
        }
    }

    private void execute(Connection connection, String sql) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    private boolean tableExists(Connection connection, String table) throws SQLException {
        String sql = "SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, table);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getLong(1) > 0;
            }
        }
    }

    private String tableSql(Connection connection, String table) throws SQLException {
        String sql = "SELECT sql FROM sqlite_master WHERE type='table' AND name = ?";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, table);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getString(1) : null;
            }
        }
    }

    private boolean columnExists(Connection connection, String table, String column) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery("PRAGMA table_info(" + table + ")")) {
            while (rs.next()) {
                if (column.equalsIgnoreCase(rs.getString("name"))) {
                    return true;
                }
            }
            return false;
        }
    }
}
