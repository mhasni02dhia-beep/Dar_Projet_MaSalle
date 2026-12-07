# Architecture distribuée

## Déploiement

```text
VM1 192.168.31.195 : MaSalle-Server + SQLite + Artemis + LDAP(optionnel) + CORBA(optionnel)
VM2 192.168.31.119 : MaSalle-Client JavaFX (+ Web si implémenté/déployé)
VM3 (optionnel)    : second client ; aucun serveur ni SQLite local
```
**Un seul serveur** ; N clients ; SQLite = single writer central, non cluster ;
pas de serveur/base/broker local sur VM2/VM3. Adresses IP, non `localhost`, pour
inter-VM. Bind serveur `0.0.0.0`. `java.rmi.server.hostname=IP_VM1`.
Réseau bridged/privé commun ; ping.

**UFW minimal** (adapter réseau réel) : 8080 REST, 8081 SOAP, 1099,1100,1101
RMI, 1102 + `1102-1111` callbacks selon `MASALLE_RMI_CALLBACK_PORT`, 1108 TCP,
61616 JMS, LDAP 389 si JNDI, 2809 CORBA si module, source `192.168.31.0/24`.
VM2/VM3 n'ont pas besoin d'être joints entre eux pour chat/reservation ; chat
passe par Artemis VM1. Sur VM2/VM3 UFW autoriser callback depuis VM1.

**Config** : `MASALLE_REST_URL`, `MASALLE_SOAP_URL`, `MASALLE_RMI_HOST`,
`MASALLE_RMI_PORT`, `MASALLE_RMI_CALLBACK_PORT`, `MASALLE_CLIENT_HOST`,
`MASALLE_JMS_URL`, `MASALLE_JMS_USER`, `MASALLE_JMS_PASSWORD`,
`MASALLE_SERVER_HOST`, `MASALLE_BIND_HOST`, `MASALLE_DATA_DIR`,
`MASALLE_TCP_PRESENCE_HOST/PORT`, `MASALLE_JNDI_LDAP_ENABLED`,
`MASALLE_LDAP_URL`, `MASALLE_CORBA_URL`. `-Djava.rmi.server.hostname` ou
`JAVA_TOOL_OPTIONS`. **Ne pas propager `-D` via Maven `exec:exec` si forké ;
préférer env `MASALLE_*` / `JAVA_TOOL_OPTIONS`.**

**RMI callbacks** : client 1102, 2e client même machine auto bascule
1103,1104..., 10 ports max avant erreur. `java.rmi.server.hostname=IP_VMn`.
**JMS reconnexion** : `JmsNotificationSubscriber`, `ChatMessageSubscriber`
reconnexion auto 5 s ; JMS best-effort async + historique SQLite. **JMS after
COMMIT** ; panne broker ne perd pas SQLite. **RMI panne** : persistance SQLite
non annulée par panne notifications. 

**CORBA** : serveur Python séparé sur 2809 ; MaSalle SOAP/REST backend ; module
Java 8 isolé. **JNDI** : annuaire LDAP, pas registre RMI. 

**Sécurité** : PBKDF2 ; Bearer ; rôles + contrôles serveur + participants chat ;
services exposés minimaux ; secrets hors Git ; dev `artemis/artemis`, comptes
demo à changer. TLS/HTTPS + JMS/RMI/LDAP/CORBA secure profiles **non implémentés**
dans ce checkpoint ; voir `securite.md`.
