package pvpmod;

import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.TagParser;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import pvpmod.core.Data;
import pvpmod.core.Mechanics;

final class ArenaManager {
    static void register() {
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, entity) -> breaking(level, player, pos, state));
        // Outils qui modifient des blocs sans les casser ni les poser avec un objet bloc.
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            var item = player.getItemInHand(hand).getItem();
            boolean tool = item instanceof HoeItem || item instanceof AxeItem || item instanceof ShovelItem
                    || item instanceof FlintAndSteelItem || item instanceof FireChargeItem || item instanceof BoneMealItem
                    || item instanceof EndCrystalItem || item instanceof ArmorStandItem;
            if (!tool || !inside(level, hit.getBlockPos()) || SpawnManager.bypass(player)) return InteractionResult.PASS;
            player.containerMenu.sendAllDataToRemote();
            return InteractionResult.FAIL;
        });
    }

    private static boolean configured() {
        return PvpMod.config.arena.enabled && PvpMod.config.arena.configured;
    }

    /** Cylindre de rayon "radius", sur une hauteur de +/- radius autour du centre. */
    static boolean within(BlockPos center, int radius, BlockPos p) {
        long dx = p.getX() - center.getX(), dz = p.getZ() - center.getZ();
        return dx * dx + dz * dz <= (long) radius * radius && Math.abs(p.getY() - center.getY()) <= radius;
    }

    static BlockPos center() {
        return new BlockPos(PvpMod.config.arena.centerX, PvpMod.config.arena.centerY, PvpMod.config.arena.centerZ);
    }

    static boolean inside(Level l, BlockPos p) {
        return PvpMod.rules != null && configured()
                && l.dimension().location().toString().equals(PvpMod.config.arena.dimension)
                && within(center(), PvpMod.config.arena.radius, p);
    }

    /** false : la casse est refusée. */
    private static boolean breaking(Level world, Player player, BlockPos pos, BlockState broken) {
        if (!(world instanceof ServerLevel level) || !inside(level, pos) || SpawnManager.bypass(player)) return true;
        var arena = PvpMod.data().arena;
        String block = BuiltInRegistries.BLOCK.getKey(broken.getBlock()).toString();
        boolean allowed = arena.open && PvpMod.config.arena.allowedOres.contains(block);
        // Pas de liquide ni de gravier autour : ils se déplaceraient et ne seraient pas restaurés.
        for (Direction d : Direction.values())
            if (allowed && !level.getBlockState(pos.relative(d)).getFluidState().isEmpty()) allowed = false;
        if (level.getBlockState(pos.above()).getBlock() instanceof FallingBlock) allowed = false;
        if (!allowed) return false;
        arena.dimension = level.dimension().location().toString();
        remember(level, pos);
        for (Direction d : Direction.values()) remember(level, pos.relative(d)); // torches, etc.
        PvpMod.save();
        return true;
    }

    private static void remember(ServerLevel level, BlockPos p) {
        BlockState state = level.getBlockState(p);
        if (inside(level, p) && !state.hasBlockEntity())
            PvpMod.data().arena.blocks.putIfAbsent(p.getX() + " " + p.getY() + " " + p.getZ(),
                    NbtUtils.writeBlockState(state).toString());
    }

    static void open(long durationMs) {
        var arena = PvpMod.data().arena;
        if (!configured()) throw new IllegalArgumentException("Arène non configurée ou désactivée.");
        if (arena.open) throw new IllegalArgumentException("L'arène est déjà ouverte.");
        arena.open = true;
        arena.remainingMs = durationMs;
        PvpMod.broadcast("L'arène est ouverte pour " + Math.max(1, durationMs / 60_000) + " minutes !");
        PvpMod.save();
    }

    static void close() {
        var arena = PvpMod.data().arena;
        arena.open = false;
        arena.remainingMs = 0;
        evict();
        restore();
        PvpMod.save();
        PvpMod.broadcast("L'arène est fermée.");
    }

    /** Arène fermée : personne ne reste dedans (sauf admin en créatif ou spectateur). */
    private static void evict() {
        for (ServerPlayer p : PvpMod.server.getPlayerList().getPlayers()) {
            if (!p.isAlive() || p.isSpectator() || SpawnManager.bypass(p) || !inside(p.level(), p.blockPosition())) continue;
            CombatManager.spawnPass.add(p.getStringUUID()); // exception au marquage de combat
            SpawnManager.teleport(p);
        }
    }

    static int restore() {
        var arena = PvpMod.data().arena;
        if (arena.blocks.isEmpty()) return 0;
        ServerLevel level = RewardManager.level(arena.dimension);
        arena.blocks.forEach((key, snbt) -> {
            String[] c = key.split(" ");
            var pos = new BlockPos(Integer.parseInt(c[0]), Integer.parseInt(c[1]), Integer.parseInt(c[2]));
            try {
                var state = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), TagParser.parseTag(snbt));
                level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            } catch (CommandSyntaxException ex) {
                PvpMod.LOG.error("Bloc illisible en {}", key, ex);
            }
        });
        int count = arena.blocks.size();
        PvpMod.server.saveEverything(true, true, false); // le monde d'abord, puis on oublie les originaux
        arena.blocks.clear();
        PvpMod.save();
        return count;
    }

    static void started() {
        var arena = PvpMod.data().arena;
        if (arena.open && PvpMod.config.arena.closeAfterServerRestart) close();
        else if (!arena.open) restore();
    }

    static void second(long deltaMs) {
        var arena = PvpMod.data().arena;
        if (arena.open) {
            arena.remainingMs -= deltaMs;
            if (arena.remainingMs <= 0 || !configured()) close();
        } else if (configured()) {
            evict();
        }
        if (configured()) schedule();
    }

    private static long duration() { return PvpMod.config.arena.durationMinutes * 60_000L; }

    private static void schedule() {
        var arena = PvpMod.data().arena;
        long now = System.currentTimeMillis(), notice = PvpMod.config.arena.announceHoursBefore * 3_600_000L;
        ZoneId zone = PvpMod.zone();
        for (String slot : PvpMod.config.arena.schedule) {
            try {
                long notBefore = arena.notBefore.getOrDefault(slot, 0L) - 1;
                long due = Mechanics.next(slot, zone, Math.max(now - duration(), notBefore));
                if (due <= now && !arena.open && due > arena.lastOpened) {
                    arena.lastOpened = due;
                    open(due + duration() - now);
                }
                long coming = Mechanics.next(slot, zone, Math.max(now, notBefore));
                if (coming - now <= notice && arena.announced.getOrDefault(slot, 0L) != coming) {
                    arena.announced.put(slot, coming);
                    PvpMod.broadcast("Arène : prochaine ouverture " + date(coming) + ".");
                    PvpMod.save();
                }
            } catch (RuntimeException ex) {
                PvpMod.LOG.warn("Horaire d'arène invalide : {}", slot, ex);
            }
        }
    }

    static String date(long ms) {
        return DateTimeFormatter.ofPattern("dd/MM 'à' HH:mm").format(Instant.ofEpochMilli(ms).atZone(PvpMod.zone()));
    }

    static void onLogin(ServerPlayer p) {
        Data.Arena arena = PvpMod.data().arena;
        if (arena.open) PvpMod.tell(p, "L'arène est ouverte !");
        else arena.announced.values().stream().filter(t -> t > System.currentTimeMillis()).sorted().findFirst()
                .ifPresent(t -> PvpMod.tell(p, "Arène : prochaine ouverture " + date(t) + "."));
    }

    static String status() {
        var arena = PvpMod.data().arena;
        return arena.open ? "Arène ouverte, encore " + arena.remainingMs / 1000 + " s" : "Arène fermée";
    }
}
