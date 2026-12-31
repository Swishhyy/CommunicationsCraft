package io.github.swishhyy.communicationscraft.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * AE2 drains a terminal by distance, which would empty it within seconds under a tall tower. The drain
 * stops growing at about the longest range AE2 has by itself.
 */
@Pseudo
@Mixin(targets = "appeng.helpers.WirelessTerminalMenuHost", remap = false)
abstract class WirelessTerminalMixin {
    private static final double communicationscraft$MAX_DRAIN = 512;

    @Inject(method = "getPowerDrainPerTick", at = @At("RETURN"), cancellable = true)
    private void communicationscraft$capDrain(CallbackInfoReturnable<Double> drain) {
        if (drain.getReturnValue() > communicationscraft$MAX_DRAIN) drain.setReturnValue(communicationscraft$MAX_DRAIN);
    }
}
