package pvpmod.mixin;

import com.mojang.brigadier.ParseResults;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import pvpmod.Hooks;

/** Bloque les commandes de téléportation en combat. */
@Mixin(Commands.class)
public abstract class CommandsMixin {
    @Inject(method = "performCommand", at = @At("HEAD"), cancellable = true)
    private void pvpmod$performCommandHead(ParseResults<CommandSourceStack> results, String command, CallbackInfo ci) {
        if (!Hooks.allowCommand(results)) ci.cancel();
    }

    @Inject(method = "performCommand", at = @At("RETURN"))
    private void pvpmod$performCommandReturn(ParseResults<CommandSourceStack> results, String command, CallbackInfo ci) {
        Hooks.afterCommand();
    }
}
