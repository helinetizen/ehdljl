# Configuration : `config/pvpmod/`

Fichiers créés au premier démarrage. Après une modification à la main : `/pvpmod reload`.
Un fichier invalide au démarrage arrête le serveur avec un message, sans toucher aux données.


## general.json

| Réglage | Par défaut |
|---|---|
| `timezone` | `"Europe/Paris"` |
| `admin_permission_level` | `2` |

## hearts.json

| Réglage | Par défaut |
|---|---|
| `initial` | `10` |
| `minimum` | `10` |
| `maximum` | `15` |
| `health_per_heart` | `2.0` |
| `pvp_death_reset` | `10` |

## fragments.json

| Réglage | Par défaut |
|---|---|
| `fire_resistant` | `true` |
| `never_despawn` | `true` |
| `block_ender_chest_storage` | `true` |
| `block_shulker_storage` | `true` |
| `fragments_per_group` | `3` |
| `round_win_reward_per_member` | `1` |

## combat.json

| Réglage | Par défaut |
|---|---|
| `combat_tag_seconds` | `30` |
| `disconnect_during_combat_counts_as_pvp` | `true` |
| `environmental_death_during_combat_counts_as_pvp` | `true` |
| `post_death_protection` | `false` |
| `blocked_commands` | `["tp","teleport","spawn","home","back","warp","rtp","tpa","tpaccept","spreadplayers"]` |
| `block_ender_pearl_and_chorus` | `false` |
| `admins_bypass_combat_restrictions` | `true` |

## spawn.json

| Réglage | Par défaut |
|---|---|
| `enabled` | `true` |
| `protection_enabled` | `true` |
| `configured` | `false` |
| `dimension` | `"minecraft:overworld"` |
| `min_x` | `0` |
| `min_y` | `0` |
| `min_z` | `0` |
| `max_x` | `0` |
| `max_y` | `0` |
| `max_z` | `0` |
| `disable_pvp` | `true` |
| `disable_block_break` | `true` |
| `disable_block_place` | `true` |
| `disable_protected_interactions` | `true` |
| `creative_admin_bypass` | `true` |

## teams.json

| Réglage | Par défaut |
|---|---|
| `include_offline_members` | `true` |
| `friendly_fire` | `false` |

## primes.json

| Réglage | Par défaut |
|---|---|
| `heart_weight` | `1` |
| `kill_weight` | `3` |
| `survival_interval_hours` | `24` |
| `survival_points_per_interval` | `1` |
| `survival_bonus_max` | `3` |
| `count_online_survival_only` | `true` |
| `reset_kills_on_death` | `true` |
| `reset_survival_on_death` | `true` |
| `repeat_victim_cooldown_seconds` | `3600` |
| `minimum_points` | `1` |
| `solo_players_are_targets` | `true` |

## rounds.json

| Réglage | Par défaut |
|---|---|
| `target_points` | `300` |
| `reward_commands` | `[]` |
| `winner_penalty_enabled` | `true` |
| `winner_multiplier` | `1.30` |
| `winner_penalty_rounds` | `1` |
| `allow_stacking` | `false` |

## forge.json

| Réglage | Par défaut |
|---|---|
| `enabled` | `true` |
| `configured` | `false` |
| `dimension` | `"minecraft:overworld"` |
| `x` | `0` |
| `y` | `0` |
| `z` | `0` |
| `duration_seconds` | `180` |
| `minimum_online_players_at_start` | `3` |
| `maximum_player_distance` | `15` |
| `fragments_required` | `1` |
| `diamond_blocks_required` | `4` |
| `netherite_ingots_required` | `1` |

## arena.json

| Réglage | Par défaut |
|---|---|
| `enabled` | `true` |
| `configured` | `false` |
| `dimension` | `"minecraft:overworld"` |
| `center_x` | `0` |
| `center_y` | `0` |
| `center_z` | `0` |
| `radius` | `45` |
| `duration_minutes` | `30` |
| `minimum_events_per_week` | `1` |
| `maximum_events_per_week` | `2` |
| `announce_hours_before` | `24` |
| `close_after_server_restart` | `true` |
| `schedule` | `["FRIDAY 20:00","SATURDAY 20:00"]` |
| `allowed_ores` | `[]` |

## season.json

| Réglage | Par défaut |
|---|---|
| `enabled` | `true` |
| `duration_days` | `42` |
| `allow_extension` | `true` |
| `reset_world` | `true` |
| `reset_player_hearts` | `true` |
| `reset_teams` | `true` |
| `reset_seasonal_primes` | `true` |
| `reset_kill_series` | `true` |
| `reset_survival_statistics` | `true` |
| `reset_temporary_scores` | `true` |
| `reset_temporary_multipliers` | `true` |
| `create_backup_before_reset` | `true` |
| `reset_commands` | `[]` |
| `winner_commands` | `[]` |

## display.json

| Réglage | Par défaut |
|---|---|
| `enabled` | `true` |
| `show_offline_players` | `true` |
| `sort_by_prime` | `true` |
| `scale` | `1.0` |
