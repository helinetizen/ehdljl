package pvpmod;

import net.fabricmc.fabric.api.event.player.*;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import pvpmod.core.Data;

final class SpawnManager {
    static void register() {
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, entity) ->
                !(protects(level, pos) && PvpMod.config.spawn.disableBlockBreak && !bypass(player)));
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> refuse(player, level, hit.getBlockPos()));
        UseEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
                refuse(player, level, entity.blockPosition()));
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
                protects(level, entity.blockPosition()) && !bypass(player) ? InteractionResult.FAIL : InteractionResult.PASS);
        UseItemCallback.EVENT.register((player, level, hand) -> {
            var stack = player.getItemInHand(hand);
            if (!(stack.getItem() instanceof BucketItem) || !bucketForbidden(player, level))
                return InteractionResultHolder.pass(stack);
            player.containerMenu.sendAllDataToRemote();
            return InteractionResultHolder.fail(stack);
        });
    }

    private static InteractionResult refuse(Player player, Level level, BlockPos pos) {
        if (!protects(level, pos) || !PvpMod.config.spawn.disableProtectedInteractions || bypass(player))
            return InteractionResult.PASS;
        player.containerMenu.sendAllDataToRemote();
        return InteractionResult.FAIL;
    }

    /** Les seaux ne passent pas par la pose de bloc. */
    private static boolean bucketForbidden(Player player, Level level) {
        if (PvpMod.rules == null || bypass(player)
                || !(player.pick(6, 1, true) instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK)
            return false;
        BlockPos at = hit.getBlockPos(), next = at.relative(hit.getDirection());
        return protects(level, at) || protects(level, next)
                || ArenaManager.inside(level, at) || ArenaManager.inside(level, next);
    }

    static boolean inside(Level level, BlockPos p) {
        return PvpMod.rules != null && PvpMod.config.spawn.enabled && PvpMod.config.spawn.configured
                && level.dimension().location().toString().equals(PvpMod.config.spawn.dimension)
                && p.getX() >= PvpMod.config.spawn.minX && p.getX() <= PvpMod.config.spawn.maxX
                && p.getY() >= PvpMod.config.spawn.minY && p.getY() <= PvpMod.config.spawn.maxY
                && p.getZ() >= PvpMod.config.spawn.minZ && p.getZ() <= PvpMod.config.spawn.maxZ;
    }

    static boolean protects(Level level, BlockPos pos) {
        return PvpMod.config.spawn.protectionEnabled && inside(level, pos);
    }

    static boolean noPvp(ServerPlayer p) {
        return PvpMod.config.spawn.disablePvp && protects(p.level(), p.blockPosition());
    }

    static boolean bypass(Player p) {
        return p != null && PvpMod.config.spawn.creativeAdminBypass && p.isCreative()
                && p.hasPermissions(PvpMod.config.general.adminPermissionLevel);
    }

    // ---------- Administration ----------

    static void setCorner(int which, Data.Point point) {
        var data = PvpMod.data();
        if (which == 1) data.pos1 = point; else data.pos2 = point;
        var a = data.pos1;
        var b = data.pos2;
        if (a == null || b == null) return;
        if (!a.dimension().equals(b.dimension()))
            throw new IllegalArgumentException("Les deux coins sont dans des dimensions différentes.");
        var zone = PvpMod.config.spawn;
        zone.dimension = a.dimension();
        zone.minX = Math.min(a.x(), b.x()); zone.maxX = Math.max(a.x(), b.x());
        zone.minY = Math.min(a.y(), b.y()); zone.maxY = Math.max(a.y(), b.y());
        zone.minZ = Math.min(a.z(), b.z()); zone.maxZ = Math.max(a.z(), b.z());
        zone.configured = true;
        PvpMod.saveConfig("spawn", "configured", "dimension", "min_x", "min_y", "min_z", "max_x", "max_y", "max_z");
    }

    static void reset() {
        PvpMod.data().pos1 = null;
        PvpMod.data().pos2 = null;
        PvpMod.config.spawn.configured = false;
        PvpMod.saveConfig("spawn", "configured");
    }

    static String info() {
        if (!PvpMod.config.spawn.configured) return "Spawn non configuré (utilise pos1 puis pos2).";
        return "Spawn " + PvpMod.config.spawn.dimension + " de " + PvpMod.config.spawn.minX + " "
                + PvpMod.config.spawn.minY + " " + PvpMod.config.spawn.minZ + " à " + PvpMod.config.spawn.maxX
                + " " + PvpMod.config.spawn.maxY + " " + PvpMod.config.spawn.maxZ
                + (PvpMod.config.spawn.enabled ? " (activé)" : " (désactivé)");
    }

    /** Destination des téléportations : point défini par l'admin, sinon spawn du monde. */
    static void teleport(ServerPlayer p) {
        Data.Point at = PvpMod.data().spawnPoint;
        var level = at == null ? PvpMod.server.overworld() : RewardManager.level(at.dimension());
        BlockPos pos = at == null ? level.getSharedSpawnPos() : new BlockPos(at.x(), at.y(), at.z());
        p.stopRiding();
        p.teleportTo(level, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, p.getYRot(), p.getXRot());
    }
}
