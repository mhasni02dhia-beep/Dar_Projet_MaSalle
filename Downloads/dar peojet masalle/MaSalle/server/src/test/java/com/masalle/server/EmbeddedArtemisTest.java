package com.masalle.server;

import org.apache.activemq.artemis.core.config.impl.ConfigurationImpl;
import org.apache.activemq.artemis.core.server.embedded.EmbeddedActiveMQ;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

/**
 * Broker Apache ActiveMQ Artemis EMBARQUE pour les tests JMS reels.
 * Transport in-VM (vm://0), sans persistance, sans securite : un vrai broker
 * JMS, pas une simulation. Pour un test contre un broker externe, voir
 * docs/fonctionnement-jms.md.
 */
public abstract class EmbeddedArtemisTest {

    protected EmbeddedActiveMQ broker;

    @BeforeEach
    public void startBroker() throws Exception {
        ConfigurationImpl configuration = new ConfigurationImpl();
        configuration.setPersistenceEnabled(false);
        configuration.setSecurityEnabled(false);
        configuration.setJournalDirectory("target/artemis-test-journal");
        configuration.addAcceptorConfiguration("in-vm", "vm://0");
        configuration.setGlobalMaxSize(64L * 1024 * 1024);
        broker = new EmbeddedActiveMQ();
        broker.setConfiguration(configuration);
        broker.start();
    }

    @AfterEach
    public void stopBroker() throws Exception {
        if (broker != null) {
            broker.stop();
            broker = null;
        }
    }

    protected static final String VM_URL = "vm://0";
}
