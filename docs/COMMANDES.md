# Commandes (administrateurs, niveau 2)

| Commande `/pvpmod ...` | Rôle |
|---|---|
| `help`, `status`, `version`, `reload`, `confirm` | Général ; `confirm` valide une action destructive |
| `hearts get/set/add/remove <joueur> [n]` | Cœurs |
| `fragments give/take/set <joueur> <n>`, `info/pending/deliver <joueur>` | Fragments |
| `combat info/clear <joueur>`, `tag <joueur> <s>`, `duration <s>` | Marquage |
| `spawn pos1/pos2/point/info/enable/disable/reset` | Spawn |
| `forge set/remove/info/status/cancel [joueur]`, `start/finish <joueur>` | Forge (viser le bloc pour `set`) |
| `arena center/radius <n>/dimension <monde>/info/open/close/status/restore` | Arène |
| `arena schedule add/remove <JOUR> <HH:MM>`, `schedule list` | Horaires (jour en anglais) |
| `arena ores add/remove <bloc>`, `ores list` | Minerais |
| `team create <nom> <couleur> [pseudos...]` | Équipe de 0 à N joueurs |
| `team add <equipe> <pseudos...>`, `remove <equipe> <joueur>`, `move <joueur> <equipe>` | Membres |
| `team rename/color/info/delete <equipe>`, `team list` | Gestion (puissance et score dans `info`) |
| `player/survival/effective/resetkills <joueur>`, `set <joueur> <valeur>` | Primes |
| `points <equipe>`, `addpoints/removepoints <equipe> <n>`, `resetpoints` | Scores |
| `round info/history`, `settarget <n>`, `finish <equipe>` | Manches |
| `multiplier <equipe>`, `multiplier set <equipe> <n>`, `multiplier reset <equipe>` | Pénalité |
| `display here` | Placer le tableau |
| `season info/history/archive [n]/leaderboard/extend <jours>` | Saisons |
| `season prepare-reset` puis `season reset confirm` | Fin de saison |
