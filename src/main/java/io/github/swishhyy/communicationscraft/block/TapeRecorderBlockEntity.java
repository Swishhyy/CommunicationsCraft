package io.github.swishhyy.communicationscraft.block;

import java.util.Optional;
import java.util.UUID;
import io.github.swishhyy.communicationscraft.Config;
import io.github.swishhyy.communicationscraft.ModContent;
import io.github.swishhyy.communicationscraft.network.ReceiverState;
import io.github.swishhyy.communicationscraft.radio.Playlist;
import io.github.swishhyy.communicationscraft.radio.RadioServer;
import io.github.swishhyy.communicationscraft.radio.TowerNetwork;
import io.github.swishhyy.communicationscraft.radio.Track;
import io.github.swishhyy.communicationscraft.radio.TrackStore;
import io.github.swishhyy.communicationscraft.radio.VoiceRecording;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/** Records nearby voices on a tape, and plays tapes back. LIT means recording or playing. */
public final class TapeRecorderBlockEntity extends RadioOutputBlockEntity {
    private ItemStack tape = ItemStack.EMPTY;
    private VoiceRecording recording;
    private String speaker = "";
    private UUID speakerId = Util.NIL_UUID;
    private long startedAt;

    public TapeRecorderBlockEntity(BlockPos pos, BlockState state) {
        super(ModContent.TAPE_RECORDER_ENTITY.get(), pos, state);
    }

    @Override
    public int hearingRange() {
        return 32;
    }

    @Override
    Optional<TowerNetwork.Reception> receive() {
        return Optional.empty();
    }

    private Optional<Track> track() {
        return Optional.ofNullable(tape.get(ModContent.TRACK.get()));
    }

    @Override
    public ReceiverState state() {
        Track track = track().orElseThrow();
        return new ReceiverState(worldPosition, track.title(), 1, false, false,
                Optional.of(new Playlist.Slot(track, RadioServer.clock().now() - startedAt, track)));
    }

    @Override
    public boolean isOn() {
        return isLit() && recording == null && track().isPresent();
    }

    public Optional<VoiceRecording> recording() {
        return Optional.ofNullable(recording);
    }

    @Override
    void serverTick() {
        // Neither a recording nor the position on a tape survives unloading.
        if (isLit() && startedAt == 0) stop();
        long elapsed = RadioServer.clock().now() - startedAt;
        if (recording != null) {
            if (elapsed >= recording.maxMs()) stop();
        } else if (isOn() && elapsed >= track().orElseThrow().durationMs()) {
            stop();
        }
        super.serverTick();
    }

    @Override
    boolean useItem(ItemStack stack, Player player) {
        if (!stack.is(ModContent.TAPE) || !tape.isEmpty()) return false;
        if (!level.isClientSide) {
            tape = stack.consumeAndReturn(1, player);
            sync();
            say(player, track().isPresent() ? "loaded" : "blank");
        }
        return true;
    }

    @Override
    void use(Player player) {
        if (level.isClientSide) return;
        if (isLit()) {
            boolean wasRecording = recording != null;
            boolean kept = stop();
            say(player, !wasRecording ? "stopped" : kept ? "saved" : "nothing_heard");
        } else if (tape.isEmpty()) {
            say(player, "empty");
        } else if (player.isSecondaryUseActive()) {
            player.getInventory().placeItemBackInInventory(tape);
            tape = ItemStack.EMPTY;
            sync();
        } else if (track().isPresent()) {
            start(player);
            updateSoon();
            say(player, "playing");
        } else if (!RadioServer.hasVoice()) {
            player.displayClientMessage(Component.translatable("communicationscraft.needs_voicechat"), true);
        } else {
            recording = new VoiceRecording(Config.RECORDING_SECONDS.get());
            start(player);
            say(player, "recording");
        }
    }

    private void start(Player player) {
        speaker = player.getGameProfile().getName();
        speakerId = player.getUUID();
        startedAt = RadioServer.clock().now();
        setLit(true);
    }

    /** @return whether a recording was put on the tape */
    private boolean stop() {
        Optional<byte[]> wav = recording == null ? Optional.empty() : recording.wav();
        recording = null;
        startedAt = 0;
        setLit(false);
        if (wav.isEmpty()) return false;
        String title = tape.has(DataComponents.CUSTOM_NAME) ? tape.getHoverName().getString()
                : Component.translatable("communicationscraft.tape.by", speaker).getString();
        Optional<Track> track = TrackStore.get(level.getServer()).addRecording(wav.get(), title, speakerId, speaker);
        track.ifPresent(t -> tape.set(ModContent.TRACK.get(), t));
        sync();
        return track.isPresent();
    }

    private static void say(Player player, String key) {
        player.displayClientMessage(Component.translatable("communicationscraft.recorder." + key,
                Config.RECORDING_SECONDS.get()), true);
    }

    @Override
    void removedFromWorld() {
        if (level.isClientSide) return;
        recording = null;
        Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), tape);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("tape", tape.saveOptional(registries));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        tape = ItemStack.parseOptional(registries, tag.getCompound("tape"));
    }
}
