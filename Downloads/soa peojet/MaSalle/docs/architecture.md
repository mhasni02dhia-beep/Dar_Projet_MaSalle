# Architecture MaSalle

Voir `architecture-distribuee.md`, `fonctionnement-rmi.md`, `fonctionnement-jms.md`,
`fonctionnement-corba.md`, `fonctionnement-jndi.md`, `fonctionnement-socket.md`.

## Serveur central

Un seul **MaSalle-Server**, une base **SQLite** centrale, N clients
JavaFX / Web (voir limitations `excellence-gaps.md`). REST `8080`, SOAP `8081`,
RMI `1099` + `1100` + `1101`, JMS Artemis `61616`, presence TCP `1108`,
JNDI LDAP externe `389`, CORBA externe `2809`. Règles métier uniques
(`RoomService`, `BookingService`, `ChatService`, `AuthService`...). Clients
n'accèdent jamais directement à SQLite.

## Canaux

- REST : commandes + requêtes + santé + admin + chat historique.
- SOAP : disponibilité, réservation, annulation.
- RMI : appels synchrones reservation + callbacks notifications.
- JMS : événements async + chat + notifications + reconnexion ; SQLite source
  durable.
- TCP : présence + heartbeat + connexion/déconnexion.
- CORBA : `MaSalleCORBA.RoomService` Java-Python `checkAvailability`, `getServerStatus`.
- JNDI LDAP : découverte optionnelle adresses REST/SOAP/RMI/CORBA/JMS.

## Diagramme UML séquence — reservation + chat

```text
Client A → REST/SOAP/RMI → BookingService → SQLite COMMIT
BookingService → CompositeBookingEventPublisher → RMI + JMS (async, best-effort)
JMS room.notifications → Clients abonnés
SQLite notifications → UI après reload + temps réel JMS/RMI
Client A → ChatService.sendPrivate → permissions → SQLite COMMIT
ChatMessagePublisher → Queue chat.user.<recipientId> → Client B uniquement
```
Contenu `PENDING/ACCEPTED/REFUSED`, `BOOKING_CREATED/CANCELLED/ACCEPTED/REFUSED`,
`ROOM_UPDATED`, `CHAT_MESSAGE`, rôles `OWNER/USER/ADMIN`, anti-chevauchement,
capacité, autorisations, historique.
