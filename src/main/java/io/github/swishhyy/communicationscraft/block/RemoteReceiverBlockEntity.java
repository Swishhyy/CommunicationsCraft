package io.github.swishhyy.communicationscraft.block;

import io.github.swishhyy.communicationscraft.ModContent;
import io.github.swishhyy.communicationscraft.radio.RadioServer;
import io.github.swishhyy.communicationscraft.radio.TowerModule;
import io.github.swishhyy.communicationscraft.radio.TowerNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/** Gives a redstone signal while a transmitter or handheld remote with its code is on. */
public final class RemoteReceiverBlockEntity extends CodedBlockEntity {
    private static final int CHECK_TICKS = 4;

    public RemoteReceiverBlockEntity(BlockPos pos, BlockState state) {
        super(ModContent.REMOTE_RECEIVER_ENTITY.get(), pos, state);
    }

    @Override
    void serverTick() {
        if (every(CHECK_TICKS)) setLit(!code().isEmpty() && isTriggered());
    }

    private boolean isTriggered() {
        TowerNetwork network = TowerNetwork.get((ServerLevel) level);
        return network.isRemoteOn(code()) && network.covering(TowerModule.REMOTE, worldPosition).isPresent()
                || RadioServer.devices(RemoteTransmitterBlockEntity.class).anyMatch(sender -> sender.getLevel() == level
                && sender.isSending(code()) && network.connects(TowerModule.REMOTE, worldPosition, sender.getBlockPos()));
    }
}
