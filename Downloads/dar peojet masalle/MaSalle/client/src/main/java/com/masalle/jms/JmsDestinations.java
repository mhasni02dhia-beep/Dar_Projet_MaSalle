package com.masalle.jms;

/** Noms des destinations JMS MaSalle. */
public final class JmsDestinations {

    /** Topic diffuse a tous les abonnes : notifications systeme. */
    public static final String ROOM_NOTIFICATIONS_TOPIC = "room.notifications";

    /** Topic du chat (diffusion controlee ; le contenu prive passe par file privee). */
    public static final String CHAT_TOPIC = "chat.messages";

    /** Prefixe des files JMS privees par destinataire. */
    public static final String CHAT_QUEUE_PREFIX = "chat.user.";

    private JmsDestinations() {
    }

    /** File JMS privee d'un utilisateur. */
    public static String chatQueueForUser(long userId) {
        return CHAT_QUEUE_PREFIX + userId;
    }
}
