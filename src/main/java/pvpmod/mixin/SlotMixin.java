package pvpmod.mixin;

import net.minecraft.world.Container;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import pvpmod.Hooks;

/** Fragments interdits dans l'Ender Chest et les grilles de craft (clic, Maj+clic, touches 1-9). */
@Mixin(Slot.class)
public abstract class SlotMixin {
    @Shadow @Final public Container container;

    @Inject(method = "mayPlace", at = @At("HEAD"), cancellable = true)
    private void pvpmod$fragments(ItemStack stack, CallbackInfoReturnable<Boolean> cir) {
        if (!Hooks.slotAccepts(container, stack)) cir.setReturnValue(false);
    }
}
