package io.github.swishhyy.communicationscraft.block;

import java.util.Optional;
import io.github.swishhyy.communicationscraft.ModContent;
import io.github.swishhyy.communicationscraft.client.ClientHooks;
import io.github.swishhyy.communicationscraft.radio.Frequency;
import io.github.swishhyy.communicationscraft.radio.TowerNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;

public final class RadioReceiverBlockEntity extends RadioOutputBlockEntity {
    private int frequency = Frequency.DEFAULT;
    /** Empty until the first tick, so that loading a powered receiver does not retune it. */
    private Optional<Boolean> powered = Optional.empty();

    public RadioReceiverBlockEntity(BlockPos pos, BlockState state) {
        super(ModContent.RADIO_RECEIVER_ENTITY.get(), pos, state);
    }

    @Override
    public int hearingRange() {
        return 32;
    }

    @Override
    Optional<TowerNetwork.Reception> receive() {
        return TowerNetwork.get((ServerLevel) level).find(frequency, worldPosition);
    }

    /** A redstone pulse tunes to the next station up. */
    @Override
    void serverTick() {
        boolean signal = level.hasNeighborSignal(worldPosition);
        if (signal && powered.filter(was -> !was).isPresent()) {
            TowerNetwork.get((ServerLevel) level).next(frequency, worldPosition).ifPresent(next -> {
                frequency = next;
                updateSoon();
            });
        }
        powered = Optional.of(signal);
        super.serverTick();
    }

    @Override
    void use(Player player) {
        if (level.isClientSide) ClientHooks.openReceiverScreen(worldPosition);
    }

    public void configure(int frequency, int volume, boolean on) {
        this.frequency = Frequency.clamp(frequency);
        this.volume = Math.clamp(volume, 0, 100);
        setLit(on);
        updateSoon();
    }

    public int frequency() {
        return frequency;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("frequency", frequency);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        frequency = Frequency.clamp(tag.getInt("frequency"));
    }
}
