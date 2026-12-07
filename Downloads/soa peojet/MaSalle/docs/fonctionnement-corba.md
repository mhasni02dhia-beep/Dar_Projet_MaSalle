# Fonctionnement CORBA — Java-Python réel (MaSalle)

## Objectif

Le module `corba/` ajoute une interface CORBA isolée, **interopérable Java-Python**,
sans modifier les services REST/SOAP/RMI/JMS existants. Le serveur principal
MaSalle reste le backend métier ; le serveur CORBA Python expose un squelette
`MaSalleCORBA.RoomService` qui appelle les vraies APIs MaSalle.

```text
Client Java 8
    → Stub CORBA `MaSalleCORBA.RoomService`
    → ORB JacORB (IIOP)
    → ORB omniORB (IIOP)
    → Skeleton Python `RoomServicePOA`
    → API SOAP MaSalle `checkRoomAvailability`
    → `BookingService` + SQLite + règles métier
    → Résultat CORBA (string JSON)
    → Client Java
```

`getServerStatus` appelle réellement `GET /api/health`.

## Contrat IDL

Fichier : `corba/idl/MaSalle.idl`.

```idl
module MaSalleCORBA {
    interface RoomService {
        string checkAvailability(
            in long roomId,
            in string startDate,
            in string endDate
        );

        string getServerStatus();
    };
};
```

- CORBA `long` = entier 32 bits ; le `roomId` MaSalle doit rester dans cette plage.
- `checkAvailability` renvoie une chaîne. Elle contient du JSON réel :
  `available`, `roomId`, `roomName`, `capacity`, `message`, `startDate`, `endDate`.
- `startDate` / `endDate` acceptent `YYYY-MM-DD`, `YYYY-MM-DDTHH:mm`, ou
  `YYYY-MM-DDTHH:mm:ss`. Une date seule est convertie en `T00:00:00` pour le
  début et `T23:59:59` pour la fin. Une heure explicite est transmise telle quelle.
- En cas d'erreur, `available=false`, `error`/`detail` expliquent la panne ;
  **aucune disponibilité fictive n'est renvoyée**.
- `checkAvailability` applique les règles MaSalle via SOAP
  `checkRoomAvailability` (calendrier, conflits, capacité, autorisations,
  statuts métier du service appelé).

## Séparation Java / Python

- `corba/java-client/` : **module isolé JDK 1.8**. N'importe pas `server` ni
  `client`. ORB : **JacORB 3.9** (`org.jacorb`). Sources générées `MaSalleCORBA.*`.
- `corba/python-server/` : serveur **omniORB** (ORB compatible IIOP). Sources
  générées `MaSalleCORBA`, `MaSalleCORBA__POA`, `MaSalle_idl`.
- `corba/scripts/` : génération + lancement Windows `.bat` / Linux `.sh`.

Le projet principal reste **Java 17**. Ce module CORBA ne change pas son
`maven.compiler.release=17` et n'ajoute aucune dépendance CORBA au serveur
central ni au client JavaFX. Il est volontairement **hors reactor** (dossier
`corba/`, pas un `<module>` Maven Java 17).

## OmniORB + JacORB

### OmniORB Python

Installer omniORB + omniORBpy compatibles. Sous Windows, une distribution
`omniORB-4.3.4-x64-vc16-py313` contient `bin\x86_win32\omniidl.exe`,
`lib\python`, `lib\x86_win32`. Une venv Python avec `zeep` est nécessaire.

Variables :
```bash
export OMNIORB_HOME=/chemin/omniORB
export MASALLE_PYTHON=/chemin/venv/bin/python   # contient zeep
export MASALLE_SOAP_URL=http://IP_VM1:8081/ws/reservation
export MASALLE_REST_URL=http://IP_VM1:8080/api
export MASALLE_CORBA_PORT=2809
export MASALLE_CORBA_IOR_FILE=$PWD/MaSalle.ior
```

Windows :
```bat
set OMNIORB_HOME=C:\omniORB
set MASALLE_PYTHON=C:\venv\Scripts\python.exe
set MASALLE_SOAP_URL=http://IP_VM1:8081/ws/reservation
set MASALLE_REST_URL=http://IP_VM1:8080/api
```

### JacORB Java 8

Installer JDK 1.8 (`JAVA8_HOME`) et JacORB 3.9. Un Maven compatible JDK8
est nécessaire pour le script `start-java-client`. Un test réel des sources
générées + client a aussi été exécuté directement avec `javac` / `java` JDK8
et les JAR JacORB.

Propriétés ORB obligatoires pour JacORB (les scripts les ajoutent) :
```text
-Dorg.omg.CORBA.ORBClass=org.jacorb.orb.ORB
-Dorg.omg.CORBA.ORBSingletonClass=org.jacorb.orb.ORBSingleton
```

### Régénérer les stubs

```bash
corba/scripts/generate-stubs.sh     # variables JACORB_* + OMNIORB_HOME
# Windows
corba\scripts\generate-stubs.bat
```
Sources déjà générées committées pour exécution directe.

## Lancer

1. **Serveur central MaSalle** : REST 8080 + SOAP 8081 (+ RMI/JMS selon besoin).
2. **Serveur CORBA Python** :
```bash
corba/scripts/start-python-server.sh
# Windows : corba\scripts\start-python-server.bat
```
3. **Client CORBA Java 8** :
```bash
export JAVA8_HOME=...
export MASALLE_CORBA_IOR_FILE=$PWD/MaSalle.ior   # écrit par le serveur Python
corba/scripts/start-java-client.sh
# Windows : corba\scripts\start-java-client.bat
```

Variables client :
```text
MASALLE_CORBA_ROOM_ID=1
MASALLE_CORBA_START_DATE=2030-05-03T09:00:00
MASALLE_CORBA_END_DATE=2030-05-03T10:00:00
MASALLE_CORBA_IOR_FILE=<fichier IOR>
MASALLE_CORBA_URL=<IOR:... ou corbaloc::IP_VM1:2809/... ou référence JNDI>
```

### Adresse objet

- Une référence complète **IOR** est toujours utilisable ; le serveur Python
  écrit `MaSalle.ior`. C'est le mode testé.
- Le serveur active un POA enfant `MaSallePoa`, `USER_ID`, `PERSISTENT`, object id
  `RoomService`. Sous omniORB la clé d'objet réelle n'est pas `RoomService`
  simple. Une référence `corbaloc` testée est :
```text
corbaloc::localhost:2809/%FFMaSallePoa%00RoomService
```
Pour une démonstration simple entre machines, préférer transporter `MaSalle.ior`
ou publier la référence IOR complète dans JNDI LDAP. Remplacer `localhost` par
`IP_VM1`. Un `corbaloc::IP_VM1:2809/RoomService` n'est pas la clé interne
omniORB de ce squelette.

## JNDI LDAP

Si `MASALLE_JNDI_LDAP_ENABLED=true`, le serveur MaSalle peut publier une entrée
`labeledURI` `CORBA`. Actuellement la publication serveur MaSalle pose une
adresse `corbaloc` conventionnelle si aucune référence CORBA n'est fournie ;
pour l'appel réel testé, utiliser `MASALLE_CORBA_IOR_FILE` ou
`MASALLE_CORBA_URL` pointant vers la référence reellement publiée par le serveur
CORBA. Le client CORBA Java lit `masalle.corba.url`, qui peut être alimenté par
JNDI, en priorité après `MASALLE_CORBA_IOR_FILE`.

## Test réellement exécuté

Environnement : **JDK Temurin 1.8.0_514**, **JacORB 3.9**, **omniORB 4.3.4**,
**omniORBpy 4.3.4**, **zeep**, **MaSalle SOAP** avec SQLite + une salle réelle.

Le test a vérifié :
```text
checkAvailability(1, "2031-05-03T09:00:00", "2031-05-03T10:00:00")
→ available=true
→ roomName="Amphi A"
→ capacity=120
→ message="La salle Amphi A est disponible sur ce creneau."
→ source="MaSalle SOAP checkRoomAvailability"

getServerStatus()
→ status="UP"
→ database="SQLite OK - masalle.db"
→ source="http://localhost:8080/api/health"
```

Chaîne exécutée : **Client Java → Stub JacORB → ORB → Skeleton Python →
Service Python → API MaSalle → Résultat CORBA → Client Java**. Les appels ont
été testés avec **IOR** et **`corbaloc`**.

## Erreurs possibles

- `CORBA.ORB` classes manquantes Java 8 → ajouter JacORB + propriétés ORB.
- `CORBA.COMM_FAILURE` → vérifier `MASALLE_CORBA_PORT`, `giop:tcp::2809`,
  pare-feu, `IP_VM1`, broker non requis pour CORBA.
- `CORBA.OBJECT_NOT_EXIST` → mauvaise référence objet ; utiliser `MaSalle.ior`
  réécrit par ce serveur ou la référence `corbaloc` testée ; vérifier que le
  serveur Python tourne.
- `CORBA.TRANSIENT` / timeout → serveur arrêté ou réseau.
- `Modules CORBA Python non generes` → lancer `omniidl -bpython corba/idl/MaSalle.idl`.
- `SOAP checkRoomAvailability` erreur → serveur MaSalle + WSDL
  `http://IP_VM1:8081/ws/reservation?wsdl`, UFW 8081, `MASALLE_SOAP_URL`.
- `available=false` réel → conflit, capacité, calendrier, rôle, validation ou
  backend indisponible ; lire `message`, `error`, `detail`.

**Ports** : CORBA IIOP `2809`, backend REST `8080`, SOAP `8081`. **Sécurité** :
ne pas exposer 2809 publiquement ; restreindre UFW aux clients VM ; ne pas
mettre de secrets dans IDL ni Git.
