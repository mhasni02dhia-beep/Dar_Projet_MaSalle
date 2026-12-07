# Fonctionnement Socket TCP — presence + heartbeat MaSalle

## Objectif

Un vrai canal **TCP séparé** (`ServerSocket` + `Socket`, thread daemon par
connexion) suit la présence des clients. Il ne duplique **pas** le chat JMS ni
les notifications métier RMI/JMS. Le serveur MaSalle démarre `TcpPresenceServer`
et l'appli JavaFX `MaSalleApp` connecte `TcpPresenceConnector` après login.

## Topologie / ports

- Port serveur **1108** (TCP).
  - `masalle.tcp.presence.port`, `MASALLE_TCP_PRESENCE_PORT`.
- Bind serveur `0.0.0.0` (`masalle.bind.host`, `MASALLE_BIND_HOST`).
- Adresse client `masalle.tcp.presence.host`, `MASALLE_TCP_PRESENCE_HOST`
  (défaut serveur principal). En multi-VM : `MASALLE_TCP_PRESENCE_HOST=IP_VM1`
  ou `MASALLE_SERVER_HOST=IP_VM1`.
- Client id : `desktop-<userId>-<pid>-<uuid>`. Rôle USER/OWNER/ADMIN transmis.
- Heartbeat client **5 s**. Timeout serveur `masalle.tcp.presence.timeoutMillis`
  / `MASALLE_TCP_PRESENCE_TIMEOUT_MS`, défaut **30 s**. Reaper scheduler retire
  les clients dont `lastHeartbeat` est trop vieux. Le stale check périodique est
  interne (aucun sleep externe).

UFW VM1 : `sudo ufw allow from 192.168.31.0/24 to any port 1108 proto tcp`.
Aucun serveur local sur VM2/VM3.

## Protocole ligne par ligne

UTF-8, commandes terminées `\n`. Sur connexion serveur envoie
`HELLO MaSalle-presence v1`.

| Commande client | Réponse serveur | Effet |
|---|---|---|
| `PING` | `PONG <epochMillis>` | sonde disponibilité, pas d'enregistrement |
| `STATUS` | `STATUS OK clients=N service=MaSalle tcpPort=P` | état réel |
| `CLIENT <id> [role] [host]` | `WELCOME <id>` | connexion + `CONNECTED` |
| `HEARTBEAT <id>` | `OK` | `lastHeartbeat=now` + `HEARTBEAT` |
| `DISCONNECT <id>` | `BYE` | retrait + `DISCONNECTED`, fermeture |
| `QUIT` | `BYE` | retrait lié à la connexion + `DISCONNECTED`, fermeture |
| inconnu / vide | `ERROR ...` | rien n'est inventé |

**Connexion déjà enregistrée** : un nouveau `CLIENT` même id remplace proprement
l'ancienne entrée, émet `DISCONNECTED` puis `CONNECTED`. **Heartbeat client
inconnu** : enregistrement implicite + `CONNECTED`. **Reconnexion** : connexion
+ enregistrement + heartbeat planifié. **Socket fermée** sans `DISCONNECT` :
retrait automatique. **Même connexion, autre id** : ancien id retiré.
**Serveur arrêté** : sockets clients/serveur fermés, scheduler arrêté, threads
arrêtés, `DISCONNECTED` émis pour clients restants ; `close()` idempotent.
**Client `close()`** : `DISCONNECT`, `BYE`, fermeture socket + scheduler ;
sans blocage indéfini. `connect()` timeout. Écritures/lectures synchronisées par
`ReentrantLock`. Heartbeat client ignore temporairement erreurs réseau ;
vérifier reconnexion externe si le broker/serveur revient.

## Événements serveur

`TcpPresenceEvent` : `CONNECTED`, `HEARTBEAT`, `DISCONNECTED`, `clientId`,
`role`, `remoteAddress`, `at`, `detail`. `getConnectedClients()` renvoie snapshot
trié `clientId`, `role`, `remoteAddress`, `connectedAt`, `lastHeartbeat`,
`connectionId`. `getConnectedClientCount`. Server logs (sans heartbeat flooding)
`[TCP] CONNECTED/DISCONNECTED`. **Écran supervision** : connexion TCP réelle,
pas une sonde fictive.

## Tests réellement exécutés

`TcpPresenceServerTest` (6 tests réels) :
1. `PING/PONG`, `STATUS`, 2 clients, rôles, heartbeat, `lastHeartbeat`, déconnexion + reconnexion.
2. événements `CONNECTED`, `HEARTBEAT`, `DISCONNECTED`.
3. reaper heartbeat timeout.
4. commande inconnue `ERROR`.
5. connexion perdue sans `DISCONNECT`.
6. `DISCONNECT` propre `BYE` + retrait. `serverShutdownEmitsDisconnectedForRemainingClients` vérifie `DISCONNECTED server shutdown`.

`TcpPresenceConnectorTest` (3) : connexion, PING/PONG, heartbeat, STATUS,
DISCONNECT, port fermé, connexion refusée, `ping=-1`, `close()` idempotent.
Suite globale `mvn clean test` : **100 tests au total** (79 serveur + 17 client
+ 4 JNDI dans le checkpoint MaSalle Excellence). Aucun test multi-machine
revendiqué sans VM.

## Commandes réelles

Protocol test PowerShell / TCP :
```powershell
$c=New-Object Net.Sockets.TcpClient('localhost',1108)
$s=$c.GetStream(); $w=New-Object IO.StreamWriter($s); $r=New-Object IO.StreamReader($s)
$r.ReadLine(); $w.WriteLine('PING'); $w.Flush(); $r.ReadLine()
$w.WriteLine('CLIENT test USER'); $w.Flush(); $r.ReadLine()
$w.WriteLine('HEARTBEAT test'); $w.Flush(); $r.ReadLine()
$w.WriteLine('DISCONNECT test'); $w.Flush(); $r.ReadLine(); $c.Close()
```
Projet : `mvn -B -ntp -pl server test -Dtest=TcpPresenceServerTest` ;
`mvn -B -ntp -pl client test -Dtest=TcpPresenceConnectorTest`.
Multi-VM : `ping IP_VM1`, `Test-NetConnection IP_VM1 -Port 1108`, login deux
clients distincts, déconnexion propre + perte réseau, `STATUS`, logs VM1.
