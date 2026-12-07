# Sécurité MaSalle

## Déjà implémenté (à re-vérifier en production)

- **Authentification** Bearer ; sessions SQLite ; tokens révoqués/logout ; PBKDF2
  hachage mots de passe ; pas de mot de passe en clair.
- **Rôles** `USER`, `OWNER`, `ADMIN`, `OWNER/USER/ADMIN`. Contrôles **côté
  serveur**, pas seulement UI. Admin users/rooms/bookings/settings ; owner own
  rooms/requests ; user own bookings/chat participants. 
- **Chat** permissions serveur ; participants vérifiés ; conversation privée
  2 users ; conversation réservation membres ; tiers refusé ; JMS routage unique
  destinataire ; historique protégé ; pas de secret leak ; contenu non fan-out.
- **Booking** anti-chevauchement ; capacité ; états ; autorisation owner/admin
  accept/refuse ; annulation autorisée ; historique conservé ; `BEGIN IMMEDIATE`
  + transaction + anti-chevauchement ; tests concurrence. 
- **Réseau** preflight ports ; refus 2e serveur ; pas `unbind` externe ; shutdown
  propre ; pas de sockets leaks. 
- **JMS** historique non critique broker ; publisher après commit ; panne broker
  n'efface pas SQLite. 
- **JNDI** aucun secret dans Git ; `MASALLE_LDAP_PASSWORD`, `LDAP_ADMIN_PASSWORD`,
  `MASALLE_JMS_PASSWORD`, `ARTEMIS_PASSWORD` environnement. `LDAP_ADMIN_PASSWORD`
  Docker compose exemple `admin` **dev local**, à changer en production. 
- **CORBA** aucune fausse disponibilité ; erreurs explicites ; pas secrets IDL ;
  UFW restreint ; port 2809 non exposé inutilement. 
- **Validation** entrées DTO ; erreurs `VALIDATION`, `CONFLICT`, `FORBIDDEN`,
  `UNAUTHORIZED`, `NOT_FOUND`, `PERSISTENCE`, `INTERNAL` ; pas de suppression
  tests pour faire passer. 

## Comptes démo

ADMIN `admin@masalle.local` / `Admin123!`
OWNER `proprietaire@masalle.local` / `Owner123!`
USER `utilisateur@masalle.local` / `User123!`
**Changer en production** ; ne pas committer mots de passe réels.

## Limitations honnêtes (ne pas revendiquer)

- **Pas HTTPS/TLS** REST/SOAP ; `HTTPS/TLS pour le Web` non implémenté. VM3
  bridged avec restrictions UFW ; pour production, reverse proxy TLS + certificat
  + `X-Forwarded-*`, cookies/tokens adaptés, WS Secure si websocket, TLS Artemis
  (`tcp://` → `tls://`/`ssl://` selon Artemis + certificats), **RMI/JNDI/CORBA
  sécurisés** (`ssl`, `tls`, SSL/TLS ORB, LDAPS, ACLs annuaire, SASL/Digest-MD5)
  restent à implémenter/tester. 
- **Pas de rate limiting**, CSRF (si cookies, aujourd'hui Bearer), Content
  Security Policy production, audit log complet persistant/immuable. 
- **Mot de passe oublié** non implémenté. 
- **Journal d'audit admin** : notifications + événements sensibles partiels ;
  pas journal immuable complet. 
- Secrets dev Artemis `artemis/artemis`, OpenLDAP `admin`, `MASALLE_*_PASSWORD`
  exemples **non production**. 

**Secrets opérationnels** : hors Git, gestionnaire secrets, rotation, moindre
privilège, firewall, backups chiffrés SQLite + annuaire + broker + certificats.
