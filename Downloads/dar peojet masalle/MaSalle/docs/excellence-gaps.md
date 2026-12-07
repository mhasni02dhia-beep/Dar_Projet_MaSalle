# Bilan honnête — fonctionnalités terminées / lacunes Excellence

Ce checkpoint **ajoute** sans supprimer : REST/SOAP/RMI/JMS, SQLite, auth/rôles,
booking règles, chat, notifications, persistence, distributions restaurées +
améliorées. Il **ne prétend pas** tout le document exhaustif. 

## Phases implémentées et testées localement

1. **TCP presence + heartbeat** serveur + client JavaFX + tests + doc. Port 1108.
2. **JNDI LDAP réel** module `masalle-jndi`, publication + discovery + tests
   OpenLDAP + Docker `masalle-ldap`. 
3. **CORBA Java-Python réel** IDL `MaSalleCORBA.RoomService`,
   `checkAvailability`, `getServerStatus`, stubs Java8 + skeletons omniORB,
   serveur Python SOAP/REST MaSalle, JacORB client, scripts `.sh/.bat`, doc. 
   **Test réellement exécuté JDK1.8 + omniORB + JacORB** : output
   `available=true`, `roomName=Amphi A`, `capacity=120`, `status=UP`, résultat
   retourné au client Java ; IOR + `corbaloc`. 
4. **RMI callback robuste** auto `1102→1103→...` + `RmiServerSafetyTest`. 
5. **RMI registry safety** preflight + no steal/unbind + shutdown only owned. 
6. **ChatView selection** conservée par id + async stale guard + erreurs +
   envoi confirmé + test `CHAT_UI_OK`. 
7. **JMS lifecycle** publisher chat fermé + async/shared config + tests. 
8. **JMS presence address JNDI** + CORBA address JNDI. 
9. **Distribution** JNDI injecté server/client ; no `common`, `masalle-common`,
   `masalle-parent`, server in client ; test exclusion. 
10. **Docker** LDAP + docs ; Docker Artemis + **masalle-server** + **masalle-web**
    reverse proxy + optional LDAP ; scripts web Linux/Windows + Docker ; CORBA
    kit séparé. 
11. **IP guide** `192.168.31.195`, `192.168.31.119`, VM3 `192.168.31.120`. 
12. **Docs** architecture, RMI, JMS, CORBA, JNDI, socket, sécurité,
    multi-VM, scenarios, demo. 

13. **Application Web React + TypeScript + Vite** (`web/`) + CORS serveur +
    Playwright Web-Web + build + socle pages communes/USER/OWNER/ADMIN + chat +
    notifications + calendar + profile/settings + real API + responsive + theme. 

## Ce qui reste incomplet (ne pas revendiquer)

### Web moderne — application React séparée, socle complet, reste à compléter
Module **`web/` React + TypeScript + Vite** indépendant de JavaFX, API REST
centrale, Bearer, rôles, responsive, thème clair/sombre. Pages : connexion,
inscription, dashboard USER/OWNER/ADMIN, salles + recherche/filtres, détails +
réservation, mes réservations + annulation, calendrier agenda, chat privé
historique + non-lus + temps réel par JMS + rafraîchissement + envoi/réponse,
notifications persistées + lu + tout lire, profil lecture, paramètres, owner
rooms + add/toggle/delete + requests accept/refuse + bookings + calendar,
admin users/roles/status/delete + rooms + bookings + stats + audit + settings,
notifications. 

**Tests web réellement exécutés** : `npm run build`, serveur Vite + MaSalle,
CORS `OPTIONS` + `Access-Control-*`, **Playwright Web-Web 2 clients** :
`WEB_TWO_CLIENT_OK realTime=true reply=true history=true privacy=true`. 
Prior Desktop-Desktop + shared JMS/SQLite tested. **Web-Desktop cross test pas
rejoué explicitement dans ce checkpoint** ; protocole serveur commun. 

**Non implémenté web** : **Tailwind CSS** (CSS custom + responsive + dark ;
pas shadcn/ui), **Recharts** (cartes/statistiques réelles mais pas graphes),
**FullCalendar** (agenda réel, pas vue calendrier FullCalendar mensuelle), 
**WebSocket/SSE** (JMS serveur + polling web 3 s/5 s ; pas push navigateur
direct), profil modification (lecture + champs serveur ; pas endpoint update),
mot de passe oublié, pagination avancée, i18n, PWA, SSR. 

**Serveur CORS** ajouté `CorsFilter` (`MASALLE_CORS_ORIGINS`, défaut `*`, Bearer
non-cookie) ; **production : restreindre origines + TLS reverse proxy**. 
`WebStaticHandler` historique + nouvelle app `web/dist` séparée + Docker
`masalle-web` reverse proxy. `scripts/start-web.sh`, `start-web.bat`,
`start-web-docker.sh`, `scripts/build-distributions`. Packaging web **séparé**
`web/`, pas inclus dans `MaSalle-Client`. 

### JavaFX — améliorations précédentes + socle, pas redesign exhaustif
JavaFX reste ; login/register/dashboards/rooms/bookings/chat/notifications
existent. Calendar, profile, settings, recherche/filtres/pagination global,
recherche multicritère avancée, statistiques web JavaFX avancées, reconnexion
JMS restaurée, CSS moderne partiel. **Écran supervision technique** non ajouté
dans ce checkpoint ; les statuts existants REST/SOAP/RMI/JMS + TCP logs et
CORBA/JNDI checks docs. 

### CORBA — réel mais périmètre restreint
Seul `checkAvailability`, `getServerStatus`. Pas bookRoom CORBA, cancel CORBA,
list rooms CORBA, chat CORBA, POA nameservice CosNaming + clé simple `RoomService`
si non prouvé ; test réel utilise IOR + `corbaloc` clé omniORB. **JDK1.8 +
omniORB + JacORB requis** externe ; pas intégré reactor Java17 ; pas testé 3 VM. 

### JNDI LDAP — réel mais déploiement/sécurité restants
Publie REST/SOAP/RMI/CORBA/JMS si config. CORBA full IOR depend du serveur
CORBA démarré avant publication ou `MASALLE_CORBA_URL`. **LDAPS**, ACL,
SASL/Digest-MD5, TLS, schema custom `masalleService`, referral avancé,
reconnexion annuaire auto non testés. 

### Sécurité — partiel
PBKDF2, Bearer, rôles, ownership, chat ACL, booking conflicts + audit partial.
**Pas HTTPS/TLS**, pas `HTTPS/TLS pour le Web`, pas TLS Artemis/RMI/CORBA/LDAP,
pas rate limit, CSRF, CSP, secrets manager, audit immuable. Forgot password non
implémenté. Secrets repo/examples restent **dev**, à changer. 

### Socket TCP — presence seulement
Heartbeat + connexion/déconnexion + statut serveur ; pas commandes métier TCP,
pas auth socket, pas TLS, pas reconnect automatique client avec backoff serveur,
pas JMS duplication. 

### Ops / tests — multi-VM restants
**Multi-machine 3 VM VirtualBox bridged, UFW, CORBA, JNDI, CORBA/JMS/TCP/RMI
cross-VM non exécutés ici.** JavaFX GUI utilisateur final non revendiqué. 

**Docker images testées localement** : `masalle-server`, `masalle-web`, `masalle-artemis`
(broker lancé), `masalle-ldap` ; `docker build` serveur + web `BUILD OK`.
`masalle-web` reverse proxy + nginx. Scripts web. **Docker CORBA** non livré :
Ubuntu 22.04 ne fournit pas `python3-omniorb` ; `Dockerfile` échoué retiré,
module CORBA réellement testé hors Docker avec omniORB Windows + JDK8. 
**Restent à valider** : `scripts/docker-build-and-save.sh`, save/load, LDAPS/TLS.

### Données / packaging
SQLite single-writer ; N clients non illimité ; pas SQLite multi-serveur. 
Distributions restaurées + améliorées, rebuilt ; pas commit/push. 
CORBA module hors reactor packaging Java8 séparé. 
