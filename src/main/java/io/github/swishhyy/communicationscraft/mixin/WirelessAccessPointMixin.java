package io.github.swishhyy.communicationscraft.mixin;

import io.github.swishhyy.communicationscraft.block.CableNetwork;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** An AE2 access point wired to a tower with a range module reaches as far as that module. Skipped without AE2. */
@Pseudo
@Mixin(targets = "appeng.blockentity.networking.WirelessAccessPointBlockEntity", remap = false)
abstract class WirelessAccessPointMixin {
    @Inject(method = "getRange", at = @At("RETURN"), cancellable = true)
    private void communicationscraft$towerRange(CallbackInfoReturnable<Double> range) {
        int tower = CableNetwork.accessPointRange((BlockEntity) (Object) this);
        if (tower > range.getReturnValue()) range.setReturnValue((double) tower);
    }
}
