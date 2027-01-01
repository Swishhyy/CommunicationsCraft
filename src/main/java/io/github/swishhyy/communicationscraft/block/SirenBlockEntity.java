package io.github.swishhyy.communicationscraft.block;

import io.github.swishhyy.communicationscraft.ModContent;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.block.state.BlockState;

/** Wails while it has a redstone signal, and for a while when an alert with its code goes out. */
public final class SirenBlockEntity extends CodedBlockEntity {
    private static final int ALERT_TICKS = 200;
    private static final int NOTE_TICKS = 10;
    /** The game carries a sound 16 blocks for each step. */
    private static final float VOLUME = 6;

    private long soundUntil;

    public SirenBlockEntity(BlockPos pos, BlockState state) {
        super(ModContent.SIREN_ENTITY.get(), pos, state);
    }

    public void sound() {
        soundUntil = level.getGameTime() + ALERT_TICKS;
    }

    @Override
    void serverTick() {
        setLit(level.hasNeighborSignal(worldPosition) || level.getGameTime() < soundUntil);
        long time = level.getGameTime();
        if (isLit() && time % NOTE_TICKS == 0) {
            level.playSound(null, worldPosition, SoundEvents.NOTE_BLOCK_BIT.value(), SoundSource.BLOCKS, VOLUME,
                    time % (2 * NOTE_TICKS) == 0 ? 0.9F : 1.35F);
        }
    }
}
