package io.github.swishhyy.communicationscraft.block;

import io.github.swishhyy.communicationscraft.ModContent;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/** Sends its redstone signal to every remote receiver with the same code under the same tower. */
public final class RemoteTransmitterBlockEntity extends CodedBlockEntity {
    public RemoteTransmitterBlockEntity(BlockPos pos, BlockState state) {
        super(ModContent.REMOTE_TRANSMITTER_ENTITY.get(), pos, state);
    }

    @Override
    void serverTick() {
        setLit(level.hasNeighborSignal(worldPosition));
    }

    boolean isSending(String code) {
        return isLit() && code().equals(code);
    }
}
