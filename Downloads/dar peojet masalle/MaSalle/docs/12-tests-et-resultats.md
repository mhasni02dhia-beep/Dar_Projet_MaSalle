# 12 — Tests et résultats

## Résultat checkpoint MaSalle Excellence

Commande réellement exécutée : `mvn -B -ntp clean test`. 

```text
[INFO] Tests run: 4,  Failures: 0, Errors: 0, Skipped: 0   -- masalle-jndi
[INFO] Tests run: 79, Failures: 0, Errors: 0, Skipped: 0   -- masalle-server
[INFO] Tests run: 17, Failures: 0, Errors: 0, Skipped: 0   -- masalle-client
[INFO] BUILD SUCCESS
```

**Total : 100 tests, 0 échec.** Baseline avant additions checkpoint : 86 tests
(72 serveur + 14 client). Ajouts : **TCP presence** serveur 6 + client 3,
**JNDI LDAP** 4 + availability + web etc. 

**CORBA test séparé réellement exécuté**, hors Maven reactor Java17 :
JDK Temurin **1.8.0_514**, JacORB **3.9**, omniORB **4.3.4**, omniORBpy
**4.3.4**, zeep, MaSalle SOAP + SQLite. Chaîne Java → CORBA → Python → MaSalle
SOAP. `checkAvailability` `available=true`, `roomName="Amphi A"`, `capacity=120`,
`message="La salle Amphi A est disponible sur ce creneau."` ; `getServerStatus`
`status="UP"`, `database="SQLite OK - masalle.db"`. IOR + `corbaloc`. 

**JNDI réellement exécuté** : OpenLDAP `masalle-ldap`, racine
`dc=masalle,dc=local`, OU `ou=services`, entrée `cn=MaSalleServices`, 5
`labeledURI`, rebind/lookup, server publish + `ldapsearch`. 

**TCP réellement exécuté** : PING/PONG, STATUS, register, heartbeat, disconnect,
reconnect, reaper, brutal close, shutdown, timeout, unknown, 2 clients. 

**Chat / RMI / JMS précédemment + checkpoint validés** : ChatView `CHAT_UI_OK`,
`TWO_CLIENT_CONVERSATION_OK`, realTime/history/privacy/unread/read,
`FullRuntimeDiagnostic` REST/SOAP/RMI/JMS/Chat `UP`, `RmiServerSafetyTest`,
Rmi callback sharing, reconnexion, JMS tests. Distributions `mvn -DskipTests
clean package`, standalone server/client `BUILD SUCCESS`, no `common`, no `test`,
no `target`, no db. 

## Scénario principal multi-VM

**Non exécuté** : VM1 `192.168.31.195`, VM2 `192.168.31.119`, VM3 optionnel,
UFW, LDAPS/TLS, CORBA Java-Python cross-machine, WebSocket, app React, test GUI
utilisateur final. Ne pas déclarer `TWO_CLIENT_CONVERSATION_OK` 3 VM sans les
machines. 

Voir `docs/scenarios-tests.md`, `docs/excellence-gaps.md`. 
