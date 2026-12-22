package pvpmod.mixin;

import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Permet d'annuler la protection vanilla de 3 s après la réapparition. */
@Mixin(ServerPlayer.class)
public interface ServerPlayerAccessor {
    @Accessor("spawnInvulnerableTime")
    void pvpmod$setSpawnInvulnerableTime(int ticks);
}
