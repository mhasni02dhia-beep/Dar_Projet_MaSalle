# MaSalle-Server — distribution serveur VM1

## Rôle
Serveur central uniquement. **Module `server`.** Pas de client JavaFX inclus.
Crée et sert la **base SQLite centrale** sur VM1. Les clients (VM2/VM3) ne
touchent jamais la base.

## Prérequis (Ubuntu)
- Java 17+ : `sudo apt-get update && sudo apt-get install -y openjdk-17-jdk`
- Maven 3.9+ : `sudo apt-get install -y maven`
- Docker + Compose : `sudo apt-get install -y docker.io docker-compose-plugin` + `sudo usermod -aG docker $USER`

## Configuration
```bash
cd MaSalle-Server
cp config/server.env.example config/server.env
$EDITOR config/server.env
```
Adapter `MASALLE_SERVER_HOST=IP_VM1`, `MASALLE_RMI_HOST=IP_VM1`,
`JAVA_RMI_SERVER_HOSTNAME=IP_VM1`, `MASALLE_JMS_URL=tcp://IP_VM1:61616`,
`MASALLE_DATA_DIR`. Changer identifiants Artemis en prod.
Voir `GUIDE-DEPLOIEMENT-3-VM.md`.

## Compilation
```bash
mvn -B -ntp clean install -DskipTests
# distribution inclut server uniquement
```

## Lancement (broker + serveur)
```bash
chmod +x scripts/*.sh
./scripts/start-server.sh            # ou ./scripts/start-server.sh config/server.env
```
- Démarre Artemis (Docker, VM1 seul), vérifie 61616, démarre MaSalle.
- `0.0.0.0` écoute ; annonce IP réelle.
- Logs `logs/server.log`. SQLite `${MASALLE_DATA_DIR}/masalle.db`.

## Vérification
```bash
./scripts/check-server.sh
curl -s http://IP_VM1:8080/api/health
curl -s http://IP_VM1:8081/ws/reservation?wsdl | head
```

## Arrêt
```bash
./scripts/stop-server.sh             # conserve donnees + volumes
```

## Ports
8080 REST, 8081 SOAP, **1099 RMI registre, 1100 reservation, 1101 notifications**,
**61616 JMS**, 8161 console Artemis. SQLite local. Voir UFW dans le guide.

## Compte demo (mot de passe hache, changer en prod)
admin `admin@masalle.local`/`Admin123!`, owner `proprietaire@masalle.local`/`Owner123!`, user `utilisateur@masalle.local`/`User123!`.
