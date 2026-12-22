package pvpmod;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import net.minecraft.server.level.ServerPlayer;
import pvpmod.core.Data;
import pvpmod.core.Seasons;

final class SeasonManager {
    static void started() {
        var data = PvpMod.data();
        if (data.season == null)
            data.season = Seasons.start(1, System.currentTimeMillis(), PvpMod.config.season.durationDays);
    }

    static void second() {
        var season = PvpMod.data().season;
        if (PvpMod.config.season.enabled && season.state.equals("ACTIVE") && System.currentTimeMillis() >= season.end) {
            season.state = "FINISHED";
            PvpMod.save();
            PvpMod.server.getPlayerList().getPlayers().forEach(SeasonManager::onLogin);
        }
    }

    static void onLogin(ServerPlayer p) {
        if (PvpMod.data().season.state.equals("FINISHED") && PvpMod.isAdmin(p))
            PvpMod.tell(p, "La saison est terminée : /pvpmod season prepare-reset ou extend.");
    }

    static String info() {
        var s = PvpMod.data().season;
        return "Saison " + s.id + " (" + s.state + ") du " + ArenaManager.date(s.start) + " au "
                + ArenaManager.date(s.end) + ", " + PvpMod.data().history.size() + " manche(s) jouée(s)";
    }

    static String prepare() {
        PvpMod.save();
        if (PvpMod.config.season.createBackupBeforeReset) {
            Path folder = PvpMod.dataFolder().resolve("backups");
            try {
                Files.createDirectories(folder);
                Files.copy(PvpMod.dataFolder().resolve("data.json"),
                        folder.resolve("saison-" + PvpMod.data().season.id + "-" + System.currentTimeMillis() + ".json"));
            } catch (IOException ex) {
                throw new IllegalArgumentException("Sauvegarde impossible, préparation annulée : " + ex.getMessage());
            }
        }
        PvpMod.data().season.state = "PREPARED";
        return "ATTENTION. Seront supprimés : équipes, scores, manches, séries, survie, cœurs forgés, récompenses en attente. "
                + "Conservées : archives des saisons. La sauvegarde ne contient PAS le monde : copie-le toi-même. "
                + "Puis : /pvpmod season reset confirm";
    }

    static String reset() {
        var data = PvpMod.data();
        if (!data.season.state.equals("PREPARED"))
            throw new IllegalArgumentException("Lance d'abord /pvpmod season prepare-reset.");
        ForgeManager.cancel("nouvelle saison");
        RewardManager.spawnDrops();
        if (data.arena.open) ArenaManager.close();
        ArenaManager.restore();
        if (PvpMod.config.season.resetWorld) data.drops.clear();
        var options = new Seasons.Options(PvpMod.config.season.resetPlayerHearts, PvpMod.config.season.resetTeams,
                PvpMod.config.season.resetSeasonalPrimes, PvpMod.config.season.resetKillSeries, PvpMod.config.season.resetSurvivalStatistics,
                PvpMod.config.season.resetTemporaryScores, PvpMod.config.season.resetTemporaryMultipliers);
        Data.Archive old = Seasons.reset(data, options, PvpMod.config.hearts.initial, PvpMod.config.season.durationDays,
                System.currentTimeMillis());
        CombatManager.tracker.clearAll();
        // Titres et décorations : exécutés à la prochaine connexion si le joueur est absent.
        for (String id : old.winnerPlayers)
            for (String cmd : PvpMod.config.season.winnerCommands)
                data.pendingCommands.computeIfAbsent(id, k -> new ArrayList<>()).add(cmd
                        .replace("%player%", old.names.getOrDefault(id, "?")).replace("%season%", "" + old.id));
        PvpMod.config.season.resetCommands.forEach(RewardManager::console);
        for (ServerPlayer p : PvpMod.server.getPlayerList().getPlayers()) {
            HeartsManager.apply(p);
            RewardManager.runPendingCommands(p);
        }
        PvpMod.saveAll();
        PvpMod.broadcast("La saison " + data.season.id + " commence !");
        return PvpMod.config.season.resetWorld
                ? "Données remises à zéro. Arrête le serveur, remplace le dossier du monde, puis redéfinis spawn, forge et arène."
                : "Données remises à zéro.";
    }
}
