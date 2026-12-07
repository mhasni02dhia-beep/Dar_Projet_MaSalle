# MaSalle + Docker (téléchargement rapide, reproductible)

## Aucun module `common`

Les images contiennent `server` **ou** `client`, **pas `common`**, pas `masalle-parent`, pas `masalle-common`. Contrats `com.masalle.*` intégrés dans chaque image.

## Télécharger et charger (sans rebuild, sans Maven/JDK sur la cible)

Artefacts générés : `MaSalle-Server.tar`, `MaSalle-Client.tar`, `MaSalle-Server.zip`, `MaSalle-Client.zip`, `docker-compose.server.yml`.

```bash
docker load -i MaSalle-Server.tar     # image masalle-server:latest
docker load -i MaSalle-Client.tar     # image masalle-client:latest
```

## Produire les TAR (sur une machine avec Docker + sources)
```bash
scripts/docker-build-and-save.sh      # docker build + docker save
```

## VM1 serveur + broker
```bash
docker load -i MaSalle-Server.tar
docker run -d --name artemis -p 61616:61616 -p 8161:8161 \
  -e ARTEMIS_USER=artemis -e ARTEMIS_PASSWORD=artemis apache/activemq-artemis:latest
docker run -d --name masalle-server \
  -p 8080:8080 -p 8081:8081 -p 1099:1099 -p 1100:1100 -p 1101:1101 \
  -v masalle-data:/app/data \
  -e MASALLE_BIND_HOST=0.0.0.0 \
  -e MASALLE_SERVER_HOST=IP_VM1 -e MASALLE_RMI_HOST=IP_VM1 \
  -e JAVA_TOOL_OPTIONS=-Djava.rmi.server.hostname=IP_VM1 \
  -e MASALLE_JMS_URL=tcp://IP_VM1:61616 -e MASALLE_JMS_USER=artemis -e MASALLE_JMS_PASSWORD=artemis \
  -e MASALLE_DATA_DIR=/app/data \
  masalle-server:latest
```
Ou `docker compose -f docker-compose.server.yml up`. Ports UFW voir `GUIDE-DEPLOIEMENT-3-VM.md`. SQLite **uniquement VM1**. 

## VM2 / VM3 clients (aucun serveur, aucune base, aucun broker)
```bash
docker load -i MaSalle-Client.tar
docker run -d --name masalle-client-vm2 \
  -p 1102:1102 \
  -e MASALLE_SERVER_HOST=IP_VM1 -e MASALLE_REST_URL=http://IP_VM1:8080/api \
  -e MASALLE_SOAP_URL=http://IP_VM1:8081/ws/reservation \
  -e MASALLE_RMI_HOST=IP_VM1 -e MASALLE_RMI_PORT=1099 \
  -e MASALLE_JMS_URL=tcp://IP_VM1:61616 -e MASALLE_JMS_USER=artemis -e MASALLE_JMS_PASSWORD=artemis \
  -e MASALLE_CLIENT_HOST=IP_VMn -e MASALLE_RMI_CALLBACK_PORT=1102 \
  -e JAVA_TOOL_OPTIONS=-Djava.rmi.server.hostname=IP_VMn \
  masalle-client:latest
```

## JavaFX dans un conteneur (important)
JavaFX est conservé (pas remplacé par console), mais une GUI **ne s'affiche pas sans affichage**. Sur Linux : monter X11 + `DISPLAY`, ou utiliser un serveur X. Le conteneur **client** ne contient pas le serveur ni SQLite. Pour démarrer un client GUI, préférer l'image + `-e DISPLAY`. **Le serveur conteneurisé n'a pas besoin d'affichage.** 

## `docker-compose` 
`docker-compose.yml` (racine, Artemis), `docker/docker-compose.server.yml`. 

## Non vérifié ici
Le `docker save` produit les TAR ; le build a réussi. **`docker compose` / GUI X11 multi-VM et UFW restent à valider sur tes 3 VM.** Aucun test multi-VM prétendu. 
