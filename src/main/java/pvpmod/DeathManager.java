package pvpmod;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import pvpmod.core.Mechanics;

final class DeathManager {
    /** Joueurs dont la mort est déjà traitée : aucun point ni fragment en double. */
    private static final Set<String> handled = new HashSet<>();

    static void register() {
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
            if (entity instanceof ServerPlayer victim) death(victim, source);
        });
    }

    static void forget(ServerPlayer p) { handled.remove(p.getStringUUID()); }

    private static void death(ServerPlayer victim, DamageSource source) {
        var rules = PvpMod.rules;
        if (rules == null || !handled.add(victim.getStringUUID())) return;
        String id = victim.getStringUUID();
        long now = System.currentTimeMillis();
        ServerPlayer direct = CombatManager.attacker(source);
        String killer = direct != null && direct != victim ? direct.getStringUUID() : null;
        boolean logout = CombatManager.logoutDeaths.contains(id);
        boolean pvp = killer != null
                || CombatManager.tagged(victim) && (logout || PvpMod.config.combat.environmentalDeathDuringCombatCountsAsPvp);
        if (pvp && killer == null) killer = CombatManager.tracker.attacker(id, now, CombatManager.duration());

        // Un coup mortel ne déclenche pas l'événement de dégâts : on marque l'auteur ici.
        if (direct != null && direct != victim)
            CombatManager.tracker.tag(killer, now, CombatManager.duration());

        var data = rules.player(id);
        int hearts = data.hearts; // avant toute réinitialisation
        int fragments = pvp ? Mechanics.fragmentsOnDeath(hearts, PvpMod.config.hearts.initial,
                PvpMod.config.fragments.fragmentsPerGroup) : 0;
        var result = rules.death(killer, id, now); // la prime est calculée ici, avant le retour à 10 cœurs
        if (fragments > 0) drop(victim, fragments);
        if (pvp) data.hearts = PvpMod.config.hearts.pvpDeathReset;
        CombatManager.tracker.clear(id);
        ForgeManager.onDeath(victim);

        if (result.points() > 0) {
            PvpMod.broadcast("+" + result.points() + " points pour " + result.team() + " (" + data.name + ")");
        } else if (killer != null) {
            ServerPlayer k = PvpMod.online(killer);
            if (k != null) PvpMod.tell(k, "Aucun point : " + result.reason());
        }
        if (result.win() != null) RewardManager.onRoundWin(result.win());
        PvpMod.save();
    }

    private static void drop(ServerPlayer victim, int amount) {
        ServerLevel level = victim.serverLevel();
        double x = victim.getX(), y = victim.getY(), z = victim.getZ();
        if (y < level.getMinBuildHeight()) { // mort dans le vide : au point de spawn
            level = PvpMod.server.overworld();
            var spawn = level.getSharedSpawnPos();
            x = spawn.getX() + 0.5; y = spawn.getY(); z = spawn.getZ() + 0.5;
        }
        RewardManager.spawn(level, x, y, z, FragmentManager.create(amount));
    }
}
