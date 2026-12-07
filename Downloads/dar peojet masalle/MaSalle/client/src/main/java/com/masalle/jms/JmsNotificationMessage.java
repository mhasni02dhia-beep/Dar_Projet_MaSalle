package com.masalle.jms;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.io.Serial;
import java.io.Serializable;
import java.util.UUID;

/**
 * Message JMS MaSalle au format JSON (TextMessage).
 *
 * Champs minimaux exiges : type d'evenement, identifiant d'evenement,
 * identifiant + nom de salle, identifiant de reservation, date de l'evenement,
 * description. Les champs additionnels restent optionnels.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class JmsNotificationMessage implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    private String eventId;
    private JmsEventType eventType;
    // Champs additionnels (notamment CHAT_MESSAGE)
    private Long messageId;
    private Long conversationId;
    private Long senderId;
    private String senderName;
    private Long recipientId;
    private String body;
    private Long bookingId;
    private Long roomId;
    private String roomName;
    private String occurredAt;
    private String description;
    private String title;
    private String organizer;
    private String startDateTime;
    private String endDateTime;
    private String status;

    public JmsNotificationMessage() {
    }

    public static JmsNotificationMessage builder(JmsEventType type) {
        JmsNotificationMessage m = new JmsNotificationMessage();
        m.eventId = UUID.randomUUID().toString();
        m.eventType = type;
        return m;
    }

    public String getEventId() {
        return eventId;
    }

    public void setEventId(String eventId) {
        this.eventId = eventId;
    }

    public JmsEventType getEventType() {
        return eventType;
    }

    public Long getMessageId() { return messageId; }
    public void setMessageId(Long messageId) { this.messageId = messageId; }
    public Long getConversationId() { return conversationId; }
    public void setConversationId(Long conversationId) { this.conversationId = conversationId; }
    public Long getSenderId() { return senderId; }
    public void setSenderId(Long senderId) { this.senderId = senderId; }
    public String getSenderName() { return senderName; }
    public void setSenderName(String senderName) { this.senderName = senderName; }
    public Long getRecipientId() { return recipientId; }
    public void setRecipientId(Long recipientId) { this.recipientId = recipientId; }
    public String getBody() { return body; }
    public void setBody(String body) { this.body = body; }

    public void setEventType(JmsEventType eventType) {
        this.eventType = eventType;
    }

    public Long getBookingId() {
        return bookingId;
    }

    public void setBookingId(Long bookingId) {
        this.bookingId = bookingId;
    }

    public Long getRoomId() {
        return roomId;
    }

    public void setRoomId(Long roomId) {
        this.roomId = roomId;
    }

    public String getRoomName() {
        return roomName;
    }

    public void setRoomName(String roomName) {
        this.roomName = roomName;
    }

    public String getOccurredAt() {
        return occurredAt;
    }

    public void setOccurredAt(String occurredAt) {
        this.occurredAt = occurredAt;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getOrganizer() {
        return organizer;
    }

    public void setOrganizer(String organizer) {
        this.organizer = organizer;
    }

    public String getStartDateTime() {
        return startDateTime;
    }

    public void setStartDateTime(String startDateTime) {
        this.startDateTime = startDateTime;
    }

    public String getEndDateTime() {
        return endDateTime;
    }

    public void setEndDateTime(String endDateTime) {
        this.endDateTime = endDateTime;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }
}
