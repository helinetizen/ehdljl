package pvpmod;

import java.util.*;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ChunkPos;
import pvpmod.core.Data.Team;
import pvpmod.core.Rules;

/** Deux TextDisplay vanilla : joueurs à gauche, équipes et manche à droite. */
final class Board {
    static void refresh() {
        Rules r = PvpMod.rules;
        var d = r.data;
        if (d.boardDimension == null) return;
        ServerLevel level = RewardManager.level(d.boardDimension);
        if (level == null) return;
        double scale = PvpMod.config.display.scale;
        boolean on = PvpMod.config.display.enabled;
        show(level, "pvpmod_players", d.boardX - 2.5 * scale, on ? players(r) : null);
        show(level, "pvpmod_teams", d.boardX + 2.5 * scale, on ? teams(r) : null);
    }

    /** text == null : supprime le panneau. */
    private static void show(ServerLevel level, String tag, double x, Component text) {
        var d = PvpMod.data();
        BlockPos pos = BlockPos.containing(x, d.boardY, d.boardZ);
        // Zone non chargée : on attend, sinon on créerait des doublons.
        if (!level.isPositionEntityTicking(pos) || !level.areEntitiesLoaded(ChunkPos.asLong(pos))) return;
        List<? extends Entity> found = level.getEntities(EntityType.TEXT_DISPLAY, e -> e.getTags().contains(tag));
        for (int i = text == null ? 0 : 1; i < found.size(); i++) found.get(i).discard();
        if (text == null) return;

        String json = Component.Serializer.toJson(text, level.registryAccess());
        float scale = (float) PvpMod.config.display.scale;
        if (!found.isEmpty()) {
            Entity e = found.get(0);
            CompoundTag nbt = e.saveWithoutId(new CompoundTag());
            fill(nbt, json, scale);
            e.load(nbt);
            e.setPos(x, d.boardY, d.boardZ);
            return;
        }
        CompoundTag nbt = new CompoundTag();
        nbt.putString("id", "minecraft:text_display");
        fill(nbt, json, scale);
        Entity created = EntityType.loadEntityRecursive(nbt, level, entity -> {
            entity.setPos(x, d.boardY, d.boardZ);
            entity.addTag(tag);
            return entity;
        });
        if (created != null) level.addFreshEntity(created);
    }

    private static void fill(CompoundTag nbt, String json, float scale) {
        nbt.putString("text", json);
        nbt.putString("billboard", "vertical");
        nbt.putInt("line_width", 400);
        CompoundTag t = new CompoundTag();
        t.put("translation", floats(0, 0, 0));
        t.put("left_rotation", floats(0, 0, 0, 1));
        t.put("right_rotation", floats(0, 0, 0, 1));
        t.put("scale", floats(scale, scale, scale));
        nbt.put("transformation", t);
    }

    private static ListTag floats(float... values) {
        ListTag list = new ListTag();
        for (float v : values) list.add(FloatTag.valueOf(v));
        return list;
    }

    private static MutableComponent colored(String text, Team team) {
        ChatFormatting f = team == null ? null : ChatFormatting.getByName(team.color);
        MutableComponent c = Component.literal(text);
        return f == null ? c : c.withStyle(f);
    }

    private static Component players(Rules r) {
        var ids = new ArrayList<>(r.data.players.keySet());
        if (!PvpMod.config.display.showOfflinePlayers) ids.retainAll(r.online);
        if (PvpMod.config.display.sortByPrime) ids.sort((a, b) -> Double.compare(r.effective(b), r.effective(a)));
        MutableComponent out = Component.literal("== PRIMES ==");
        for (String id : ids) {
            var p = r.player(id);
            Team t = r.teamOf(id);
            long minutes = p.survivalMs / 60_000;
            out.append("\n").append(colored((r.online.contains(id) ? "● " : "○ ") + p.name
                    + " [" + (t == null ? "-" : t.name) + "]", t));
            out.append(" ♥" + p.hearts + " ⚔" + p.victims.size() + " ⏱" + minutes / 60 + "h" + minutes % 60
                    + " | " + r.prime(id) + " x" + r.multiplier(id) + " = " + r.effective(id));
        }
        return out;
    }

    private static Component teams(Rules r) {
        var list = new ArrayList<>(r.data.teams.values());
        list.sort((a, b) -> Double.compare(b.score, a.score));
        MutableComponent out = Component.literal("== MANCHE " + r.data.round + " : objectif " + PvpMod.config.rounds.targetPoints + " ==");
        if (!list.isEmpty()) {
            Team lead = list.get(0);
            out.append("\nEn tête : ").append(colored(lead.name, lead))
               .append(" (reste " + Math.max(0, Rules.round(PvpMod.config.rounds.targetPoints - lead.score)) + ")");
        }
        for (Team t : list) {
            out.append("\n").append(colored(t.name + " : " + t.score + " pts | puissance " + r.power(t)
                    + " | victoires " + t.wins, t));
            out.append("\n  " + (t.members.isEmpty() ? "(aucun membre)"
                    : String.join(", ", t.members.stream().map(m -> r.player(m).name).toList())));
        }
        return out;
    }
}
