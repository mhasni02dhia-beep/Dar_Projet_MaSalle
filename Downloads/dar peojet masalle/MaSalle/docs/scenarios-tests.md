# Scénarios de test

## Commandes projet

```bash
mvn -B -ntp clean test                         # 100 checkpoint ; total courant affiché
mvn -B -ntp -pl jndi test                       # JNDI LDAP réel si LDAP dispo, skip propre sinon
mvn -B -ntp -pl server test -Dtest=TcpPresenceServerTest
mvn -B -ntp -pl server test -Dtest=RmiReservationTest,RmiNotificationTest,RmiServerSafetyTest
mvn -B -ntp -pl server test -Dtest=JmsMessagingTest,ChatJmsTest,ChatReadStateTest
mvn -B -ntp -pl server test -Dtest=DistributedIntegrationTest,CrossProtocolTest,RestApiTest,SoapServiceTest
mvn -B -ntp -pl client test -Dtest=TcpPresenceConnectorTest,RmiNotificationClientTest
mvn -DskipTests clean package
```
**Artemis** `docker compose up -d artemis`. **LDAP** `docker compose up -d masalle-ldap`. 
**Windows local JMS** `JMS_HOST_PORT=62000`, `MASALLE_JMS_URL=tcp://localhost:62000`. 

## Matrice des tests

| # | Zone | Tests réels | État local | Multi-VM |
|---|---|---|---|---|
|1|Authentification|login/register/logout/token invalid/expired, Bearer|implémenté|à rejouer|
|2|Rôles|USER/OWNER/ADMIN, accès protégés serveur, owner/admin isolation|implémenté|à rejouer|
|3|Réservation|création, PENDING, accept/refuse, cancel, historique|implémenté|à rejouer|
|4|Conflits|anti-chevauchement, concurrence `BEGIN IMMEDIATE`, boundary|implémenté|à rejouer|
|5|Capacité|participants > capacity rejet, capacity valide|implémenté|à rejouer|
|6|RMI|registry/lookup, reservation, cancel, availability, accept/refuse, callbacks, RemoteException, concurrence, SQLite, Safety|implémenté local|à rejouer 3 VM|
|7|JMS|topic, queues, publisher/subscriber, booking events, cancel, room, chat, reconnect, persistence, shutdown, multi-abonnés, failedCount=0|implémenté local|à rejouer 3 VM|
|8|Chat|privé, booking, realtime, history, unread, read, permissions, third-party exclusion, Desktop-Desktop local; Web si implémenté|implémenté local|à rejouer 3 VM|
|9|Notifications|SQLite persisted, RMI/JMS push, read/unread admin owner user, event types|implémenté local|à rejouer|
|10|CORBA Java-Python|JDK8 + omniORB + JacORB + MaSalle SOAP ; checkAvailability + getServerStatus ; IOR + corbaloc + output `available=true`, `Amphi A`, `capacity=120`, `UP`|implémenté local réellement exécuté|à rejouer 3 VM|
|11|JNDI LDAP|OpenLDAP real ; OU create ; rebind ; 5 labeledURI ; discover ; check ; unpublish ; priority ; client mapping ; server publish prints + ldapsearch|implémenté local réellement exécuté|à rejouer 3 VM + secure|
|12|Socket TCP|PING/PONG STATUS register heartbeat disconnect reconnect reaper brutal timeout unknown shutdown close two scenarios|implémenté local|à rejouer multi-VM|
|13|Accès simultané|2+ clients, concurrent bookings, RMI 2 callbacks, JMS multi-subscribers, chat privacy, no chat cross-talk|implémenté local partiel|à rejouer|
|14|Persistance|SQLite close/restart, history, notifications, chat reads, no test data pollution, no committed db|implémenté local|backup restore à rejouer|
|15|Sécurité|PBKDF2, roles, ownership, CSRF no, audit partial; TLS/LDAPS/RMI/JMS secure **gaps**|partiel honnête|hardening requis|
|16|Multi-machines|VM1+VM2+VM3 bridged 192.168.31.195/.119/.120, UFW, ping, REST/SOAP/RMI/JMS/CORBA/JNDI/TCP, 2 clients, disconnect|kit + checklist, **non exécuté ici**|à exécuter|

## Scénario principal

See `docs/deploiement-multi-machines.md`. 

## Diagnostic données de test

Préfixes `TEST_`, `TEST_DISCUSSION_`, `TEST_DIAG_`, `TEST_FLUX_`, `TEST_JAVAFX` ;
smoke tests nettoient. Ne pas supprimer données utilisateur sans inspection.
JMS queues `chat.user.<id>`, `room.notifications` ; purge uniquement connus.
SQLite `chat_messages`, `conversations`, `conversation_participants`,
`chat_message_reads`, `notifications`, `bookings` ; pas de `DROP`, pas de reset
avec données réelles. Backup avant purge.
