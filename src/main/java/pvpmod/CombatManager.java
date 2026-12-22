package pvpmod;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import com.mojang.brigadier.ParseResults;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import java.util.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.OwnableEntity;
import pvpmod.core.CombatTracker;
import pvpmod.core.Data;

final class CombatManager {
    static final CombatTracker tracker = new CombatTracker();
    /** Joueurs autorisés au spawn malgré le marquage (téléportation admin ou fermeture d'arène). */
    static final Set<String> spawnPass = new HashSet<>();
    static final Set<String> logoutDeaths = new HashSet<>();
    private static final Map<String, Data.Point> lastOutside = new HashMap<>();
    private static final Map<String, float[]> lastLook = new HashMap<>();

    private record Before(ServerPlayer player, Object level, Vec3 position) {}
    private static final Deque<List<Before>> watched = new ArrayDeque<>();

    static void register() {
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> allow(entity, source));
        // Déclenché seulement quand le coup (ou le projectile) touche vraiment.
        ServerLivingEntityEvents.AFTER_DAMAGE.register((entity, source, base, taken, blocked) -> {
            if (PvpMod.rules == null || taken <= 0 || !(entity instanceof ServerPlayer victim)) return;
            ServerPlayer a = attacker(source);
            if (a != null && a != victim)
                tracker.hit(a.getStringUUID(), victim.getStringUUID(), System.currentTimeMillis(), duration());
        });
    }

    static long duration() { return PvpMod.config.combat.combatTagSeconds * 1000L; }

    static boolean tagged(ServerPlayer p) { return tracker.tagged(p.getStringUUID(), System.currentTimeMillis()); }

    static boolean restricted(ServerPlayer p) {
        return tagged(p) && !(PvpMod.config.combat.adminsBypassCombatRestrictions && PvpMod.isAdmin(p));
    }

    /** Joueur responsable : coup direct, projectile, TNT ou animal apprivoisé. */
    static ServerPlayer attacker(DamageSource source) {
        Entity a = source.getEntity();
        if (a instanceof ServerPlayer p) return p;
        if (a instanceof OwnableEntity pet && pet.getOwner() instanceof ServerPlayer p) return p;
        return null;
    }

    private static boolean allow(LivingEntity entity, DamageSource source) {
        if (PvpMod.rules == null || !(entity instanceof ServerPlayer victim)) return true;
        // Ni feu, ni lave, ni explosion au spawn.
        if (SpawnManager.noPvp(victim) && (source.is(DamageTypeTags.IS_FIRE) || source.is(DamageTypeTags.IS_EXPLOSION)))
            return false;
        ServerPlayer a = attacker(source);
        if (a == null || a == victim) return true;
        var team = PvpMod.rules.teamOf(victim.getStringUUID());
        boolean mate = team != null && team.members.contains(a.getStringUUID());
        return !(mate && !PvpMod.config.teams.friendlyFire || SpawnManager.noPvp(victim) || SpawnManager.noPvp(a));
    }

    /** false : commande de téléportation refusée pendant un combat. */
    static boolean beforeCommand(ParseResults<CommandSourceStack> results) {
        var context = results.getContext();
        CommandSourceStack source = context.getSource();
        String name = context.getNodes().isEmpty() ? "" : context.getNodes().get(0).getNode().getName();
        if (source.getEntity() instanceof ServerPlayer p && restricted(p)
                && PvpMod.config.combat.blockedCommands.contains(name)) {
            PvpMod.tell(p, "Téléportation impossible pendant un combat.");
            return false;
        }
        // Téléportation administrative : on note les positions des joueurs marqués.
        List<Before> before = new ArrayList<>();
        if (source.hasPermission(PvpMod.config.general.adminPermissionLevel)
                && List.of("tp", "teleport", "execute").contains(name))
            for (ServerPlayer p : source.getServer().getPlayerList().getPlayers())
                if (tagged(p)) before.add(new Before(p, p.level(), p.position()));
        watched.push(before);
        return true;
    }

    static void afterCommand() {
        if (watched.isEmpty()) return;
        for (Before b : watched.pop())
            if (b.player.level() != b.level || b.player.position().distanceToSqr(b.position) > 1)
                spawnPass.add(b.player.getStringUUID());
    }

    /** Empêche un joueur marqué d'entrer au spawn. */
    static void tick() {
        for (ServerPlayer p : PvpMod.server.getPlayerList().getPlayers()) {
            String id = p.getStringUUID();
            if (!tagged(p)) spawnPass.remove(id);
            boolean inside = SpawnManager.inside(p.level(), p.blockPosition());
            if (!inside) {
                lastOutside.put(id, new Data.Point(p.level().dimension().location().toString(),
                        p.blockPosition().getX(), p.blockPosition().getY(), p.blockPosition().getZ()));
                lastLook.put(id, new float[] {p.getYRot(), p.getXRot()});
                continue;
            }
            Data.Point back = lastOutside.get(id);
            if (back == null) continue; // était déjà dans le spawn
            if (restricted(p) && !spawnPass.contains(id)) {
                float[] look = lastLook.get(id);
                p.stopRiding();
                p.teleportTo(RewardManager.level(back.dimension()), back.x() + 0.5, back.y(), back.z() + 0.5,
                        look[0], look[1]);
                PvpMod.tell(p, "Spawn interdit pendant un combat.");
            } else {
                lastOutside.remove(id); // entrée autorisée
            }
        }
    }

    static void onLogout(ServerPlayer p) {
        String id = p.getStringUUID();
        lastOutside.remove(id);
        if (PvpMod.config.combat.disconnectDuringCombatCountsAsPvp && p.isAlive() && tagged(p)) {
            PvpMod.broadcast(p.getGameProfile().getName() + " a fui un combat.");
            logoutDeaths.add(id);
            p.kill(); // mort normale : inventaire au sol et traitement PvP
            logoutDeaths.remove(id);
        }
    }
}
