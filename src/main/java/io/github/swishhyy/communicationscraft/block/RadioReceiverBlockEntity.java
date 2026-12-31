package io.github.swishhyy.communicationscraft.block;

import java.util.Optional;
import io.github.swishhyy.communicationscraft.ModContent;
import io.github.swishhyy.communicationscraft.network.ReceiverState;
import io.github.swishhyy.communicationscraft.radio.Frequency;
import io.github.swishhyy.communicationscraft.radio.MusicLibrary;
import io.github.swishhyy.communicationscraft.radio.Playlist;
import io.github.swishhyy.communicationscraft.radio.RadioServer;
import io.github.swishhyy.communicationscraft.radio.TowerNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.network.PacketDistributor;

public final class RadioReceiverBlockEntity extends SyncedBlockEntity {
    /** Sound fades out over this distance. */
    public static final int HEARING_RANGE = 32;
    private static final int UPDATE_TICKS = 20;

    private int frequency = Frequency.DEFAULT;
    private int volume = 100;
    private Optional<TowerNetwork.Reception> reception = Optional.empty();
    private boolean retuned;

    public RadioReceiverBlockEntity(BlockPos pos, BlockState state) {
        super(ModContent.RADIO_RECEIVER_ENTITY.get(), pos, state);
    }

    void serverTick() {
        if (retuned || isOn() && (level.getGameTime() + worldPosition.hashCode()) % UPDATE_TICKS == 0) {
            retuned = false;
            update();
        }
    }

    /** Finds the station again and tells nearby players what to play and from which position. */
    private void update() {
        ServerLevel server = (ServerLevel) level;
        reception = isOn() ? TowerNetwork.get(server).find(frequency, worldPosition) : Optional.empty();
        if (!isOn()) return;
        ReceiverState state = null;
        double range = HEARING_RANGE + 8;
        for (ServerPlayer player : server.players()) {
            if (player.distanceToSqr(worldPosition.getCenter()) > range * range) continue;
            // Bots of other mods sit in the player list without a client, and sending to them would crash.
            if (!player.connection.hasChannel(ReceiverState.TYPE)) continue;
            if (state == null) state = state();
            PacketDistributor.sendToPlayer(player, state);
        }
    }

    public ReceiverState state() {
        if (reception.isEmpty()) return new ReceiverState(worldPosition, "", 0, false, Optional.empty());
        TowerNetwork.Station station = reception.get().station();
        boolean live = RadioServer.isLive(level, station.pos());
        Optional<Playlist.Slot> slot =
                live ? Optional.empty() : MusicLibrary.playlist().at(station.pos().asLong(), RadioServer.clock().now());
        return new ReceiverState(worldPosition, station.name(), reception.get().signal(), live, slot);
    }

    public void configure(int frequency, int volume, boolean on) {
        this.frequency = Frequency.clamp(frequency);
        this.volume = Math.clamp(volume, 0, 100);
        if (on != isOn()) level.setBlockAndUpdate(worldPosition, getBlockState().setValue(BlockStateProperties.LIT, on));
        sync();
        // Next tick, so that clients already have the new block state when they get the station.
        retuned = true;
    }

    /** The station this receiver plays right now. */
    public Optional<TowerNetwork.Reception> reception() {
        return isOn() ? reception : Optional.empty();
    }

    public boolean isOn() {
        return getBlockState().getValue(BlockStateProperties.LIT);
    }

    public int frequency() {
        return frequency;
    }

    public int volume() {
        return volume;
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

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("frequency", frequency);
        tag.putInt("volume", volume);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        frequency = Frequency.clamp(tag.getInt("frequency"));
        volume = Math.clamp(tag.getInt("volume"), 0, 100);
    }
}
