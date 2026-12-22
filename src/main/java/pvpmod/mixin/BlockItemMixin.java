package pvpmod.mixin;

import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import pvpmod.Hooks;

/** Pose de blocs au spawn et dans l'arène (Fabric API n'a pas cet événement). */
@Mixin(BlockItem.class)
public abstract class BlockItemMixin {
    @Inject(method = "place", at = @At("HEAD"), cancellable = true)
    private void pvpmod$placeHead(BlockPlaceContext context, CallbackInfoReturnable<InteractionResult> cir) {
        if (Hooks.blocksPlacement(context.getLevel(), context.getClickedPos(), context.getPlayer()))
            cir.setReturnValue(InteractionResult.FAIL);
    }
}
