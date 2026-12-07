package com.masalle.jms;

import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Codec JSON partage serveur/client pour les messages JMS.
 * Format : {@code TextMessage} contenant un JSON {@link JmsNotificationMessage}.
 */
public final class JmsMessageCodec {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private JmsMessageCodec() {
    }

    public static String toJson(JmsNotificationMessage message) {
        try {
            return MAPPER.writeValueAsString(message);
        } catch (Exception ex) {
            throw new IllegalStateException("Serialisation JSON du message JMS impossible", ex);
        }
    }

    public static JmsNotificationMessage fromJson(String json) {
        try {
            return MAPPER.readValue(json, JmsNotificationMessage.class);
        } catch (Exception ex) {
            throw new IllegalStateException("Lecture JSON du message JMS impossible : " + ex.getMessage(), ex);
        }
    }
}
