package pvpmod.mixin;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import pvpmod.Hooks;

/** Pas d'effet nocif au spawn. */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
    @Inject(method = "canBeAffected", at = @At("HEAD"), cancellable = true)
    private void pvpmod$canBeAffectedHead(MobEffectInstance effect, CallbackInfoReturnable<Boolean> cir) {
        if (Hooks.blocksEffect((LivingEntity) (Object) this, effect)) cir.setReturnValue(false);
    }
}
