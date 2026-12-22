package pvpmod;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import pvpmod.core.Data;

/** Réserve de récompenses : rien n'est perdu si le joueur est absent ou son inventaire plein. */
final class RewardManager {
    static void addPending(String id, int amount) {
        if (amount > 0) PvpMod.data().pendingFragments.merge(id, amount, Integer::sum);
    }

    static int pending(String id) { return PvpMod.data().pendingFragments.getOrDefault(id, 0); }

    static void setPending(String id, int amount) {
        if (amount <= 0) PvpMod.data().pendingFragments.remove(id);
        else PvpMod.data().pendingFragments.put(id, amount);
    }

    static int deliver(ServerPlayer p) {
        String id = p.getStringUUID();
        int waiting = pending(id);
        if (waiting == 0) return 0;
        int added = FragmentManager.insert(p, waiting);
        if (added > 0) {
            setPending(id, waiting - added);
            PvpMod.saveAll();
            PvpMod.tell(p, added + " fragment(s) de cœur reçu(s).");
        }
        return added;
    }

    static void onRoundWin(Data.RoundRecord win) {
        PvpMod.broadcast("L'équipe " + win.teamName() + " remporte la manche " + win.round() + " !");
        for (String id : win.members()) {
            addPending(id, PvpMod.config.fragments.roundWinRewardPerMember);
            for (String cmd : PvpMod.config.rounds.rewardCommands) console(cmd.replace("%player%", PvpMod.rules.player(id).name));
        }
        PvpMod.save();
    }

    static void console(String command) {
        var server = PvpMod.server;
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), command);
    }

    static void runPendingCommands(ServerPlayer p) {
        var commands = PvpMod.data().pendingCommands.remove(p.getStringUUID());
        if (commands == null) return;
        PvpMod.save();
        commands.forEach(RewardManager::console);
    }

    static ServerLevel level(String dimension) {
        return PvpMod.server.getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(dimension)));
    }

    static String serialize(ItemStack stack) { return stack.save(PvpMod.server.registryAccess()).toString(); }

    /** Met un objet en file ; il apparaîtra dès que la zone sera chargée. */
    static void queueDrop(Data.Point at, String item) { PvpMod.data().drops.add(new Data.Drop(at, item)); }

    static void spawnDrops() {
        boolean changed = PvpMod.data().drops.removeIf(d -> {
            ServerLevel level = level(d.at().dimension());
            if (level == null) return false;
            BlockPos pos = new BlockPos(d.at().x(), d.at().y(), d.at().z());
            if (!level.isPositionEntityTicking(pos) || !level.areEntitiesLoaded(ChunkPos.asLong(pos))) return false;
            try {
                ItemStack stack = ItemStack.parseOptional(PvpMod.server.registryAccess(), TagParser.parseTag(d.item()));
                if (!stack.isEmpty()) spawn(level, pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, stack);
                return true;
            } catch (CommandSyntaxException e) {
                PvpMod.LOG.error("Objet illisible : {}", d.item(), e);
                return false;
            }
        });
        if (changed) PvpMod.saveAll();
    }

    static void spawn(ServerLevel level, double x, double y, double z, ItemStack stack) {
        ItemEntity item = new ItemEntity(level, x, y, z, stack);
        item.setDefaultPickUpDelay();
        item.setUnlimitedLifetime();
        level.addFreshEntity(item);
    }
}
