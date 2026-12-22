package pvpmod;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;

final class HeartsManager {
    static void apply(ServerPlayer p) {
        var data = PvpMod.rules.player(p.getStringUUID());
        data.name = p.getGameProfile().getName();
        var attribute = p.getAttribute(Attributes.MAX_HEALTH);
        double health = data.hearts * PvpMod.config.hearts.healthPerHeart;
        if (attribute.getBaseValue() != health) attribute.setBaseValue(health);
        if (p.getHealth() > p.getMaxHealth()) p.setHealth(p.getMaxHealth());
    }

    /** Refuse toute valeur hors limites. */
    static void set(String id, int hearts) {
        int min = PvpMod.config.hearts.minimum, max = PvpMod.config.hearts.maximum;
        if (hearts < min || hearts > max)
            throw new IllegalArgumentException("Les cœurs doivent rester entre " + min + " et " + max + ".");
        PvpMod.rules.player(id).hearts = hearts;
        ServerPlayer p = PvpMod.online(id);
        if (p != null) apply(p);
    }
}
