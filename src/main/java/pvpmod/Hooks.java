package pvpmod;

import com.mojang.brigadier.ParseResults;
import java.util.List;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.PlayerEnderChestContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Seul point d'entrée des mixins. Chaque méthode ne fait rien tant que le serveur n'est pas prêt. */
public final class Hooks {
    private static boolean ready() { return PvpMod.rules != null; }

    public static boolean slotAccepts(Container container, ItemStack stack) {
        if (!ready()) return true;
        if (PvpMod.config.fragments.blockEnderChestStorage && container instanceof PlayerEnderChestContainer)
            return !FragmentManager.contains(stack);
        return !(container instanceof CraftingContainer && FragmentManager.is(stack));
    }

    public static boolean crafterAccepts(ItemStack stack) { return !ready() || !FragmentManager.is(stack); }

    /** true : la pose du bloc est refusée. */
    public static boolean blocksPlacement(Level level, BlockPos pos, Player player) {
        if (!ready() || level.isClientSide() || SpawnManager.bypass(player)) return false;
        boolean blocked = SpawnManager.protects(level, pos) && PvpMod.config.spawn.disableBlockPlace
                || ArenaManager.inside(level, pos);
        if (blocked && player != null) player.containerMenu.sendAllDataToRemote(); // corrige l'affichage client
        return blocked;
    }

    public static boolean allowCommand(ParseResults<CommandSourceStack> results) {
        return !ready() || CombatManager.beforeCommand(results);
    }

    public static void afterCommand() {
        if (ready()) CombatManager.afterCommand();
    }

    private static boolean noTeleport(Entity entity) {
        return ready() && PvpMod.config.combat.blockEnderPearlAndChorus
                && entity instanceof ServerPlayer p && CombatManager.restricted(p);
    }

    public static boolean blocksPearl(Entity owner) { return noTeleport(owner); }

    public static boolean blocksChorus(LivingEntity user) {
        boolean blocked = noTeleport(user);
        if (blocked) ((ServerPlayer) user).containerMenu.sendAllDataToRemote();
        return blocked;
    }

    public static boolean blocksTrample(Level level, BlockPos pos) {
        return ready() && (SpawnManager.protects(level, pos) || ArenaManager.inside(level, pos));
    }

    public static void filterExplosion(Level level, List<BlockPos> blocks) {
        if (ready() && !level.isClientSide()) blocks.removeIf(p -> SpawnManager.protects(level, p)
                || ArenaManager.inside(level, p) || ForgeManager.isForge(level, p));
    }

    /** Un piston extérieur ne peut pas pousser vers une zone protégée (portée maximale : 13 blocs). */
    public static boolean blocksPiston(Level level, BlockPos piston, Direction direction) {
        if (!ready() || level.isClientSide()) return false;
        for (int i = 1; i <= 13; i++) {
            BlockPos at = piston.relative(direction, i);
            if (ForgeManager.isForge(level, at) || ArenaManager.inside(level, at)
                    || !SpawnManager.inside(level, piston) && SpawnManager.protects(level, at)) return true;
        }
        return false;
    }

    public static boolean blocksEffect(LivingEntity entity, MobEffectInstance effect) {
        return ready() && entity instanceof ServerPlayer p && SpawnManager.noPvp(p)
                && effect.getEffect().value().getCategory() == MobEffectCategory.HARMFUL;
    }
}
