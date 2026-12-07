# GUIDE-DEPLOIEMENT-3-VM — MaSalle distribué

## Topologie

```text
VM1 192.168.31.195  serveur + SQLite + Artemis        (MaSalle-Server.zip)
VM2 192.168.31.119  client JavaFX A                   (MaSalle-Client.zip)
VM3 192.168.31.120  client JavaFX B  (optionnel)       (MaSalle-Client.zip)
```
IPs **exemples configurables**. Aucun serveur ni base sur VM2/VM3. **Réseau
bridged / réseau privé commun**, pas NAT isolé. `ping` entre VMs.

## Réseau + UFW (minimal, pas tout ouvert)

**VM1 (serveur) :**
```bash
sudo ufw allow from 192.168.31.0/24 to any port 8080 proto tcp   # REST
sudo ufw allow from 192.168.31.0/24 to any port 8081 proto tcp   # SOAP
sudo ufw allow from 192.168.31.0/24 to any port 1099 proto tcp   # RMI registre
sudo ufw allow from 192.168.31.0/24 to any port 1100 proto tcp   # RMI reservation
sudo ufw allow from 192.168.31.0/24 to any port 1101 proto tcp   # RMI notifications
sudo ufw allow from 192.168.31.0/24 to any port 61616 proto tcp  # JMS Artemis
sudo ufw allow from 192.168.31.0/24 to any port 8161 proto tcp   # console Artemis (optionnel)
sudo ufw enable
```
**Important** : les **objets RMI sont sur ports FIXES 1100/1101** (pas seulement
1099). Sans ouvrir 1100/1101, les callbacks/objets distants échouent. **RMI
callback** : chaque client écoute **1102** ; le serveur doit pouvoir joindre
**VM2:1102** et **VM3:1102**. Sur VM2/VM3 :
```bash
sudo ufw allow from 192.168.31.195 to any port 1102 proto tcp
```
VM2↔VM3 n'ont pas besoin d'être joints (chat passe par le broker VM1).

## Installation Ubuntu (chaque VM)
```bash
sudo apt-get update
sudo apt-get install -y openjdk-17-jdk maven curl
# VM1 uniquement :
sudo apt-get install -y docker.io docker-compose-plugin && sudo usermod -aG docker $USER
java -version && mvn -version
```

## VM1 — serveur
```bash
unzip MaSalle-Server.zip && cd MaSalle-Server
cp config/server.env.example config/server.env
# Les fichiers livrés utilisent déjà VM1=192.168.31.195.
# Si tes IP diffèrent, adapte config/server.env (MASALLE_* + JAVA_RMI_SERVER_HOSTNAME).
mvn -B -ntp clean install -DskipTests
chmod +x scripts/*.sh
./scripts/start-server.sh
# autre shell : ./scripts/check-server.sh
```
URLs : `http://IP_VM1:8080/api`, `http://IP_VM1:8081/ws/reservation?wsdl`,
`rmi://IP_VM1:1099`, JMS `tcp://IP_VM1:61616`. Base `MASALLE_DATA_DIR`.

## VM2 — client A
```bash
unzip MaSalle-Client.zip && cd MaSalle-Client
cp config/client-vm2.env.example config/client.env
# Livré pour VM1=192.168.31.195 et VM2=192.168.31.119 ; adapter si besoin.
mvn -B -ntp clean compile
chmod +x scripts/*.sh
./scripts/check-connection.sh
./scripts/start-client.sh
```

## VM3 — client B
Idem VM2, `config/client-vm3.env.example`, `MASALLE_CLIENT_HOST=IP_VM3`, IP VM1.
`./scripts/start-client.sh`.

## Application Web (nouvelle interface, séparée du JavaFX)
```bash
cd MaSalle-web   # ou web/ dans le monorepo
npm install
VITE_MASALLE_API_URL=http://192.168.31.195:8080/api npm run dev
# production : npm run build + nginx reverse proxy /api -> VM1:8080
```
Scripts `scripts/start-web.sh`, `scripts/start-web.bat`, `start-web-docker.sh`.
Docker compose `masalle-web`, `masalle-server`, `artemis`, `masalle-ldap`.
**CORS** `MASALLE_CORS_ORIGINS` restreint en production. Compte démo. 
CORBA Java-Python séparé `docs/fonctionnement-corba.md`. 

## Comptes de démo (existants, mot de passe haché ; changer en prod)
ADMIN `admin@masalle.local`/`Admin123!`, OWNER `proprietaire@masalle.local`/`Owner123!`, USER `utilisateur@masalle.local`/`User123!`. Sur VM2 connecte-toi en USER, sur VM3 en OWNER (ou inverse).

## Commandes Maven exactes
- VM1 : `mvn -B -ntp clean install -DskipTests` ; `mvn -B -ntp -pl server exec:exec`
- VM2/VM3 : `mvn -B -ntp clean compile` ; `mvn -B -ntp -pl client javafx:run -DskipTests`
- tests (source monorepo) : `mvn -B -ntp clean test`

## Scénario 2 clients
1. VM1 `start-server.sh`. 2. VM2 `start-client.sh` (USER). 3. VM3 `start-client.sh` (OWNER).
4. VM2 demande réservation (REST ou **RMI**) → VM3 reçoit (RMI+JMS+SQLite).
5. VM3 accepte → VM2 reçoit. 6. **Chat** VM2↔VM3 (file privée JMS). 

## Simulation Chat / Réservation / Vérif
- **Réservation** : USER demande, OWNER accepte/refuse, historique.
- **Chat** : section Chat, conversation privée + liée réservation, temps réel, un tiers non reçu.
- **Notifications** : pills + Notifications + SQLite.

## Propagation `-D` sur javafx-maven-plugin
Préférer **`JAVA_TOOL_OPTIONS=-D...`** ou **`MAVEN_OPTS`** (le plugin fork une JVM) ; ou lancer `java -D... -cp`. Les scripts utilisent les variables d'environnement `MASALLE_*`.

## Tests réels (déjà exécutés localement) + reste 3-VM
`mvn clean test` : **100 tests, 0 échec** (79 serveur + 17 client + 4 JNDI ;
RMI/JMS/Chat réels, Artemis local, TCP presence, JNDI LDAP conditionnel,
CORBA test séparé JDK8 réellement exécuté). Le chat a aussi été validé à deux
clients réels
(envoi/réception temps réel, historique, non-lus, confidentialité vis-à-vis
d'un tiers) et l'UI JavaFX testée sur le flux « contacter → rafraîchir → envoyer ».

**Socket TCP presence** : port `1108`, heartbeat + connexion/déconnexion ;
statut disponible côté serveur. **JNDI LDAP optionnel** : `MASALLE_JNDI_LDAP_ENABLED`,
`MASALLE_LDAP_URL`, `MASALLE_LDAP_BASE_DN`, `MASALLE_LDAP_BIND_DN`,
`MASALLE_LDAP_PASSWORD`. **CORBA Java-Python** : module isolé `corba/`
(JDK 1.8 + omniORB + JacORB), test réel `RoomService` Java→Python→MaSalle SOAP.

**Broker local Windows** : si le port `61616` est réservé par Windows
(`netsh int ipv4 show excludedportrange protocol=tcp`), publier Artemis sur
`62000` (`JMS_HOST_PORT=62000`) et lancer serveur + clients avec
`MASALLE_JMS_URL=tcp://localhost:62000`. Sur Ubuntu/VM1, garder `61616`.
Les scripts ci-dessus sont prêts. **La communication inter-VM (pare-feu, mode
réseau, IP, `java.rmi.server.hostname`, ouverture 8080/8081/1099/1100/1101/
1102/1108/2809/61616, LDAP 389, Artemis distant, SOAP sur 0.0.0.0, REST sur
0.0.0.0, callbacks 2 clients) doit être re-validée SUR TES 3 VM** (`ping`,
`curl /api/health`, `check-server.sh`, `check-connection.sh`, console 8161).
**Aucun test multi-VM n'est prétendu réussi ici sans les machines.** Voir
`docs/scenarios-tests.md`.

## Sécurité
Identifiants dev (`artemis/artemis`, comptes demo) **à changer en production** ;
broker pas exposé inutilement ; pas de secret dans le dépôt ; ports minimaux.
