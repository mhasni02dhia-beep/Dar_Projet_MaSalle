# Java RMI

- `ReservationRemote` + `ReservationRemoteImpl`, `MaSalleReservationService`.
- Registre `LocateRegistry`, exports `UnicastRemoteObject`, ports `1099`, `1100`,
  `1101`, `1102` clients.
- Opérations réelles : disponibilité, réservation, annulation, acceptation,
  refus, salles, authentification token, règles MaSalle communes SQLite ;
  `RemoteException`, `NotBoundException`, `ConnectException`, `NoSuchObject`.
- **Notifications callback** : `NotificationHub`, `NotificationListener`,
  `RmiNotificationClient`, `RmiNotificationHub`, `MaSalleNotifications`.
  `BOOKING_CREATED`, `BOOKING_CANCELLED`, `BOOKING_ACCEPTED`, `BOOKING_REFUSED`,
  `ROOM_UPDATED`, chat séparé JMS. Composite RMI+JMS. 
- Ports RMI fixes + `java.rmi.server.hostname`. `masalle.rmi.host`,
  `masalle.server.host`, `masalle.rmi.url`, `masalle.rmi.port`,
  `masalle.rmi.callback.port`, `masalle.client.host`. `MASALLE_RMI_*`.
- **Sécurité serveur** : preflight ports ; refuser 2e serveur ; ne pas `unbind`
  les services d'un serveur actif ; `stop()` ne retire que les bindings créés
  par l'instance ; exports fermés ; `close`. 
- **Deux clients** : `RmiNotificationClientTest` + `RmiReservationTest` +
  scénario checkpoint `TWO_CLIENT_CONVERSATION_OK` (chat JMS séparé). Deux
  clients même machine callback auto 1102→1103 + test. Tests reconnexion/panne.

Tests : `mvn -pl server test -Dtest=RmiReservationTest,RmiNotificationTest,RmiServerSafetyTest`
et `mvn -pl client test -Dtest=RmiNotificationClientTest`.
Multi-VM : login 2 comptes distincts, reservation cross-client, accept/refuse,
cancel, callback received, notifications SQLite, déconnexion/reconnexion,
`check-connection.sh`. **Multi-VM non revendiqué ici.**
