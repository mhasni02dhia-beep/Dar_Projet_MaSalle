# JMS — Apache ActiveMQ Artemis

- Jakarta JMS `ConnectionFactory`, `Session`, `MessageProducer`, `MessageConsumer`.
- **Topic `room.notifications`** événements généraux + reservation + room updates.
- Files privées `chat.user.<userId>`. Routage uniquement destinataire ; pas de
  fan-out du contenu privé. Tiers ne peut pas lire historique/JMS privé.
- `JmsNotificationMessage`, `JmsMessageCodec`, `JmsEventType`, `JmsDestinations`,
  `JmsNotificationPublisher`, `JmsNotificationSubscriber`, `ChatMessagePublisher`,
  `ChatMessageSubscriber`, `ChatService`, `ChatDao`. 
- Événements `BOOKING_CREATED`, `BOOKING_CANCELLED`, `BOOKING_ACCEPTED`,
  `BOOKING_REFUSED`, `ROOM_UPDATED`, `CHAT_MESSAGE`. Réservation `PENDING`,
  `ACCEPTED`, `REFUSED`, annulation, `OWNER/USER/ADMIN`. 
- **Publication après COMMIT**. Asynchrone **mono-thread** par publisher,
  best-effort, non bloquante, `failedCount`. SQLite = source durable ;
  historique lisible si broker indisponible ; panne broker ne fait pas échouer
  métier committé. 
- Client reconnexion automatique 5 s + statut JMS + hors-ligne/historique.
- Chat privé + lié réservation, participants vérifiés serveur, historique
  persisté, non-lus `chat_message_reads`, `markRead`, `unreadCount`, readAt.
- `ChatMessagePublisher.close()` + `JmsNotificationPublisher.close()` +
  `RestServer.stop`. URL/user/password partagée `AppConfig` + `JmsConnectionFactoryProvider`.

Config `masalle.jms.url`, `masalle.jms.user`, `masalle.jms.password`,
`masalle.jms.topic`, `masalle.jms.enabled` ; `MASALLE_JMS_URL`, `MASALLE_JMS_USER`,
`MASALLE_JMS_PASSWORD`, `MASALLE_JMS_TOPIC`, `MASALLE_JMS_ENABLED`. Défaut
`tcp://localhost:61616`; VM1 `tcp://IP_VM1:61616`. **Windows local si 61616
exclu** `JMS_HOST_PORT=62000` + `MASALLE_JMS_URL=tcp://localhost:62000`.

Docker Artemis : `docker compose up -d artemis`. Service compose `artemis` ;
nom conteneur `masalle-artemis`. Port `8161`. 

**Tests réels** : `JmsMessagingTest`, `DistributedIntegrationTest`, `ChatJmsTest`,
`ChatReadStateTest`, client subscriber smoke, `TwoClientConversationSmoke`,
`FullRuntimeDiagnostic`. Checkpoint `TWO_CLIENT_CONVERSATION_OK`, realTime,
history, privacy, unread, JMS `failedCount=0`, clean queues. `mvn clean test`.
**Multi-VM reste à valider sur VM1/VM2/VM3.**
