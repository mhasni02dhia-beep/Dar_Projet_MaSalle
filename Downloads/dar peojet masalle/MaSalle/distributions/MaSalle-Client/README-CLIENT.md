# MaSalle-Client — distribution cliente VM2 / VM3

## Rôle
Client **JavaFX uniquement**. **Pas de module `server`, pas de base SQLite, pas
de DAO serveur, pas d'ActiveMQ embarqué.** Utilise les services distants de VM1
(REST/SOAP/RMI/JMS). Conserve **tout** l'existant (auth, rôles, salles,
réservations, chat, notifications, dashboards USER/OWNER/ADMIN).

## Prérequis (Ubuntu)
- Java 17+ (`openjdk-17-jdk`)
- Maven 3.9+
- **Pas de Docker nécessaire.**

## Configuration (pointer vers VM1)
```bash
cd MaSalle-Client
cp config/client-vm2.env.example config/client.env   # ou client-vm3...
$EDITOR config/client.env
```
IP VM1 `MASALLE_SERVER_HOST=IP_VM1`, `MASALLE_REST_URL`, `MASALLE_SOAP_URL`,
`MASALLE_RMI_HOST`, `MASALLE_JMS_URL=tcp://IP_VM1:61616`. **Pas localhost.**
Callbacks RMI : `MASALLE_CLIENT_HOST=IP_VMn`, `MASALLE_RMI_CALLBACK_PORT=1102`
(distinct si 2 clients/machine). Voir `GUIDE-DEPLOIEMENT-3-VM.md`.

## Compilation (sans le module server)
```bash
mvn -B -ntp clean compile        # compile sans serveur
# dépendance de TEST masalle-server conservée pour 'mvn test', pas pour javafx:run
```
Il faut `masalle-common` + `masalle-parent` (inclus). 

## Lancement
```bash
chmod +x scripts/*.sh
./scripts/start-client.sh        # ou ./scripts/start-client.sh config/client.env
```
Test connexion : `./scripts/check-connection.sh`. 

## Vérifier
Pills **REST/SOAP/RMI/JMS** ; erreurs de connexion claires, non bloquantes.
Pas de serveur ni base locale sur VM2/VM3.
