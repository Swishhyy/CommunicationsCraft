package io.github.swishhyy.communicationscraft.block;

import io.github.swishhyy.communicationscraft.radio.RadioServer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Base of every machine except the tower and the generator. Loaded ones are listed in {@link RadioServer}. */
public abstract class DeviceBlockEntity extends SyncedBlockEntity {
    DeviceBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    void serverTick() {}

    /** Used with an empty hand or an item that did nothing. Runs on both sides. */
    void use(Player player) {}

    /** Runs on both sides. @return whether the item did something */
    boolean useItem(ItemStack stack, Player player) {
        return false;
    }

    void removedFromWorld() {}

    protected final boolean isLit() {
        return getBlockState().getValue(BlockStateProperties.LIT);
    }

    protected final void setLit(boolean lit) {
        if (lit != isLit()) level.setBlockAndUpdate(worldPosition, getBlockState().setValue(BlockStateProperties.LIT, lit));
    }

    /** True once every so many ticks, at a different time for each machine. */
    protected final boolean every(int ticks) {
        return Math.floorMod(level.getGameTime() + worldPosition.hashCode(), ticks) == 0;
    }

    @Override
    public void onLoad() {
        super.onLoad();
        RadioServer.addDevice(this);
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        RadioServer.removeDevice(this);
    }
}
