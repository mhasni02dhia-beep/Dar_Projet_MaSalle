# MaSalle — Application répartie Java (DAR 2026-2027)

## Technologies utilisées et leurs rôles

| Technologie | Rôle |
|---|---|
| **Java 17** | langage, compilation `--release 17` |
| **Maven multi-modules** | `server`, `client` (aucun module `common` séparé) |
| **Java RMI** | appels distants synchrones (`ReservationRemote`) + push notifications (`NotificationHub` callbacks) ; registre `LocateRegistry`, `UnicastRemoteObject`, `RemoteException`, arrêt propre |
| **Jakarta JMS + Apache ActiveMQ Artemis** | messagerie asynchrone ; **Topic `room.notifications`**, files privées `chat.user.<id>`, Publisher/Subscriber, messages JSON `TextMessage` |
| **REST (JAX-RS / Jersey)** | commandes `GET/POST/PUT/PATCH/DELETE /api/...` ; routes historiques + nouveaux endpoints ; authentification Bearer |
| **SOAP (JAX-WS)** | service `checkRoomAvailability`, `bookRoom`, `cancelBooking` ; WSDL (inchangé) |
| **JavaFX** | interface graphique (pas console) ; thread d'arrière-plan + `Platform.runLater` ; indicateurs **REST/SOAP/RMI/JMS** ; section **Chat** |
| **SQLite (JDBC)** | persistance ; `users`, `sessions`, `notifications`, `rooms`, `bookings`, `conversations`, `conversation_participants`, `chat_messages` ; triggers ; transactions `BEGIN IMMEDIATE` |
| **PBKDF2** | hachage des mots de passe (jamais en clair) |
| **Docker / Docker Compose** | broker ActiveMQ Artemis (`docker-compose.yml`) |


### Appel distant synchrone vs messagerie asynchrone

- **RMI = synchrone**
- **JMS = asynchrone** 
- **Notifications persistées SQLite** 


## Création de la base SQLite et données de test


| Rôle | Email | Mot de passe |
|---|---|---|
| ADMIN | `admin@masalle.local` | `Admin123!` |
| OWNER | `proprietaire@masalle.local` | `Owner123!` |
| USER | `utilisateur@masalle.local` | `User123!` |

## Lancement du broker

```bat
docker compose up -d artemis
:: console : http://localhost:8161  (artemis / artemis)
```

Linux : `docker compose up -d artemis`.
Sans Docker : installer Apache ActiveMQ Artemis et `artemis run` (port 61616).

## Lancement du serveur

```bat
mvn -B -ntp -pl server exec:exec
```

## Lancement des clients (deux clients pour la démo)

**Client 1** et **client 2** (deux terminaux) :

```bat
mvn -B -ntp -pl client javafx:run
```
## Ports utilisés

| Port | Service |
|---|---|
| **61616** | JMS Apache ActiveMQ Artemis (tcp) |
| **8161** | Console web Artemis |
| **8080** | REST `/api` + interface web historique |
| **8081** | SOAP `/ws/reservation` + WSDL |
| **1099** | Registre RMI (`MaSalleReservationService`, `MaSalleNotifications`) |
