# Installation

## Fabriquer le .jar
Deux Java différents :
- **JDK 25 pour compiler** (exigé par Fabric Loom 1.20.2) ;
- **Java 21 pour le serveur** (le mod est compilé pour Java 21).

Sur PC : `gradlew.bat build` (Windows) ou `sh gradlew build` (Linux/Mac), avec Internet.
Sans rien installer : envoyer le dossier sur GitHub, onglet Actions, télécharger « pvpmod ».

Résultat : `build/libs/pvpmod-3.0.0.jar`.

## Serveur
1. Installer un serveur Fabric 1.21.1 avec Loader 0.20.1.
2. Mettre dans `mods/` : `pvpmod-3.0.0.jar` et Fabric API `0.116.19+1.21.1`.
3. Démarrer. Les clients vanilla 1.21.1 peuvent se connecter.

## Passer de NeoForge à Fabric
1. Serveur arrêté, **copier tout le dossier du serveur** (le monde surtout).
2. Garder `pvpmod/`, `config/pvpmod-common.toml` et le monde au même endroit. Retirer les .jar NeoForge.
3. Démarrer avec Fabric. Lire `pvpmod/rapport-migration.txt`.

Ce qui est repris :
- `pvpmod/data.json` : équipes, primes, délais, manches, fabrication, arène, saisons. Une copie est faite dans `pvpmod/backups/`.
- `<monde>/primes.json` (toute première version), si `data.json` n'existe pas.
- L'ancien fichier `.toml` : converti en `config/pvpmod/*.json` ; les réglages non repris sont listés dans le rapport.
- Inventaires, fragments, cœurs et tableaux : données vanilla du monde.

Les anciens fichiers de configuration ne sont pas supprimés.

## Différences avec NeoForge
- Configuration en JSON au lieu de TOML.
- Données gardées dans `pvpmod/data.json` (hors du monde) pour que les archives survivent au remplacement du monde. Elles sont écrites à chaque sauvegarde du monde.
- Les conteneurs de mods sont détectés par leurs composants vanilla et `custom_data` (Fabric n'a pas d'interface commune pour le contenu d'un objet).

## Mixins (dans `src/main/java/pvpmod/mixin`)
Chacun est documenté dans son fichier : inventaires (Slot, Crafter), pose de blocs, commandes, perles, chorus, cultures, explosions, pistons, effets, protection de réapparition.
Si une injection échoue, le serveur refuse de démarrer au lieu de perdre une protection sans le dire.
