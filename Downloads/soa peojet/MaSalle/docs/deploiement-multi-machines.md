# Déploiement multi-machines — VM VirtualBox bridged

Référence opérationnelle : `GUIDE-DEPLOIEMENT-3-VM.md`. Cette doc synthétise
tests + limites. **Ne pas revendiquer test multi-VM si non exécuté.**

## Machines

```text
VM1 192.168.31.195  Ubuntu + MaSalle-Server + SQLite + Artemis + LDAP(opt) + CORBA(opt)
VM2 192.168.31.119  Ubuntu + MaSalle-Client A + Web (`masalle-web` ou `npm run dev`)
VM3 192.168.31.120  optionnel second client B
```
Adaptez IP si votre réseau bridged diffère. VirtualBox : carte **Bridged Adapter**,
pas NAT isolé ; pas NAT port forwarding pour inter-VM. VM1 serveur unique ; VM2
/VM3 clients. `ping`, `curl http://IP_VM1:8080/api/health`, `ip addr`, `ss -tulpn`,
DNS/IP, `JAVA_HOME`, Java 17 (CORBA JDK8 séparé). 

## Java + livrables

```bash
sudo apt-get update
sudo apt-get install -y openjdk-17-jdk maven curl
java -version && mvn -version
# VM1 uniquement Docker + Compose ; ou Artemis natif.
```
ZIP **MaSalle-Server.zip** VM1, **MaSalle-Client.zip** VM2/VM3. Autonomes sans
`common`, `masalle-common`, `masalle-parent`, serveur dans client. Sources JNDI
injectées. `dist/`, `GUIDE-DEPLOIEMENT-3-VM.md`. Scripts `.sh` + `.bat` serveur
+ client ; `scripts/build-distributions.sh/.ps1`. 

**Rebuild** monorepo `mvn -B -ntp clean test` puis `scripts/build-distributions.sh`
ou `pwsh scripts/build-distributions.ps1`. Standalone test `mvn -DskipTests
clean package`. Scripts `start-server.sh`, `start-client.sh`, `check-connection.sh`,
`check-server.sh`, `stop-server.sh`, `start-server-vm1`, `start-client-vm`. 

## Serveur VM1

```bash
unzip MaSalle-Server.zip && cd MaSalle-Server
cp config/server.env.example config/server.env
mvn -B -ntp clean install -DskipTests
chmod +x scripts/*.sh
./scripts/start-server.sh
```
`config/server.env` :
```bash
MASALLE_SERVER_HOST=192.168.31.195
MASALLE_RMI_HOST=192.168.31.195
MASALLE_BIND_HOST=0.0.0.0
JAVA_RMI_SERVER_HOSTNAME=192.168.31.195
JAVA_TOOL_OPTIONS=-Djava.rmi.server.hostname=192.168.31.195
MASALLE_REST_URL=http://192.168.31.195:8080/api
MASALLE_SOAP_URL=http://192.168.31.195:8081/ws/reservation
MASALLE_REST_PORT=8080
MASALLE_SOAP_PORT=8081
MASALLE_RMI_PORT=1099
MASALLE_RMI_RESERVATION_PORT=1100
MASALLE_RMI_NOTIFICATION_PORT=1101
MASALLE_RMI_CALLBACK_PORT=1102   # client side
MASALLE_TCP_PRESENCE_PORT=1108
MASALLE_JMS_URL=tcp://192.168.31.195:61616
MASALLE_JMS_USER=artemis        # changer
MASALLE_JMS_PASSWORD=...        # hors Git
MASALLE_JMS_ENABLED=true
MASALLE_DATA_DIR=/var/lib/masalle/data
```
**Artemis broker uniquement VM1** `docker compose up -d artemis`, `61616`, `8161`.
Docker `masalle-artemis`. Volume `artemis-data`. Broker credentials changer.

## Clients VM2 / VM3

```bash
unzip MaSalle-Client.zip && cd MaSalle-Client
cp config/client-vm2.env.example config/client.env    # VM3 : client-vm3...
mvn -B -ntp clean compile
chmod +x scripts/*.sh
./scripts/check-connection.sh
./scripts/start-client.sh
```
```bash
MASALLE_SERVER_HOST=192.168.31.195
MASALLE_REST_URL=http://192.168.31.195:8080/api
MASALLE_SOAP_URL=http://192.168.31.195:8081/ws/reservation
MASALLE_RMI_HOST=192.168.31.195
MASALLE_RMI_PORT=1099
MASALLE_JMS_URL=tcp://192.168.31.195:61616
MASALLE_JMS_USER=...
MASALLE_JMS_PASSWORD=...
MASALLE_CLIENT_HOST=192.168.31.119       # VM3 = 192.168.31.120
MASALLE_RMI_CALLBACK_PORT=1102           # distinct si 2 clients/machine
JAVA_RMI_SERVER_HOSTNAME=192.168.31.119  # VM3 = .120
JAVA_TOOL_OPTIONS=-Djava.rmi.server.hostname=192.168.31.119
```
Livré VM2 `192.168.31.195/119`, VM3 `192.168.31.195/120`. 2e client même
machine callback `1103` auto ou `MASALLE_RMI_CALLBACK_PORT=1103`. Ne pas mettre
`localhost` pour client distant. 

## UFW

```bash
sudo ufw allow from 192.168.31.0/24 to any port 8080 proto tcp
sudo ufw allow from 192.168.31.0/24 to any port 8081 proto tcp
sudo ufw allow from 192.168.31.0/24 to any port 1099 proto tcp
sudo ufw allow from 192.168.31.0/24 to any port 1100 proto tcp
sudo ufw allow from 192.168.31.0/24 to any port 1101 proto tcp
sudo ufw allow from 192.168.31.0/24 to any port 1108 proto tcp
sudo ufw allow from 192.168.31.0/24 to any port 61616 proto tcp
sudo ufw allow from 192.168.31.0/24 to any port 8161 proto tcp   # console optionnel
```
Sur VM2/VM3 : `sudo ufw allow from 192.168.31.195 to any port 1102 proto tcp`
(+1103 si 2 clients). Si JNDI `389`, CORBA `2809`, ports ouvrir minimaux. 
**RMI callback ports fixes + auto-bascule + firewall.** 

## Scénario test principal (à exécuter sur VMs)

1. VM1 serveur + Artemis + LDAP/CORBA si activés.
2. VM2 login USER `utilisateur@masalle.local` ; VM3 login OWNER
   `proprietaire@masalle.local` ou ADMIN ; comptes distincts. 
3. VM2 lister salles, recherche, disponibilité. 
4. VM2 créer reservation. 
5. VM3 reçoit notification RMI + JMS + SQLite. 
6. VM3 accepte/refuse avec OWNER. 
7. VM2 reçoit `BOOKING_ACCEPTED/REFUSED`. 
8. VM3 annuler si autorisé. 
9. VM2 envoie chat privé + lié reservation. 
10. VM3 reçoit temps réel + non-lus + historique ; tiers n'a pas contenu. 
11. VM3 déconnexion/reconnexion ; historique SQLite ; reconnexion JMS 5 s. 
12. VM3 TCP presence disconnected/connected. 
13. JNDI `check-connection.sh`, `ldapsearch labeledURI`, client découverte. 
14. CORBA Java 8 `checkAvailability`, `getServerStatus`. 
15. VM2 déconnexion propre + déconnexion réseau. 

**Réservations** : `PENDING/ACCEPTED/REFUSED`, `BOOKING_CREATED/CANCELLED`,
anti-chevauchement, capacité, permissions, historique. **Chat Desktop-Desktop**
+ Web-Web + Web-Desktop : voir `excellence-gaps.md` ; ne revendiquer que les
composants réellement testés. **CORBA test local réel**, pas encore 3 VM. 

## Troubleshooting

`port already in use`, `RMI connect failed`, `CORBA.OBJECT_NOT_EXIST`,
`CORBA.COMM_FAILURE`, `AMQ219007`, `LDAP ConnectException`, `InvalidCredentials`,
`SQLite locked`, `SQLite readonly`, `401`, `403`, JavaFX `process exited -1`
(après fermeture) ; vérifier logs `[RMI]`, `[JMS]`, `[JNDI]`, `[TCP]`, `[STOP]`,
`check-server.sh`, `check-connection.sh`, UFW. Windows local JMS `62000`.
