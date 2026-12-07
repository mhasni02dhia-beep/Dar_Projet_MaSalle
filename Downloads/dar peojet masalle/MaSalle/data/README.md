# Dossier de données

Ce dossier contient la base SQLite **créée automatiquement** au premier
démarrage du serveur :

```
data/masalle.db
```

## Fonctionnement

- Le serveur crée le fichier s'il n'existe pas.
- Le schéma `rooms` et `bookings` est créé automatiquement.
- Trois salles de démonstration sont insérées au premier démarrage.
- La base est partagée par REST et SOAP.
- Les fichiers `masalle.db-wal` et `masalle.db-shm` peuvent apparaître :
  ils sont normaux en mode WAL.

## Réinitialiser

Arrêter le serveur, puis :

```bat
scripts\06-reset-db.bat
```

ou supprimer manuellement `data/masalle.db`.

## Remarque pour la livraison

Le fichier `masalle.db` n'est pas indispensable dans l'archive : il est recréé
automatiquement. Le laisser permet toutefois de retrouver immédiatement les
données d'une démonstration précédente.
