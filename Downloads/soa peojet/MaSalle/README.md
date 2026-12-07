# MaSalle — Application répartie Java (DAR 2026-2027)

## Présentation du sujet

**MaSalle** est une plateforme de **gestion et de réservation de salles**
(universitaire ou professionnelle). Cette version transforme le projet initial
en **application répartie Java** conforme à l'énoncé « Développement
d'applications réparties » (DAR 2026-2027).

Le projet **n'a pas été recommencé de zéro** : il étend l'architecture
multi-modules Maven existante. Aucune fonctionnalité n'a été supprimée.

## Objectifs

Démontrer une véritable **architecture distribuée** en Java :

1. **Java RMI** — communication distante synchrone pour les **opérations de
   réservation** (appels de méthodes distantes) **+ notifications par callback**.
2. **JMS avec Apache ActiveMQ Artemis** — communication **asynchrone**
   Publisher/Subscriber pour les événements et le **chat temps réel**.
3. Conserver les protocoles historiques **REST** et **SOAP** comme interfaces
   complémentaires (ce ne sont **pas** les deux technologies DAR exigées).
4. **JavaFX** pour l'interface graphique, **SQLite** pour la persistance,
   authentification et rôles **USER / OWNER / ADMIN**.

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

## Schéma de communication

```text
┌────────────────────────────┐    ┌────────────────────────────┐
│ Client JavaFX A            │    │ Client JavaFX B            │
│ (REST + SOAP + RMI + JMS)  │    │ (REST + SOAP + RMI + JMS)  │
└──────┬───────┬───────┬─────┘    └──────┬───────┬───────┬─────┘
       │       │       │                 │       │       │
       │REST   │SOAP   │RMI              │REST   │SOAP   │RMI
       │       │       │ lookup          │       │       │
       ▼       ▼       ▼                 ▼       ▼       ▼
┌──────────────────────────────────────────────────────────────┐
│ Serveur MaSalle                                              │
│   REST :8080/api     SOAP :8081/ws/reservation               │
│   Registre RMI :1099 → MaSalleReservationService             │
│                      → MaSalleNotifications (callbacks)      │
│   JMS Publisher (après COMMIT)                               │
│   Services métier (RoomService/BookingService/ChatService…)  │
│   DAO JDBC  →  SQLite (data/masalle.db)                      │
└───────────────────────────────┬──────────────────────────────┘
                                │ JMS publish
                                ▼
                ┌───────────────────────────────┐
                │ Apache ActiveMQ Artemis       │
                │ tcp://localhost:61616         │
                │  Topic room.notifications     │
                │  Queue chat.user.<userId>     │
                └───────────────────────────────┘
                                │ JMS consume (abonnés)
                                ▼
                     Clients JavaFX (JmsNotificationSubscriber /
                     ChatMessageSubscriber) → Platform.runLater
```

### Appel distant synchrone vs messagerie asynchrone

- **RMI = synchrone** : le client appelle une méthode distante et **attend le
  résultat** ; une `RemoteException` remonte. Mêmes règles métier que REST/SOAP,
  aucune duplication. Idéal pour `bookRoom`, `cancelBooking`,
  `checkRoomAvailability`, `getAvailableRooms`.
- **JMS = asynchrone** : le serveur **publie** un message après `COMMIT` et
  **n'attend pas** les abonnés ; les abonnés reçoivent quand ils sont connectés.
  Idéal pour notifier `BOOKING_CREATED`, `BOOKING_ACCEPTED`, `CHAT_MESSAGE`…
  Une panne du broker **n'annule pas** l'opération métier déjà enregistrée.
- **Notifications persistées SQLite** : source de vérité durable ; les canaux
  RMI/JMS sont du temps réel en complément.

## Extensions « MaSalle Excellence » (checkpoint DAR 2026-2027)

Sans supprimer REST/SOAP/RMI/JMS ni les fonctionnalités existantes :

- **TCP presence + heartbeat** : `com.masalle.server.presence.TcpPresenceServer`
  + `TcpPresenceConnector`, port **1108**, connexion/déconnexion, heartbeat,
  inactivité, statut, arret propre. 
- **JNDI LDAP** : module `masalle-jndi`, `LdapServiceDirectory`, annuaire
  `labeledURI` REST/SOAP/RMI/CORBA/JMS, `rebind`, `lookup`, disponibilité ;
  serveur publie + client découvre si `MASALLE_JNDI_LDAP_ENABLED=true`.
  `docs/fonctionnement-jndi.md`, Docker `masalle-ldap`. 
- **CORBA Java-Python** : module isolé `corba/`, **JDK1.8** + **omniORB** +
  **JacORB 3.9**, IDL `MaSalleCORBA.RoomService`, `checkAvailability`,
  `getServerStatus`, test réel vers MaSalle SOAP/SQLite, IOR + `corbaloc`,
  scripts Windows/Linux. `docs/fonctionnement-corba.md`. 
- **RMI robuste** : preflight ports, callbacks `1102→1103→...`, statut combiné,
  shutdown safe + `RmiServerSafetyTest`. 
- **ChatView** : sélection conservée par conversation id, rendu, erreurs,
  envoi confirmé + test flux ; JMS chat publisher closing. 

**Non implémenté honnête** : FullCalendar / Recharts / shadcn / Tailwind,
WebSocket natif, CORBA/JNDI/multi-VM complet, TLS/LDAPS/RMI/JMS/CORBA sécurisé,
audit immuable, supervision JavaFX complète. Voir `docs/excellence-gaps.md`. 

Docs : `docs/architecture.md`, `docs/architecture-distribuee.md`,
`docs/fonctionnement-rmi.md`, `docs/fonctionnement-jms.md`,
`docs/fonctionnement-corba.md`, `docs/fonctionnement-jndi.md`,
`docs/fonctionnement-socket.md`, `docs/securite.md`,
`docs/deploiement-multi-machines.md`, `docs/scenarios-tests.md`,
`docs/guide-demonstration.md`. 

## Structure des modules

(Modules historiques)

```text
MaSalle/
├── pom.xml                 # parent + artemis.version, jakarta.jms
├── docker-compose.yml      # Apache ActiveMQ Artemis
├──                  # modèles, DTO, contrats RMI, contrats JMS, config, utils
│   └── com.masalle
│       ├── model/          # Room, Booking, BookingStatus, User, Role, Notification…
│       ├── dto/            # BookingRequest, AvailabilityView…
│       ├── rmi/            # ReservationRemote
│       ├── notification/   # NotificationHub, NotificationListener, NotificationEvent
│       ├── jms/            # JmsEventType, JmsDestinations, JmsNotificationMessage, JmsMessageCodec
│       ├── chat/           # ChatMessage, ChatConversation
│       ├── config/         # AppConfig
│       └── util/           # DateTimeUtil
├── server/                 # serveur distribué
│   └── com.masalle.server
│       ├── config/         # DatabaseManager (schéma, migrations, seeds, triggers)
│       ├── dao/            # RoomDao, BookingDao, UserDao, SessionDao, NotificationDao
│       ├── security/       # PasswordHasher, AuthPrincipal
│       ├── service/        # RoomService, BookingService, AuthService, UserService, NotificationService
│       ├── rmi/            # ReservationRemoteImpl, RmiServer
│       ├── notification/   # RmiNotificationHub, RmiNotificationServer, BookingEventPublisher, Composite…
│       ├── jms/            # JmsConnectionFactoryProvider, JmsNotificationPublisher
│       ├── chat/           # ChatService, ChatDao, ChatMessagePublisher
│       ├── rest/           # ressources JAX-RS (+ ChatResource), RestServer
│       └── soap/           # service JAX-WS
├── client/                 # client JavaFX
│   └── com.masalle.client
│       ├── api/            # RestClient, SoapClient
│       ├── rmi/            # RmiReservationClient
│       ├── notification/   # RmiNotificationClient, NotificationConsole
│       ├── jms/            # JmsNotificationSubscriber
│       ├── chat/           # ChatMessageSubscriber
│       └── ui/             # MainView, ChatView, espaces USER/OWNER/ADMIN…
├── scripts/                # .bat Windows
├── docs/                   # documentation d'évaluation
├── data/                   # masalle.db (créée au démarrage, ignorée par git)
└── postman/, soapui/       # outils de test historiques
```

## Prérequis

- **JDK 17+** (compile en `--release 17` ; testé aussi sur JDK plus récent)
- **Apache Maven 3.9+**
- **Docker + Docker Compose** (recommandé) pour Apache ActiveMQ Artemis
- OS Windows (scripts `.bat`) ou Linux/macOS (commandes Maven/Docker)

## Installation

```bat
mvn -B -ntp clean install
```

## Configuration d'Apache ActiveMQ Artemis

Variables (propriétés système `-D...` ou variables d'environnement) :

| Propriété | Env | Défaut |
|---|---|---|
| `masalle.jms.enabled` | `MASALLE_JMS_ENABLED` | `true` |
| `masalle.jms.url` | `MASALLE_JMS_URL` | `tcp://localhost:61616` |
| `masalle.jms.user` | `MASALLE_JMS_USER` | `artemis` |
| `masalle.jms.password` | `MASALLE_JMS_PASSWORD` | `artemis` |
| `masalle.jms.topic` | `MASALLE_JMS_TOPIC` | `room.notifications` |

> Mots de passe **de développement local** uniquement ; jamais de secret de
> production dans le dépôt. Le broker peut tourner sans authentification en
> dev local, mais pas exposé sur un réseau.

## Création de la base SQLite et données de test

La base `data/masalle.db` est **créée automatiquement** au démarrage. Tables
historiques + nouvelles + seeds. **Comptes de démonstration** (mots de passe
hachés PBKDF2, pas en clair) :

| Rôle | Email | Mot de passe |
|---|---|---|
| ADMIN | `admin@masalle.local` | `Admin123!` |
| OWNER | `proprietaire@masalle.local` | `Owner123!` |
| USER | `utilisateur@masalle.local` | `User123!` |

3 salles de démo créées, rattachées au compte OWNER. **Données de démo ≠
données fictives dans les tests** : les tests utilisent des bases SQLite
temporaires réelles.

**Réinitialiser** : arrêter le serveur, supprimer `data/masalle.db*`, relancer.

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
:: REST 8080, SOAP 8081, RMI 1099, SQLite data/masalle.db
```

## Lancement des clients (deux clients pour la démo)

**Client 1** et **client 2** (deux terminaux) :

```bat
mvn -B -ntp -pl client javafx:run
```

## Scénario de lancement simple

1. Démarrer **ActiveMQ Artemis** (`02-start-broker.bat` / `docker compose up -d artemis`).
2. Démarrer le **serveur MaSalle** (`03-start-server.bat` / `mvn -pl server exec:exec`).
3. Démarrer le **premier client JavaFX** (`04-start-client.bat` / `mvn -pl client javafx:run`).
4. Démarrer un **deuxième client JavaFX** (autre terminal).
5. Effectuer une réservation (REST, SOAP, **ou RMI** bouton « Nouvelle demande (RMI) »).
6. Vérifier la notification reçue sur les clients abonnés (pills **JMS/RMI** + **Chat**).

### Scripts Windows (`scripts\`)

| Script | Rôle |
|---|---|
| `01-build.bat` | `mvn clean install` |
| `02-start-broker.bat` | `docker compose up -d artemis` |
| `03-start-server.bat` | install + serveur MaSalle |
| `04-start-client.bat` | client JavaFX (répétable) |
| `05-tests.bat` | `mvn clean test` (RMI + JMS réels) |
| `06-stop-services.bat` | `docker compose down` + arrêt java |
| `02-run-server.bat`, `03-run-client.bat`, `04-tests.bat`, `05-xml-demo.bat`, `06-reset-db.bat`, `07-run-notification-listener.bat` | conservés (historiques) |

### Commandes Linux équivalentes

```bash
docker compose up -d artemis
mvn -B -ntp clean install
mvn -B -ntp -pl server exec:exec
mvn -B -ntp -pl client javafx:run      # répéter pour un 2e client
mvn -B -ntp clean test
docker compose down
```

## Ports utilisés

| Port | Service |
|---|---|
| **61616** | JMS Apache ActiveMQ Artemis (tcp) |
| **8161** | Console web Artemis |
| **8080** | REST `/api` + interface web historique |
| **8081** | SOAP `/ws/reservation` + WSDL |
| **1099** | Registre RMI (`MaSalleReservationService`, `MaSalleNotifications`) |

## Opérations RMI

Contrat `com.masalle.rmi.ReservationRemote extends java.rmi.Remote`, toutes
méthodes `throws RemoteException`. Service enregistré sous
**`MaSalleReservationService`** ; hub notifications sous **`MaSalleNotifications`**.

| Opération | Description |
|---|---|
| `ping()` | santé |
| `checkRoomAvailability(roomId, start, end)` | disponibilité sans réserver |
| `getAvailableRooms()` / `getAvailableRooms(start, end)` | salles libres |
| `bookRoom(token, BookingRequest)` | créer une demande `PENDING` (mêmes règles que REST) |
| `acceptBooking(token, id, comment)` | OWNER accepte |
| `refuseBooking(token, id, comment)` | OWNER refuse |
| `cancelBooking(token, bookingId)` | annuler (USER/OWNER/ADMIN selon rôle) |
| `getBooking(token, id)` | lire (propriétaire/OWNER/ADMIN) |
| `getMyBookings(token)` | mes réservations |

Client : `com.masalle.client.rmi.RmiReservationClient` (`connect()`, `lookup`,
gestion `RemoteException`, `reconnect()`, `close()`). **Aucune règle métier
n'est dupliquée** : tout passe par `BookingService`/`RoomService` ; token +
rôle revérifiés serveur. Hub notifications RMI `NotificationHub` conservé.

## Fonctionnement JMS Publisher/Subscriber

Événements `JmsEventType` publiés sur **Topic `room.notifications`** après
`COMMIT`, format **JSON** `JmsNotificationMessage` (`eventId`, `eventType`,
`bookingId`, `roomId`, `roomName`, `occurredAt`, `description`, …) :

`BOOKING_CREATED`, `BOOKING_CANCELLED`, `BOOKING_ACCEPTED`, `BOOKING_REFUSED`,
`ROOM_UPDATED`, `BOOKING_REQUEST`, `CHAT_MESSAGE`.

- **Publisher** `JmsNotificationPublisher` : asynchrone, thread dédié, ne
  bloque jamais la transaction, reconnexion, comptage des échecs.
- **Subscriber** `JmsNotificationSubscriber` (client) : thread d'arrière-plan,
  `Platform.runLater`, fermeture propre.
- **Chat privé** : `ChatMessagePublisher` → **file JMS `chat.user.<userId>`**
  (pas de diffusion à tous) ; `ChatMessageSubscriber`.
- `JmsConnectionFactoryProvider` : `ActiveMQConnectionFactory`, config AppConfig.

**Si JMS est indisponible** : l'événement **n'est pas perdu en silence** — il
est déjà **persisté en SQLite**, l'échec est journalisé + comptabilisé, la
connexion retentée au prochain message, et le client peut recharger l'historique.
La panne broker ne fait pas échouer la réservation ni le chat.

## Chat temps réel (§15)

Conversations **privées** (2 users) et **liées à une réservation** ; envoi/
réception temps réel ; historique persisté ; indicateur non-lus + notification
système `CHAT_MESSAGE`. Sécurité : identité = token, participants vérifiés,
message privé routé uniquement au destinataire. UI `ChatView`. Tables
`conversations`, `conversation_participants`, `chat_messages`. Voir
`docs/fonctionnement-jms.md`. Endpoints `/api/chat/*`.

## Endpoints REST conservés + ajoutés

Routes historiques **inchangées** : `/api/rooms`, `/api/bookings`, `/api/health`
(ouvertes). Nouveaux : `/api/auth/*`, `/api/me`, `/api/my/bookings`,
`/api/owner/*`, `/api/admin/*`, `/api/notifications/*`, `/api/chat/*`. Auth
`Authorization: Bearer`. **SOAP inchangé** (`checkRoomAvailability`, `bookRoom`,
`cancelBooking`).

## Tests

```bat
mvn -B -ntp clean test      :: ou scripts\05-tests.bat
```

Résultat **réellement exécuté** : `BUILD SUCCESS`, **100 tests (79 serveur + 17 client + 4 JNDI), 0 échec**. En plus des tests historiques (services, DAO, REST/SOAP réels,
concurrence, persistance, auth/rôles, XML, JavaFX), ajouts :

- **RMI réel** `RmiReservationTest` (registre, bind, lookup, dispo, réservation
  distante, annulation, conflit, capacité, autorisation, panne, concurrence,
  SQLite) ;
- **JMS réel** `JmsMessagingTest` + `DistributedIntegrationTest` (**broker
  Artemis embarqué**, topic, multi-abonnés, type+contenu, annulation,
  `ROOM_UPDATED`, arrêt broker, RMI↔JMS↔SQLite, multi-clients) ;
- **Chat réel** `ChatJmsTest` (2 users, privé non reçu par un tiers, SQLite,
  reconnexion, conversation liée à réservation, panne broker).

Les tests JMS utilisent un **vrai broker Apache ActiveMQ Artemis embarqué**
(`vm://0`), pas une simulation. Pour un test contre un broker **externe**,
démarrer Artemis (`02-start-broker.bat`) ; voir `docs/fonctionnement-jms.md`.
Aucun faux test. `mvn clean install` est la commande finale.

## Scénarios de démonstration

Voir `docs/guide-demonstration.md` et `docs/scenarios-tests.md`.
Compte + rôle, parcours USER→OWNER→ADMIN, RMI, JMS, chat 2 clients,
panne broker/serveur.

## Problèmes fréquents

| Symptôme | Solution |
|---|---|
| `AMQ219007 Cannot connect to server` / pill JMS indisponible | Démarrer Artemis (`docker compose up -d artemis`), vérifier `masalle.jms.url`, user/password ; l'historique SQLite reste disponible |
| `Address already in use` | Libérer 8080/8081/1099/61616/8161 ou `06-stop-services.bat` |
| RMI `NotBoundException` / `ConnectException` | Serveur MaSalle démarré avant le client ; `MaSalleReservationService` ; port 1099 |
| `ClassNotFoundException com.masalle...` | `mvn -DskipTests install` après modif `common` |
| base verrouillée SQLite | un seul serveur sur `data/masalle.db` ; arrêter les processus java |
| 401 / 403 | re-login ; rôle insuffisant ; compte désactivé |
| Artemis `getSubject is not supported` sur JDK récent | version Artemis ≥ 2.5x ; ici `artemis.version=2.57.0` |

## Documentation d'évaluation

- `docs/architecture-distribuee.md`
- `docs/fonctionnement-rmi.md`
- `docs/fonctionnement-jms.md`
- `docs/scenarios-tests.md`
- `docs/guide-demonstration.md`

---

## Livraison universitaire & travail en binôme

`.gitignore` propre : pas de `target/`, pas de `data/masalle.db`, pas de
secrets, pas de `*.log`. Aucun commit ni contribution fictive n'est fabriqué.
Répartition réaliste en binôme (suggestion, à ajuster) :

**Étudiant 1 — Communication distribuée + serveur**
- contrats `common` (`ReservationRemote`, `jms.*`, `chat.*`, `Notification*`) ;
- `ReservationRemoteImpl`, `RmiServer`, `RmiReservationClient` ;
- `JmsConnectionFactoryProvider`, `JmsNotificationPublisher`, Artemis, `docker-compose.yml` ;
- `CompositeBookingEventPublisher`, intégration `BookingService`/`RoomService`, `ServerApp` ;
- schéma SQLite + migrations + tests RMI/JMS/intégration.

**Étudiant 2 — Métier + IHM + chat + doc**
- authentification/rôles, REST/SOAP conservés, `ChatService`, `ChatDao`, `ChatResource`, `ChatMessagePublisher` ;
- client JavaFX : pills REST/SOAP/RMI/JMS, bouton RMI, `ChatView`, `ChatMessageSubscriber`, `JmsNotificationSubscriber`, `MaSalleApp` ;
- scripts Windows/Linux, README, `docs/`, tests chat/UI, scénario de démo + capsule vidéo.

**Capsule vidéo 2-3 min** : voir `docs/guide-demonstration.md`.
