# Guide de démonstration

## Démo locale une machine

1. `mvn -B -ntp clean test`. 
2. `docker compose up -d artemis`. Sous Windows si `61616` exclu :
   `JMS_HOST_PORT=62000`, `MASALLE_JMS_URL=tcp://localhost:62000`. 
3. Serveur `mvn -B -ntp -pl server exec:exec`. 
4. Client A `mvn -B -ntp -pl client javafx:run`. 
5. Client B `mvn -B -ntp -pl client javafx:run`. 

Comptes distincts : USER `utilisateur@masalle.local/User123!`, OWNER
`proprietaire@masalle.local/Owner123!`, ADMIN `admin@masalle.local/Admin123!`. 
**A** contacter B/OWNER/ADMIN, conversation privée, réservation, message.
**B** reçoit temps réel + notification + non-lu ; réponse ; historique ;
accept/refuse si OWNER/ADMIN. **Tiers** login autre compte vérifier non-reçu /
non lecture. JMS pill + RMI pill + TCP serveur + persistance après reconnexion. 

### Démo Web

```bash
cd web
npm install
npm run dev -- --port 5173
# Linux : ../scripts/start-web.sh ; Windows : ..\scripts\start-web.bat
```
Build `npm run build`. Si API séparée : `VITE_MASALLE_API_URL=http://IP_VM1:8080/api`
+ CORS `MASALLE_CORS_ORIGINS`. Si Vite proxy local, `/api`. 
Login USER + OWNER/ADMIN ; tester web-web + web-desktop, roles, rooms,
booking, accept/refuse, cancel, chat temps réel + non-lus + historique + tiers. 
**Test réellement exécuté** `WEB_TWO_CLIENT_OK`. 

## Démo CORBA

Prérequis séparés JDK1.8 + omniORB + JacORB + `zeep`. Serveur MaSalle. 
```bash
corba/scripts/start-python-server.sh
JAVA8_HOME=... corba/scripts/start-java-client.sh
```
Windows `.bat`. `MASALLE_CORBA_ROOM_ID`, `START/END`. Résultat `checkAvailability`
JSON `available`, `roomName`, `capacity`, `message`; `getServerStatus` `status=UP`. 
Référence testée `MaSalle.ior`, `corbaloc`. 

## Démo JNDI

```bash
docker compose up -d masalle-ldap
export MASALLE_JNDI_LDAP_ENABLED=true
export MASALLE_LDAP_URL=ldap://localhost:389
export MASALLE_LDAP_BIND_DN=cn=admin,dc=masalle,dc=local
export MASALLE_LDAP_PASSWORD=...   # local exemple admin
```
Server publie ; `ldapsearch labeledURI`; client `MASALLE_JNDI_LDAP_ENABLED=true`. 

## Démo TCP

`Test-NetConnection localhost -Port 1108` ou `nc localhost 1108`, `PING`. 
Server logs `[TCP]`. Déconnecter client, `DISCONNECTED`. 

## 3 VM

Suivre `docs/deploiement-multi-machines.md`. **Questions enseignante** : IDL,
ORB, stubs, skeletons, IIOP, JDK1.8 vs Java17 isolation, JNDI vs RMI registry,
JMS async vs RMI sync, topic vs queues, persistence vs transport, commit vs
notification, rôles/autorisations, conflits, multi-clients, SQLite single writer,
firewall, disconnect/reconnect, secure gaps. 
