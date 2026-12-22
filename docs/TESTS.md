# Rapport de tests

## Fait
48 vérifications automatiques (`src/test/java/CoreTest.java`), toutes réussies. Elles couvrent les règles sans Minecraft :
primes, délais, équipes de 0 à 40 membres, déplacement, multiplicateur, fragments, marquage, horaires, saisons,
sauvegarde, configuration JSON, import TOML et lecture des données NeoForge.

## Pas fait (le code n'a pas été compilé contre Minecraft/Fabric)
Cocher au fur et à mesure sur un serveur de test.

- [ ] Compilation avec Loom ; démarrage ; connexion d'un client vanilla
- [ ] Vie max 20 à 30 ; fragments dans le feu, la lave, Ender Chest, shulker, craft
- [ ] Mort directe, indirecte, de chute en combat ; déconnexion en combat ; flèche et trident
- [ ] Commandes de téléportation bloquées en combat ; `/tp` admin autorisé
- [ ] Spawn : casse, pose, seau, TNT, piston, PvP, cultures
- [ ] Forge : lancement, annulations (mort, distance, déconnexion), redémarrage
- [ ] Arène : minage autorisé/refusé, fermeture, téléportation, restauration
- [ ] Équipes et tableau au spawn ; victoire de manche ; récompense hors ligne
- [ ] Saison : préparation, confirmation, remise à zéro
- [ ] Migration depuis une copie du serveur NeoForge
