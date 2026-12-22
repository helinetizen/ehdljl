package pvpmod.core;

import com.google.gson.*;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.*;
import java.time.ZoneId;
import java.util.*;

/** Lecture, validation et écriture des fichiers JSON de configuration. */
public final class ConfigStore {
    public static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping()
            .setFieldNamingPolicy(FieldNamingPolicy.LOWER_CASE_WITH_UNDERSCORES).create();

    /** Crée les fichiers manquants. Lève IllegalArgumentException avec toutes les erreurs trouvées. */
    public static Config load(Path dir, List<String> warnings) throws IOException {
        Config config = new Config();
        List<String> errors = new ArrayList<>();
        Files.createDirectories(dir);
        for (Field section : Config.class.getFields()) {
            String name = section.getName() + ".json";
            Path file = dir.resolve(name);
            try {
                Object defaults = section.get(config);
                if (!Files.exists(file)) {
                    write(file, GSON.toJsonTree(defaults));
                    continue;
                }
                JsonObject json = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
                Set<String> known = GSON.toJsonTree(defaults).getAsJsonObject().keySet();
                for (var entry : json.entrySet()) {
                    if (!known.contains(entry.getKey())) warnings.add(name + " : réglage inconnu « " + entry.getKey() + " »");
                    if (entry.getValue().isJsonNull()) errors.add(name + " : « " + entry.getKey() + " » est vide (null)");
                }
                section.set(config, GSON.fromJson(json, section.getType()));
            } catch (RuntimeException e) {
                errors.add(name + " : contenu illisible (" + e.getMessage() + ")");
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }
        if (errors.isEmpty()) validate(config, errors);
        if (!errors.isEmpty()) throw new IllegalArgumentException("Configuration invalide :\n - " + String.join("\n - ", errors));
        return config;
    }

    /** Ne réécrit que les réglages cités, pour garder les modifications faites à la main. */
    public static void save(Path dir, Config config, String section, String... keys) throws IOException {
        try {
            Path file = dir.resolve(section + ".json");
            JsonObject current = GSON.toJsonTree(Config.class.getField(section).get(config)).getAsJsonObject();
            JsonObject json = Files.exists(file) ? JsonParser.parseString(Files.readString(file)).getAsJsonObject() : current;
            for (String key : keys) json.add(key, current.get(key));
            write(file, json);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        } catch (RuntimeException e) {
            throw new IOException(section + ".json illisible, rien n'a été écrit", e);
        }
    }

    static void write(Path file, JsonElement json) throws IOException {
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(tmp, GSON.toJson(json));
        Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    private static void check(List<String> errors, boolean ok, String message) {
        if (!ok) errors.add(message);
    }

    static void validate(Config c, List<String> e) {
        try {
            ZoneId.of(c.general.timezone);
        } catch (RuntimeException x) {
            e.add("general.json : timezone inconnu (exemple : Europe/Paris)");
        }
        check(e, c.general.adminPermissionLevel >= 1 && c.general.adminPermissionLevel <= 4, "general.json : admin_permission_level de 1 à 4");
        var h = c.hearts;
        check(e, h.minimum >= 1 && h.minimum <= h.initial && h.initial <= h.maximum && h.maximum <= 100,
                "hearts.json : il faut 1 <= minimum <= initial <= maximum <= 100");
        check(e, h.pvpDeathReset >= h.minimum && h.pvpDeathReset <= h.maximum, "hearts.json : pvp_death_reset hors limites");
        check(e, h.healthPerHeart > 0, "hearts.json : health_per_heart doit être positif");
        check(e, c.fragments.fragmentsPerGroup >= 1, "fragments.json : fragments_per_group >= 1");
        check(e, c.fragments.roundWinRewardPerMember >= 0, "fragments.json : récompense négative");
        check(e, c.combat.combatTagSeconds >= 1, "combat.json : combat_tag_seconds >= 1");
        var s = c.spawn;
        check(e, s.minX <= s.maxX && s.minY <= s.maxY && s.minZ <= s.maxZ, "spawn.json : min supérieur à max");
        var p = c.primes;
        check(e, p.heartWeight >= 0 && p.killWeight >= 0 && p.survivalPointsPerInterval >= 0 && p.survivalBonusMax >= 0
                && p.minimumPoints >= 0 && p.repeatVictimCooldownSeconds >= 0, "primes.json : valeur négative");
        check(e, p.survivalIntervalHours > 0, "primes.json : survival_interval_hours doit être positif");
        var r = c.rounds;
        check(e, r.targetPoints >= 1, "rounds.json : target_points >= 1");
        check(e, r.winnerMultiplier >= 1 && r.winnerPenaltyRounds >= 1, "rounds.json : multiplicateur ou durée inférieurs à 1");
        var f = c.forge;
        check(e, f.durationSeconds >= 1 && f.maximumPlayerDistance >= 1 && f.minimumOnlinePlayersAtStart >= 0
                && f.fragmentsRequired >= 0 && f.diamondBlocksRequired >= 0 && f.netheriteIngotsRequired >= 0,
                "forge.json : valeur hors limites");
        var a = c.arena;
        check(e, a.radius >= 1 && a.radius <= 1000 && a.durationMinutes >= 1 && a.announceHoursBefore >= 0
                && a.minimumEventsPerWeek >= 0 && a.maximumEventsPerWeek >= a.minimumEventsPerWeek, "arena.json : valeur hors limites");
        for (String slot : a.schedule) {
            String[] parts = String.valueOf(slot).split(" ");
            try {
                Mechanics.normalizeSlot(parts[0], parts[1]);
            } catch (RuntimeException x) {
                e.add("arena.json : horaire invalide « " + slot + " » (exemple : FRIDAY 20:00)");
            }
        }
        check(e, c.season.durationDays >= 1, "season.json : duration_days >= 1");
        check(e, c.display.scale >= 0.1 && c.display.scale <= 10, "display.json : scale de 0.1 à 10");
    }
}
