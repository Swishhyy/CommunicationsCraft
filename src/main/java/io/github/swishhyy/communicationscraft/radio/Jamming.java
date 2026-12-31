package io.github.swishhyy.communicationscraft.radio;

import io.github.swishhyy.communicationscraft.Config;
import io.github.swishhyy.communicationscraft.block.JammerBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

public final class Jamming {
    private Jamming() {}

    /** Whether a running jammer blocks every radio signal at a place. */
    public static boolean isJammed(Level level, BlockPos at) {
        if (!Config.JAMMER_ENABLED.get()) return false;
        double radius = Config.JAMMER_RADIUS.get();
        return RadioServer.devices(JammerBlockEntity.class)
                .anyMatch(j -> j.getLevel() == level && j.isRunning() && j.getBlockPos().distSqr(at) <= radius * radius);
    }
}
