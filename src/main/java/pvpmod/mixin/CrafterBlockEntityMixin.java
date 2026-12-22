package pvpmod.mixin;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.CrafterBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import pvpmod.Hooks;

/** Un hopper ne peut pas glisser un fragment dans un crafter. */
@Mixin(CrafterBlockEntity.class)
public abstract class CrafterBlockEntityMixin {
    @Inject(method = "canPlaceItem", at = @At("HEAD"), cancellable = true)
    private void pvpmod$canPlaceItemHead(int slot, ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (!Hooks.crafterAccepts(stack)) cir.setReturnValue(false);
    }
}
