package com.masalle.server.jms;

import com.masalle.config.AppConfig;
import org.apache.activemq.artemis.jms.client.ActiveMQConnectionFactory;

import jakarta.jms.ConnectionFactory;

/**
 * Fabrique le {@link ConnectionFactory} Jakarta JMS vers Apache ActiveMQ Artemis.
 *
 * Configuration (proprietes systeme ou variables d'environnement) :
 *   -Dmasalle.jms.url=tcp://localhost:61616   (MASALLE_JMS_URL)
 *   -Dmasalle.jms.user=artemis                (MASALLE_JMS_USER)
 *   -Dmasalle.jms.password=artemis            (MASALLE_JMS_PASSWORD)
 *
 * Les valeurs par defaut sont uniquement destinees au developpement local,
 * jamais a une exposition reseau en production.
 */
public final class JmsConnectionFactoryProvider {

    public static final String DEFAULT_URL = "tcp://localhost:61616";
    // centralise dans AppConfig.jmsUrl()

    private JmsConnectionFactoryProvider() {
    }

    public static String url() {
        return AppConfig.jmsUrl();
    }

    /** Cree un nouveau ConnectionFactory. L'appelant gere la fermeture des connexions. */
    public static ConnectionFactory create() {
        ActiveMQConnectionFactory factory = new ActiveMQConnectionFactory(url());
        String user = AppConfig.jmsUser();
        String password = AppConfig.jmsPassword();
        if (user != null && !user.isBlank()) {
            factory.setUser(user);
            factory.setPassword(password == null ? "" : password);
        }
        return factory;
    }
}
