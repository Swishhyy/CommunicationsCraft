package io.github.swishhyy.communicationscraft.block;

import io.github.swishhyy.communicationscraft.ModContent;
import io.github.swishhyy.communicationscraft.radio.Alerts;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Pages everyone with its code when it gets a redstone signal. LIT means it has one. Wired to a tower, it also
 * takes over every radio in range for as long as the signal lasts.
 */
public final class AlertSensorBlockEntity extends CodedBlockEntity {
    private static final int COOLDOWN = 100;
    private long quietUntil;

    public AlertSensorBlockEntity(BlockPos pos, BlockState state) {
        super(ModContent.ALERT_SENSOR_ENTITY.get(), pos, state);
    }

    @Override
    public boolean hasMessage() {
        return true;
    }

    @Override
    void serverTick() {
        boolean powered = level.hasNeighborSignal(worldPosition);
        if (powered && !isLit() && level.getGameTime() >= quietUntil) {
            quietUntil = level.getGameTime() + COOLDOWN;
            Alerts.page((ServerLevel) level, worldPosition, code(), message());
        }
        setLit(powered);
        if (powered && every(10)) {
            CableNetwork.findBase(level, worldPosition).filter(TowerBaseBlockEntity::onAir)
                    .ifPresent(base -> base.broadcastEmergency(message().isEmpty() ? "Emergency" : message()));
        }
    }
}
