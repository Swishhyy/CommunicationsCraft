package io.github.swishhyy.communicationscraft.block;

import java.util.Optional;
import io.github.swishhyy.communicationscraft.network.ReceiverState;
import io.github.swishhyy.communicationscraft.radio.Frequency;
import io.github.swishhyy.communicationscraft.radio.MusicLibrary;
import io.github.swishhyy.communicationscraft.radio.RadioServer;
import io.github.swishhyy.communicationscraft.radio.StationLinks;
import io.github.swishhyy.communicationscraft.radio.TowerNetwork;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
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
            if (reception.isPresent()) warn(player, reception.get().station());
        }
    }

    /** Shows the text of an emergency broadcast to someone who hears it. */
    public static void warn(ServerPlayer player, TowerNetwork.Station station) {
        if (station.emergency().isEmpty()) return;
        player.displayClientMessage(Component.translatable("communicationscraft.emergency", station.emergency())
                .withStyle(ChatFormatting.RED, ChatFormatting.BOLD), true);
    }

    /** Tells nearby players next tick, so that clients already have the new block state by then. */
    final void updateSoon() {
        sync();
        updateNow = true;
    }

    public ReceiverState state() {
        return describe((ServerLevel) level, worldPosition, reception);
    }

    public static ReceiverState describe(ServerLevel level, BlockPos pos, Optional<TowerNetwork.Reception> reception) {
        if (reception.isEmpty()) return new ReceiverState(pos, "", 0, false, false, Optional.empty());
        TowerNetwork.Station station = reception.get().station();
        boolean live = RadioServer.isLive(level, station.pos());
        return new ReceiverState(pos, station.emergency().isEmpty() ? station.name() : station.emergency(), reception.get().signal(), Frequency.isAm(station.frequency()),
                live, live ? Optional.empty() : MusicLibrary.slot(StationLinks.source(level, station)));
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
