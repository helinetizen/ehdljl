package pvpmod.mixin;

import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pvpmod.Hooks;

/** Les explosions ne détruisent pas les zones protégées. */
@Mixin(Explosion.class)
public abstract class ExplosionMixin {
    @Shadow @Final private Level level;

    @Inject(method = "explode", at = @At("TAIL"))
    private void pvpmod$explodeTail(CallbackInfo ci) {
        Hooks.filterExplosion(level, ((Explosion) (Object) this).getToBlow());
    }
}
