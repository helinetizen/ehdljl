package pvpmod.core;

import com.google.gson.*;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/** Importe l'ancien fichier TOML de la version NeoForge vers les fichiers JSON (l'ancien reste intact). */
public final class LegacyConfig {
    private static final Map<String, String> RENAMED = Map.ofEntries(
            Map.entry("death.pvp_hearts_reset", "hearts.pvp_death_reset"),
            Map.entry("death.blocked_commands_in_combat", "combat.blocked_commands"),
            Map.entry("death.block_ender_pearl_and_chorus_in_combat", "combat.block_ender_pearl_and_chorus"),
            Map.entry("death.admins_bypass_combat_restrictions", "combat.admins_bypass_combat_restrictions"),
            Map.entry("points.combat_tag_seconds", "combat.combat_tag_seconds"),
            Map.entry("winner_penalty.enabled", "rounds.winner_penalty_enabled"),
            Map.entry("winner_penalty.multiplier", "rounds.winner_multiplier"),
            Map.entry("winner_penalty.duration_rounds", "rounds.winner_penalty_rounds"),
            Map.entry("winner_penalty.allow_stacking", "rounds.allow_stacking"));
    private static final Map<String, String> SECTIONS = Map.of("death", "combat", "team", "teams", "prime", "primes", "points", "primes");

    /** Renvoie le rapport (réglages repris et non repris). */
    public static List<String> convert(Path toml, Path dir) throws IOException {
        List<String> report = new ArrayList<>();
        Map<String, JsonObject> files = new LinkedHashMap<>();
        JsonObject defaults = ConfigStore.GSON.toJsonTree(new Config()).getAsJsonObject();
        String section = "";
        StringBuilder pending = new StringBuilder();
        int imported = 0;
        for (String raw : Files.readAllLines(toml)) {
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            if (pending.isEmpty() && line.startsWith("[") && line.endsWith("]")) {
                section = line.substring(1, line.length() - 1);
                continue;
            }
            pending.append(line);
            String entry = pending.toString();
            // Liste écrite sur plusieurs lignes : on attend le crochet fermant.
            if (entry.contains("= [") && !entry.endsWith("]")) continue;
            pending.setLength(0);
            int eq = entry.indexOf('=');
            if (eq < 0) {
                report.add("Ligne non comprise : " + entry);
                continue;
            }
            String old = section + "." + entry.substring(0, eq).trim();
            String target = RENAMED.getOrDefault(old, SECTIONS.getOrDefault(section, section) + "." + entry.substring(0, eq).trim());
            String[] t = target.split("\\.", 2);
            if (!defaults.has(t[0]) || !defaults.getAsJsonObject(t[0]).has(t[1])) {
                report.add("Réglage non repris : " + old);
                continue;
            }
            try {
                JsonElement value = JsonParser.parseString(entry.substring(eq + 1).trim());
                files.computeIfAbsent(t[0], k -> defaults.getAsJsonObject(k).deepCopy()).add(t[1], value);
                imported++;
            } catch (RuntimeException e) {
                report.add("Valeur illisible : " + entry);
            }
        }
        Files.createDirectories(dir);
        for (var file : files.entrySet()) {
            Path to = dir.resolve(file.getKey() + ".json");
            if (!Files.exists(to)) ConfigStore.write(to, file.getValue());
        }
        report.add(0, toml.getFileName() + " : " + imported + " réglage(s) importé(s).");
        return report;
    }
}
