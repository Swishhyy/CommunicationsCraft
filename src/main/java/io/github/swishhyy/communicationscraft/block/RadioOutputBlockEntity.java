package io.github.swishhyy.communicationscraft.block;

import java.util.Optional;
import io.github.swishhyy.communicationscraft.network.ReceiverState;
import io.github.swishhyy.communicationscraft.radio.Frequency;
import io.github.swishhyy.communicationscraft.radio.MusicLibrary;
import io.github.swishhyy.communicationscraft.radio.RadioServer;
import io.github.swishhyy.communicationscraft.radio.TowerNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.network.PacketDistributor;

/** Anything that plays a station to the players around it. */
public abstract class RadioOutputBlockEntity extends DeviceBlockEntity {
    private static final int UPDATE_TICKS = 20;

    protected int volume = 100;
    private Optional<TowerNetwork.Reception> reception = Optional.empty();
    private boolean updateNow;

    RadioOutputBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    /** Sound fades out over this distance. */
    public abstract int hearingRange();

    /** Finds the station this should play. */
    abstract Optional<TowerNetwork.Reception> receive();

    @Override
    void serverTick() {
        if (!updateNow && !(isOn() && every(UPDATE_TICKS))) return;
        updateNow = false;
        reception = isOn() ? receive() : Optional.empty();
        if (!isOn()) return;
        ReceiverState state = null;
        double range = hearingRange() + 8;
        for (ServerPlayer player : ((ServerLevel) level).players()) {
            if (player.distanceToSqr(worldPosition.getCenter()) > range * range) continue;
            // Bots of other mods sit in the player list without a client, and sending to them would crash.
            if (!player.connection.hasChannel(ReceiverState.TYPE)) continue;
            if (state == null) state = state();
            PacketDistributor.sendToPlayer(player, state);
        }
    }

    /** Tells nearby players next tick, so that clients already have the new block state by then. */
    final void updateSoon() {
        sync();
        updateNow = true;
    }

    public ReceiverState state() {
        if (reception.isEmpty()) return new ReceiverState(worldPosition, "", 0, false, false, Optional.empty());
        TowerNetwork.Station station = reception.get().station();
        boolean live = RadioServer.isLive(level, station.pos());
        return new ReceiverState(worldPosition, station.name(), reception.get().signal(), Frequency.isAm(station.frequency()),
                live, live ? Optional.empty() : MusicLibrary.slot(station));
    }

    /** The station this plays right now. */
    public Optional<TowerNetwork.Reception> reception() {
        return isOn() ? reception : Optional.empty();
    }

    public boolean isOn() {
        return isLit();
    }

    public int volume() {
        return volume;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("volume", volume);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        volume = Math.clamp(tag.getInt("volume"), 0, 100);
    }
}
