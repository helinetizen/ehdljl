package pvpmod;

import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.world.entity.player.Player;
import java.util.*;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import pvpmod.core.Data;

final class ForgeManager {
    private static final Map<String, Long> confirm = new HashMap<>();
    private static long last;

    static void register() {
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> click(player, level, hand, hit.getBlockPos()));
        PlayerBlockBreakEvents.BEFORE.register((level, player, at, state, entity) ->
                !isForge(level, at) || SpawnManager.bypass(player));
    }

    private static BlockPos pos() {
        return new BlockPos(PvpMod.config.forge.x, PvpMod.config.forge.y, PvpMod.config.forge.z);
    }

    /** Coordonnées ET type de bloc enregistré : un bloc renommé ne devient jamais une forge. */
    static boolean isForge(Level l, BlockPos at) {
        return PvpMod.rules != null && PvpMod.config.forge.configured
                && l.dimension().location().toString().equals(PvpMod.config.forge.dimension) && at.equals(pos())
                && BuiltInRegistries.BLOCK.getKey(l.getBlockState(at).getBlock()).toString()
                        .equals(PvpMod.data().forgeBlock);
    }

    private static boolean near(ServerPlayer p) {
        int d = PvpMod.config.forge.maximumPlayerDistance;
        return p.level().dimension().location().toString().equals(PvpMod.config.forge.dimension)
                && p.position().distanceToSqr(pos().getCenter()) <= (double) d * d;
    }

    private static InteractionResult click(Player player, Level level, InteractionHand hand, BlockPos at) {
        if (!(player instanceof ServerPlayer p) || !isForge(level, at)
                || SpawnManager.bypass(p) && p.isShiftKeyDown()) return InteractionResult.PASS;
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.FAIL;
        long now = System.currentTimeMillis();
        long first = confirm.getOrDefault(p.getStringUUID(), 0L);
        if (now - first > 10_000) {
            confirm.put(p.getStringUUID(), now);
            PvpMod.tell(p, "Forge à cœur : " + recipe() + ". Reclique dans les 10 s pour lancer.");
        } else if (now - first > 500) { // maintenir le clic ne suffit pas à confirmer
            confirm.remove(p.getStringUUID());
            try {
                start(p);
            } catch (IllegalArgumentException ex) {
                PvpMod.tell(p, ex.getMessage());
            }
        }
        p.containerMenu.sendAllDataToRemote();
        return InteractionResult.FAIL;
    }

    static String recipe() {
        return PvpMod.config.forge.fragmentsRequired + " fragment(s), " + PvpMod.config.forge.diamondBlocksRequired
                + " blocs de diamant, " + PvpMod.config.forge.netheriteIngotsRequired + " lingot(s) de netherite, "
                + PvpMod.config.forge.durationSeconds + " s";
    }

    private static void require(boolean ok, String message) {
        if (!ok) throw new IllegalArgumentException(message);
    }

    private static int count(ServerPlayer p, Predicate<ItemStack> filter) {
        var inv = p.getInventory();
        int total = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) if (filter.test(inv.getItem(i))) total += inv.getItem(i).getCount();
        return total;
    }

    private static void take(ServerPlayer p, Predicate<ItemStack> filter, int amount, List<String> into) {
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize() && amount > 0; i++) {
            if (!filter.test(inv.getItem(i))) continue;
            ItemStack taken = inv.removeItem(i, amount);
            amount -= taken.getCount();
            into.add(RewardManager.serialize(taken));
        }
    }

    static void start(ServerPlayer p) {
        var data = PvpMod.data();
        require(PvpMod.config.forge.enabled && PvpMod.config.forge.configured, "La forge est indisponible.");
        require(data.craft == null, "Une fabrication est déjà en cours.");
        require(p.isAlive() && near(p), "Il faut être près de la forge.");
        require(PvpMod.rules.player(p.getStringUUID()).hearts < PvpMod.config.hearts.maximum, "Tu as déjà le maximum de cœurs.");
        require(PvpMod.server.getPlayerCount() >= PvpMod.config.forge.minimumOnlinePlayersAtStart,
                "Il faut " + PvpMod.config.forge.minimumOnlinePlayersAtStart + " joueurs connectés.");
        Predicate<ItemStack> diamond = s -> s.is(Items.DIAMOND_BLOCK) && !FragmentManager.is(s);
        Predicate<ItemStack> netherite = s -> s.is(Items.NETHERITE_INGOT) && !FragmentManager.is(s);
        require(count(p, FragmentManager::is) >= PvpMod.config.forge.fragmentsRequired
                && count(p, diamond) >= PvpMod.config.forge.diamondBlocksRequired
                && count(p, netherite) >= PvpMod.config.forge.netheriteIngotsRequired, "Ingrédients manquants : " + recipe());

        Data.Craft craft = new Data.Craft();
        craft.player = p.getStringUUID();
        craft.name = p.getGameProfile().getName();
        craft.remainingMs = PvpMod.config.forge.durationSeconds * 1000L;
        take(p, FragmentManager::is, PvpMod.config.forge.fragmentsRequired, craft.ingredients);
        take(p, diamond, PvpMod.config.forge.diamondBlocksRequired, craft.ingredients);
        take(p, netherite, PvpMod.config.forge.netheriteIngotsRequired, craft.ingredients);
        data.craft = craft;
        PvpMod.saveAll();
        PvpMod.broadcast(craft.name + " lance la fabrication d'un cœur à la forge !");
    }

    /** Rend les ingrédients une seule fois : l'état est effacé avant la mise en file. */
    static void cancel(String reason) {
        Data.Craft craft = PvpMod.data().craft;
        if (craft == null) return;
        PvpMod.data().craft = null;
        var at = new Data.Point(PvpMod.config.forge.dimension, PvpMod.config.forge.x,
                PvpMod.config.forge.y + 1, PvpMod.config.forge.z);
        craft.ingredients.forEach(item -> RewardManager.queueDrop(at, item));
        PvpMod.save();
        PvpMod.broadcast("Fabrication de " + craft.name + " annulée (" + reason + ").");
    }

    static void finish() {
        Data.Craft craft = PvpMod.data().craft;
        require(craft != null, "Aucune fabrication en cours.");
        int hearts = PvpMod.rules.player(craft.player).hearts;
        if (hearts >= PvpMod.config.hearts.maximum) {
            cancel("maximum de cœurs atteint");
            return;
        }
        PvpMod.data().craft = null;
        HeartsManager.set(craft.player, Math.max(PvpMod.config.hearts.minimum, hearts + 1));
        PvpMod.saveAll();
        PvpMod.broadcast(craft.name + " a forgé un cœur supplémentaire !");
    }

    static void tick() {
        long now = System.currentTimeMillis();
        long delta = last == 0 ? 0 : Math.min(now - last, 5000);
        last = now;
        Data.Craft craft = PvpMod.data().craft;
        ServerPlayer p = craft == null ? null : PvpMod.online(craft.player);
        if (p == null || !p.isAlive()) return; // hors ligne : le temps est en pause
        if (!near(p)) {
            cancel("trop loin de la forge");
            return;
        }
        craft.remainingMs -= delta;
        if (craft.remainingMs <= 0) finish();
    }

    static void onDeath(ServerPlayer p) {
        var craft = PvpMod.data().craft;
        if (craft != null && craft.player.equals(p.getStringUUID())) cancel("mort");
    }

    static void onLogout(ServerPlayer p) {
        var craft = PvpMod.data().craft;
        if (craft != null && craft.player.equals(p.getStringUUID())) cancel("déconnexion");
    }

    static String status() {
        var craft = PvpMod.data().craft;
        return craft == null ? "Aucune fabrication en cours."
                : craft.name + " : encore " + craft.remainingMs / 1000 + " s";
    }
}
