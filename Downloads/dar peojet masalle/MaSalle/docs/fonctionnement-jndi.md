# Fonctionnement JNDI avec LDAP — MaSalle

## Objectif

MaSalle ajoute un vrai annuaire **JNDI LDAP** pour publier et retrouver les
adresses des services. Ce canal ne remplace ni le registre RMI, ni Artemis, ni
le routage REST/SOAP ; il centralise la **configuration distante**.

- **Serveur** (si `masalle.jndi.ldap.enabled=true` / `MASALLE_JNDI_LDAP_ENABLED=true`) :
  `ServerApp` crée `LdapServiceDirectory`, crée `ou=services`, puis `rebind`
  une entrée service.
- **Clients Desktop** (même condition) : `MaSalleApp` lit l'annuaire au
  démarrage et remplit `masalle.rest.url`, `masalle.soap.url`, `masalle.rmi.*`,
  `masalle.jms.url`, `masalle.corba.url`. Une valeur explicite `-D` ou
  `MASALLE_*` **a priorité** ; JNDI ne remplit que les propriétés absentes.
- Fonctionnement même broker JMS indisponible : la découverte JNDI n'est pas
  sur le chemin métier et n'empêche pas le démarrage si LDAP est indisponible ;
  un message clair est affiché, configuration environnement conservée.

## Entrée LDAP

DN par défaut (configurable) :
```text
cn=MaSalleServices,ou=services,dc=masalle,dc=local
```
Racine `dc=masalle,dc=local`. `ou=services` créé si absent. ObjectClass
`top + organizationalRole + labeledURIObject`. Attributs `cn`, `description`,
multi-value `labeledURI`.

Contenu `labeledURI`, une URL + libellé par valeur :
```text
http://192.168.31.195:8080/api REST
http://192.168.31.195:8081/ws/reservation SOAP
rmi://192.168.31.195:1099/MaSalleReservationService RMI
corbaloc::192.168.31.195:2809/... CORBA   # ou référence IOR complète
tcp://192.168.31.195:61616 JMS
```
Pour CORBA, `readCorbaReference` choisit `MASALLE_CORBA_URL`, puis une référence
IOR `IOR:...` lue depuis `MASALLE_CORBA_IOR_FILE`, puis `corbaloc`. Ne pas
publier une adresse `corbaloc::.../RoomService` si elle n'a pas été testée avec
le serveur CORBA réellement lancé ; `docs/fonctionnement-corba.md` donne la
clé omniORB testée et le mode IOR recommandé.

## Configuration

Propriétés Java `-D` **et** variables d'environnement (`-D` prioritaire) :
```text
masalle.jndi.ldap.enabled  MASALLE_JNDI_LDAP_ENABLED   défaut false
masalle.ldap.url           MASALLE_LDAP_URL             ldap://localhost:389
                           MASALLE_JNDI_URL             alias
masalle.ldap.base.dn       MASALLE_LDAP_BASE_DN         dc=masalle,dc=local
masalle.ldap.bind.dn       MASALLE_LDAP_BIND_DN         cn=admin,<baseDn>
masalle.ldap.password      MASALLE_LDAP_PASSWORD        vide
                           LDAP_ADMIN_PASSWORD          alias
masalle.ldap.service.rdn   MASALLE_LDAP_SERVICE_RDN     cn=MaSalleServices
masalle.ldap.service.ou    MASALLE_LDAP_SERVICE_OU      ou=services
```
Exemple VM1 :
```bash
export MASALLE_JNDI_LDAP_ENABLED=true
export MASALLE_LDAP_URL=ldap://192.168.31.195:389
export MASALLE_LDAP_BASE_DN=dc=masalle,dc=local
export MASALLE_LDAP_BIND_DN=cn=admin,dc=masalle,dc=local
export MASALLE_LDAP_PASSWORD='...'   # secret hors Git
export MASALLE_SERVER_HOST=192.168.31.195
```
Clients VM2/VM3 : mêmes variables `MASALLE_JNDI_LDAP_ENABLED`, `MASALLE_LDAP_*`,
sans démarrer LDAP localement.

## Docker OpenLDAP

`docker-compose.yml` contient `masalle-ldap` (`osixia/openldap:1.5.0`, ports
389/636, `LDAP_DOMAIN=masalle.local`, `LDAP_ORGANISATION=MaSalle`,
`LDAP_ADMIN_PASSWORD`, volumes `ldap-data`, `ldap-config`). Démarrer **un seul
annuaire** :
```bash
LDAP_ADMIN_PASSWORD='...' docker compose up -d masalle-ldap
```
Identifiant admin : `cn=admin,dc=masalle,dc=local`. **Ne pas mettre de secret
réel dans Git.**

Vérification :
```bash
ldapsearch -x -H ldap://localhost -D 'cn=admin,dc=masalle,dc=local' -w '...' \
  -b 'dc=masalle,dc=local' '(cn=MaSalleServices)' labeledURI description
```
Si `ldapsearch` n'est pas installé local, `docker exec masalle-ldap ldapsearch
-x -H ldap://localhost -D 'cn=admin,dc=masalle,dc=local' -w '...' -b
'dc=masalle,dc=local' ...`. Sous Windows local, si le port hôte 389 est occupé
ou réservé, `LDAP_HOST_PORT=1389`, `MASALLE_LDAP_URL=ldap://localhost:1389`.

## Bind, rebind, lookup, erreurs

- `publish()` = `ensureServiceOu` + `rebind`, remplace les `labeledURI` de
  l'entrée sans toucher aux autres services.
- `discover()` = `getAttributes(serviceDn, labeledURI...)`, retourne champs
  absents `null` ; entrée absente = `MaSalleServiceAddresses` vide.
- `checkLdapAvailability()` = connexion + lecture racine, `NameNotFound`
  distingué d'une panne de connexion.
- `checkServiceDiscovery()` = `discover().hasAny()`.
- `unpublish()` retire l'entrée ; `close()` ferme `DirContext`.
- `NamingException`, connexion refusée, invalid credentials, insufficient access,
  invalid objectClass, invalid attribute syntax, `NameNotFound`, timeout,
  `Referral`, adresse IP/port/UFW incorrects : propager diagnostic clair ;
  n'inventer aucune adresse. Application reste utilisable en configuration
  directe si JNDI indisponible.

## Tests réellement exécutés

OpenLDAP Docker `masalle-ldap`, `dc=masalle,dc=local`, admin local. Tests JUnit
conditionnels si LDAP absent :

```bash
mvn -pl jndi test
```
`LdapServiceDirectoryTest`, `MaSalleServiceDiscoveryTest` vérifient : écriture,
5 valeurs, lecture, mapping REST/SOAP/RMI/CORBA/JMS, disponibilité, `rebind`,
entrée absente, `unpublish`, priorité configuration explicite, dérivation
host/port/service RMI.

Test serveur réel : `MASALLE_JNDI_LDAP_ENABLED=true` + MaSalle ; vérifier les
`[JNDI]` puis `ldapsearch` sur `labeledURI`. Publication réellement observée
`REST`, `SOAP`, `RMI`, `CORBA`, `JMS`. **Appels clients multi-machines encore à
rejouer sur VM1/VM2/VM3.**
