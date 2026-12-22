import java.nio.file.*;
import java.time.*;
import java.util.*;
import pvpmod.core.*;

public class CoreTest {
    static int n;
    static void check(boolean ok, String what) { n++; if (!ok) throw new AssertionError(what); }
    static void refused(Runnable x, String what) {
        try { x.run(); } catch (IllegalArgumentException e) { n++; return; }
        throw new AssertionError(what);
    }
    static final long H = 3_600_000;

    static void load(Path dir) {
        try { ConfigStore.load(dir, new ArrayList<>()); }
        catch (java.io.IOException e) { throw new RuntimeException(e); }
    }

    public static void main(String[] args) throws Exception {
        Rules r = new Rules(new Data(), new Config());

        // Équipes de taille libre
        var empty = r.createTeam("Vide", "gray", List.of());
        var solo = r.createTeam("Solo", "red", List.of("a"));
        var big = r.createTeam("Grande", "blue", List.of("b", "c", "d", "e", "f"));
        check(r.power(empty) == 0 && r.power(solo) == 10 && r.power(big) == 50, "puissance");
        refused(() -> r.addMember(empty, "a"), "deux équipes");
        r.addMember(empty, "z"); r.removeMember(empty, "z");
        check(r.data.teams.containsKey(empty.id), "équipe vide conservée");
        refused(() -> r.finishRound(empty, 0), "équipe vide gagnante");

        // Primes
        var x = r.player("x"); x.hearts = 15; x.victims.addAll(List.of("1", "2")); x.survivalMs = 48 * H;
        check(r.prime("x") == 23, "formule");
        check(r.death("a", "b", 0).points() == 10 && solo.score == 10, "kill");
        check(r.death("a", "b", 20 * 60_000).points() == 0, "délai");
        check(r.death("a", "b", H).points() == 10, "après délai");
        check(r.death("c", "d", 0).points() == 0, "coéquipier");

        // Manches
        check(r.addPoints(solo, 300, 0) != null && solo.multiplier == 1.3 && solo.score == 0, "victoire");
        r.player("a").hearts = 15; r.player("a").victims.clear();
        check(r.effective("a") == 19.5, "arrondi");
        check(r.data.history.get(0).members().equals(List.of("a")), "membres gagnants");

        // Fragments
        int[] expected = {0, 1, 1, 1, 2, 2};
        for (int h = 10; h <= 15; h++) check(Mechanics.fragmentsOnDeath(h, 10, 3) == expected[h - 10], "fragments " + h);

        // Marquage de combat
        CombatTracker c = new CombatTracker();
        c.hit("a", "b", 0, 30_000);
        check(c.tagged("a", 29_999) && c.tagged("b", 29_999) && !c.tagged("b", 30_000), "expiration");
        check("a".equals(c.attacker("b", 10_000, 30_000)) && c.attacker("a", 10_000, 30_000) == null, "attaquant");
        c.hit("b", "a", 25_000, 30_000);
        check(c.tagged("b", 50_000), "compteur relancé");
        c.tag("b", 100_000, 30_000);
        check(c.attacker("b", 100_001, 30_000) == null, "ancien attaquant oublié");

        // Horaires
        ZoneId paris = ZoneId.of("Europe/Paris");
        long monday = LocalDateTime.of(2026, 12, 21, 12, 0).atZone(paris).toInstant().toEpochMilli();
        long friday = LocalDateTime.of(2026, 12, 25, 20, 0).atZone(paris).toInstant().toEpochMilli();
        check(Mechanics.next("FRIDAY 20:00", paris, monday) == friday, "prochain vendredi");
        check(Mechanics.next("FRIDAY 20:00", paris, friday) == friday + 7 * Seasons.DAY, "semaine suivante");
        refused(() -> Mechanics.normalizeSlot("vendredi", "20h"), "format");

        // Saisons et sauvegarde
        r.data.season = Seasons.start(1, 0, 42);
        check(r.data.season.end == 42 * Seasons.DAY, "42 jours");
        Seasons.extend(r.data, 7, 0);
        check(r.data.season.end == 49 * Seasons.DAY, "prolongation");
        Path f = Files.createTempFile("pvpmod", ".json");
        Store.save(f, r.data);
        Data loaded = Store.load(f);
        check(loaded.teams.size() == 3 && loaded.cooldowns.equals(r.data.cooldowns), "sauvegarde");
        var o = new Seasons.Options(true, true, true, true, true, true, true);
        var a = Seasons.reset(loaded, o, 10, 42, 100);
        check(a.winners.equals(List.of("Solo")) && a.winnerPlayers.equals(List.of("a")), "vainqueurs");
        check(loaded.teams.isEmpty() && loaded.season.id == 2 && loaded.players.get("x").hearts == 10, "remise à zéro");
        check(loaded.archives.size() == 1 && Seasons.leaderboard(loaded).size() == 1, "archives");
        // Déplacement et grandes équipes
        var from = r.createTeam("Depart", "red", List.of("m1"));
        var to = r.createTeam("Arrivee", "blue", List.of());
        check(r.death("m1", "v", 0).points() > 0, "kill avant déplacement");
        r.moveMember(to, "m1");
        check(from.members.isEmpty() && to.members.equals(List.of("m1")), "déplacement");
        check(r.death("m1", "v", 1000).points() == 0, "délai conservé après déplacement");
        List<String> many = new ArrayList<>();
        for (int i = 0; i < 40; i++) many.add("n" + i);
        check(r.power(r.createTeam("Foule", "green", many)) == 400, "40 membres");

        // Configuration JSON
        Path dir = Files.createTempDirectory("cfg");
        List<String> warnings = new ArrayList<>();
        Config config = ConfigStore.load(dir, warnings);
        check(Files.exists(dir.resolve("hearts.json")) && Files.exists(dir.resolve("arena.json")), "fichiers créés");
        check(Files.readString(dir.resolve("hearts.json")).contains("health_per_heart"), "noms des clés");
        Files.writeString(dir.resolve("rounds.json"), "{\"target_points\": 500, \"oups\": 1}");
        config = ConfigStore.load(dir, warnings);
        check(config.rounds.targetPoints == 500 && config.rounds.winnerMultiplier == 1.3, "valeur lue + défauts");
        check(warnings.size() == 1, "clé inconnue signalée");
        config.rounds.targetPoints = 800;
        ConfigStore.save(dir, config, "rounds", "target_points");
        check(Files.readString(dir.resolve("rounds.json")).contains("oups"), "le reste du fichier est conservé");
        Files.writeString(dir.resolve("hearts.json"), "{\"minimum\": 20}");
        refused(() -> load(dir), "valeurs incohérentes");
        Files.writeString(dir.resolve("hearts.json"), "{ pas du json");
        refused(() -> load(dir), "fichier illisible");
        check(Files.readString(dir.resolve("hearts.json")).equals("{ pas du json"), "fichier fautif non écrasé");

        // Import de l'ancienne configuration NeoForge
        Path old = Files.createTempFile("pvpmod-common", ".toml");
        Files.writeString(old, String.join("\n", "[death]", "#commentaire", "\tcombat_tag_seconds = 45", "pvp_hearts_reset = 11",
                "[spawn]", "configured = true", "min_x = -10", "max_x = 10", "[arena]", "schedule = [", "\"MONDAY 18:00\"", "]",
                "[winner_penalty]", "multiplier = 1.5", "[team]", "minimum_members = 3"));
        Path imported = Files.createTempDirectory("cfg2");
        var report = LegacyConfig.convert(old, imported);
        Config c2 = ConfigStore.load(imported, new ArrayList<>());
        check(c2.combat.combatTagSeconds == 45 && c2.hearts.pvpDeathReset == 11, "combat importé");
        check(c2.spawn.configured && c2.spawn.minX == -10, "spawn importé");
        check(c2.arena.schedule.equals(List.of("MONDAY 18:00")) && c2.rounds.winnerMultiplier == 1.5, "liste et multiplicateur");
        check(report.stream().anyMatch(l -> l.contains("team.minimum_members")), "réglage non repris signalé");

        // Données de l'ancienne version
        Path legacy = Files.createTempFile("data", ".json");
        Files.writeString(legacy, "{\"version\":2,\"round\":4,\"players\":{\"u\":{\"name\":\"A\",\"hearts\":12}}}");
        Data d = Store.load(legacy);
        check(d.round == 4 && d.players.get("u").hearts == 12 && d.platform == null && d.version == 3, "données NeoForge");
        System.out.println(n + " vérifications OK");
    }
}
