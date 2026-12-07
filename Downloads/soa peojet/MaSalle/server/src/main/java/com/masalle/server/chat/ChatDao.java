package com.masalle.server.chat;

import com.masalle.chat.ChatConversation;
import com.masalle.chat.ChatMessage;
import com.masalle.server.config.DatabaseManager;
import com.masalle.server.dao.DataAccessException;
import com.masalle.util.DateTimeUtil;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * DAO JDBC du chat : conversations, participants, messages.
 * Toutes les operations verifient l'appartenance cote service ; ici on accede a la base.
 */
public class ChatDao {

    private final DatabaseManager databaseManager;

    public ChatDao(DatabaseManager databaseManager) {
        this.databaseManager = databaseManager;
    }

    // ---- Conversations --------------------------------------------------

    public long createConversation(String type, Long bookingId, List<Long> participantIds) {
        String now = DateTimeUtil.now();
        try (Connection connection = databaseManager.openConnection()) {
            connection.setAutoCommit(false);
            try (PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO conversations(type, booking_id, created_at) VALUES (?,?,?)",
                    Statement.RETURN_GENERATED_KEYS)) {
                statement.setString(1, type);
                if (bookingId == null) {
                    statement.setNull(2, java.sql.Types.INTEGER);
                } else {
                    statement.setLong(2, bookingId);
                }
                statement.setString(3, now);
                statement.executeUpdate();
                long conversationId;
                try (ResultSet keys = statement.getGeneratedKeys()) {
                    if (!keys.next()) {
                        throw new DataAccessException("Creation de conversation impossible", new SQLException("cle generee absente"));
                    }
                    conversationId = keys.getLong(1);
                }
                try (PreparedStatement addParticipant = connection.prepareStatement(
                        "INSERT OR IGNORE INTO conversation_participants(conversation_id, user_id, joined_at) VALUES (?,?,?)")) {
                    for (long userId : participantIds) {
                        addParticipant.setLong(1, conversationId);
                        addParticipant.setLong(2, userId);
                        addParticipant.setString(3, now);
                        addParticipant.addBatch();
                    }
                    addParticipant.executeBatch();
                }
                connection.commit();
                return conversationId;
            } catch (SQLException ex) {
                connection.rollback();
                throw new DataAccessException("Creation de conversation impossible", ex);
            }
        } catch (SQLException ex) {
            throw new DataAccessException("Connexion SQLite impossible", ex);
        }
    }

    /** Conversation PRIVATE existante entre exactement ces deux utilisateurs. */
    public Optional<Long> findPrivateConversation(long userA, long userB) {
        String sql = """
                SELECT c.id FROM conversations c
                WHERE c.type='PRIVATE'
                  AND (SELECT COUNT(*) FROM conversation_participants p WHERE p.conversation_id=c.id)=2
                  AND EXISTS (SELECT 1 FROM conversation_participants p1 WHERE p1.conversation_id=c.id AND p1.user_id=?)
                  AND EXISTS (SELECT 1 FROM conversation_participants p2 WHERE p2.conversation_id=c.id AND p2.user_id=?)
                LIMIT 1
                """;
        return queryForLong(sql, userA, userB);
    }

    public Optional<Long> findBookingConversation(long bookingId) {
        String sql = "SELECT id FROM conversations WHERE type='BOOKING' AND booking_id=? LIMIT 1";
        return queryForLong(sql, bookingId);
    }

    public Long findBookingIdForConversation(long conversationId) {
        String sql = "SELECT booking_id FROM conversations WHERE id=?";
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, conversationId);
            try (ResultSet rs = statement.executeQuery()) {
                if (rs.next()) {
                    return getNullableLong(rs, "booking_id");
                }
            }
        } catch (SQLException ex) {
            throw new DataAccessException("Lecture de la conversation impossible", ex);
        }
        return null;
    }

    public boolean isParticipant(long conversationId, long userId) {
        String sql = "SELECT 1 FROM conversation_participants WHERE conversation_id=? AND user_id=? LIMIT 1";
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, conversationId);
            statement.setLong(2, userId);
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException ex) {
            throw new DataAccessException("Lecture des participants impossible", ex);
        }
    }

    public void addParticipant(long conversationId, long userId) {
        String sql = "INSERT OR IGNORE INTO conversation_participants(conversation_id, user_id, joined_at) VALUES (?,?,?)";
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, conversationId);
            statement.setLong(2, userId);
            statement.setString(3, DateTimeUtil.now());
            statement.executeUpdate();
        } catch (SQLException ex) {
            throw new DataAccessException("Ajout du participant impossible", ex);
        }
    }

    public List<Long> participantIds(long conversationId) {
        String sql = "SELECT user_id FROM conversation_participants WHERE conversation_id=? ORDER BY user_id";
        List<Long> ids = new ArrayList<>();
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, conversationId);
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    ids.add(rs.getLong(1));
                }
            }
        } catch (SQLException ex) {
            throw new DataAccessException("Lecture des participants impossible", ex);
        }
        return ids;
    }

    public List<ChatConversation> listConversationsForUser(long userId) {
        String sql = """
                SELECT c.id, c.type, c.booking_id, c.created_at,
                       (SELECT MAX(m.sent_at) FROM chat_messages m WHERE m.conversation_id=c.id) AS last_at,
                       (SELECT COUNT(*) FROM chat_messages m
                          WHERE m.conversation_id=c.id
                            AND m.sender_id<>?
                            AND NOT EXISTS (
                                SELECT 1 FROM chat_message_reads r
                                 WHERE r.message_id=m.id AND r.user_id=?
                            )) AS unread,
                       (SELECT m.body FROM chat_messages m WHERE m.conversation_id=c.id
                          ORDER BY m.id DESC LIMIT 1) AS last_body
                FROM conversations c
                WHERE c.id IN (SELECT conversation_id FROM conversation_participants WHERE user_id=?)
                ORDER BY COALESCE(last_at, c.created_at) DESC, c.id DESC
                """;
        List<ChatConversation> result = new ArrayList<>();
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, userId);
            statement.setLong(2, userId);
            statement.setLong(3, userId);
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    result.add(new ChatConversation(
                            rs.getLong("id"),
                            rs.getString("type"),
                            getNullableLong(rs, "booking_id"),
                            rs.getString("created_at"),
                            rs.getString("last_at"),
                            rs.getLong("unread"),
                            rs.getString("last_body")));
                }
            }
        } catch (SQLException ex) {
            throw new DataAccessException("Lecture des conversations impossible", ex);
        }
        return result;
    }

    // ---- Messages -------------------------------------------------------

    public ChatMessage insertMessage(long conversationId, long senderId, String senderName,
                                     Long recipientId, String body, Long bookingId) {
        String now = DateTimeUtil.now();
        String sql = "INSERT INTO chat_messages(conversation_id, sender_id, sender_name, recipient_id, body, sent_at, booking_id)"
                + " VALUES (?,?,?,?,?,?,?)";
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setLong(1, conversationId);
            statement.setLong(2, senderId);
            statement.setString(3, senderName);
            if (recipientId == null) {
                statement.setNull(4, java.sql.Types.INTEGER);
            } else {
                statement.setLong(4, recipientId);
            }
            statement.setString(5, body);
            statement.setString(6, now);
            if (bookingId == null) {
                statement.setNull(7, java.sql.Types.INTEGER);
            } else {
                statement.setLong(7, bookingId);
            }
            statement.executeUpdate();
            long id;
            try (ResultSet keys = statement.getGeneratedKeys()) {
                keys.next();
                id = keys.getLong(1);
            }
            return new ChatMessage(id, conversationId, senderId, senderName, recipientId, body, now, null, bookingId);
        } catch (SQLException ex) {
            throw new DataAccessException("Enregistrement du message impossible", ex);
        }
    }

    public List<ChatMessage> findMessages(long conversationId, int limit) {
        String sql = "SELECT * FROM chat_messages WHERE conversation_id=? ORDER BY id ASC LIMIT ?";
        List<ChatMessage> result = new ArrayList<>();
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, conversationId);
            statement.setInt(2, limit <= 0 ? 500 : limit);
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    result.add(mapMessage(rs));
                }
            }
        } catch (SQLException ex) {
            throw new DataAccessException("Lecture des messages impossible", ex);
        }
        return result;
    }

    public int markRead(long conversationId, long userId) {
        String insertReads = """
                INSERT OR IGNORE INTO chat_message_reads(message_id, user_id, read_at)
                SELECT m.id, ?, ? FROM chat_messages m
                 WHERE m.conversation_id=? AND m.sender_id<>?
                """;
        String updateLegacyReadAt = """
                UPDATE chat_messages SET read_at=COALESCE(read_at, ?)
                 WHERE conversation_id=? AND sender_id<>? AND recipient_id=? AND read_at IS NULL
                """;
        try (Connection connection = databaseManager.openConnection()) {
            connection.setAutoCommit(false);
            try {
                int marked;
                try (PreparedStatement statement = connection.prepareStatement(insertReads)) {
                    statement.setLong(1, userId);
                    statement.setString(2, DateTimeUtil.now());
                    statement.setLong(3, conversationId);
                    statement.setLong(4, userId);
                    marked = statement.executeUpdate();
                }
                // Conserve le champ historique read_at pour les conversations privees.
                try (PreparedStatement statement = connection.prepareStatement(updateLegacyReadAt)) {
                    statement.setString(1, DateTimeUtil.now());
                    statement.setLong(2, conversationId);
                    statement.setLong(3, userId);
                    statement.setLong(4, userId);
                    statement.executeUpdate();
                }
                connection.commit();
                return marked;
            } catch (SQLException ex) {
                try {
                    connection.rollback();
                } catch (SQLException ignored) {
                }
                throw new DataAccessException("Marquage lu impossible", ex);
            }
        } catch (SQLException ex) {
            throw new DataAccessException("Connexion SQLite impossible", ex);
        }
    }

    public long unreadCount(long userId) {
        String sql = """
                SELECT COUNT(*) FROM chat_messages m
                 WHERE m.sender_id<>?
                   AND NOT EXISTS (
                       SELECT 1 FROM chat_message_reads r
                        WHERE r.message_id=m.id AND r.user_id=?
                   )
                   AND EXISTS (
                       SELECT 1 FROM conversation_participants p
                        WHERE p.conversation_id=m.conversation_id AND p.user_id=?
                   )
                """;
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, userId);
            statement.setLong(2, userId);
            statement.setLong(3, userId);
            try (ResultSet rs = statement.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        } catch (SQLException ex) {
            throw new DataAccessException("Comptage non-lus impossible", ex);
        }
    }

    private ChatMessage mapMessage(ResultSet rs) throws SQLException {
        return new ChatMessage(
                rs.getLong("id"),
                rs.getLong("conversation_id"),
                rs.getLong("sender_id"),
                rs.getString("sender_name"),
                getNullableLong(rs, "recipient_id"),
                rs.getString("body"),
                rs.getString("sent_at"),
                rs.getString("read_at"),
                getNullableLong(rs, "booking_id"));
    }

    private Optional<Long> queryForLong(String sql, long a, long b) {
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, a);
            statement.setLong(2, b);
            try (ResultSet rs = statement.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(rs.getLong(1));
                }
            }
        } catch (SQLException ex) {
            throw new DataAccessException("Requete SQLite impossible", ex);
        }
        return Optional.empty();
    }

    private Optional<Long> queryForLong(String sql, long a) {
        try (Connection connection = databaseManager.openConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, a);
            try (ResultSet rs = statement.executeQuery()) {
                if (rs.next()) {
                    return Optional.of(rs.getLong(1));
                }
            }
        } catch (SQLException ex) {
            throw new DataAccessException("Requete SQLite impossible", ex);
        }
        return Optional.empty();
    }

    private Long getNullableLong(ResultSet rs, String column) throws SQLException {
        long value = rs.getLong(column);
        return rs.wasNull() ? null : value;
    }


}
