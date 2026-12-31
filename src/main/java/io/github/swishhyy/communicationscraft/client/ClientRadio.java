package io.github.swishhyy.communicationscraft.client;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;
import io.github.swishhyy.communicationscraft.CommunicationsCraft;
import io.github.swishhyy.communicationscraft.Config;
import io.github.swishhyy.communicationscraft.block.RadioReceiverBlockEntity;
import io.github.swishhyy.communicationscraft.network.ReceiverState;
import io.github.swishhyy.communicationscraft.network.TrackChunk;
import io.github.swishhyy.communicationscraft.network.TrackRequest;
import io.github.swishhyy.communicationscraft.radio.Playlist;
import io.github.swishhyy.communicationscraft.radio.RadioClock;
import io.github.swishhyy.communicationscraft.radio.Track;
import javax.sound.sampled.AudioFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.network.PacketDistributor;

/** Plays what nearby receivers pick up, in step with the server's clock. */
public final class ClientRadio {
    /** Below this, a restart would be more annoying than the drift. */
    private static final long MAX_DRIFT_MS = 1500;
    private static final long STATE_TIMEOUT_MS = 3000;
    private static final long TRACK_TAIL_MS = 2000;
    /** Weaker signals get static mixed in. */
    private static final float CLEAR_SIGNAL = 0.25F;
    private static final String STATIC = "static";

    private static final class Receiver {
        ReceiverState state;
        long updated;
        /** Hash of the playing track, STATIC, or null for silence. */
        String playing;
        long startedAt;
        RadioSound sound;

        void silence() {
            if (sound != null) sound.end();
            sound = null;
            playing = null;
        }
    }

    private static final RadioClock CLOCK = new RadioClock(0, Long.MAX_VALUE);
    private static final Map<BlockPos, Receiver> RECEIVERS = new HashMap<>();
    /** Files that are not real audio. Written by decoder threads. */
    private static final Set<String> UNPLAYABLE = ConcurrentHashMap.newKeySet();
    private static final TrackCache CACHE = new TrackCache(
            Minecraft.getInstance().gameDirectory.toPath().resolve("communicationscraft-cache"),
            hash -> PacketDistributor.sendToServer(new TrackRequest(hash)));

    private ClientRadio() {}

    public static void onState(ReceiverState state) {
        if (receiver(state.pos()).isEmpty()) return;
        Receiver receiver = RECEIVERS.computeIfAbsent(state.pos(), pos -> new Receiver());
        receiver.state = state;
        receiver.updated = CLOCK.now();
        if (state.station().isEmpty()) {
            play(receiver, STATIC, 0, Long.MAX_VALUE, () -> new RadioStream(new PcmSource.Static(), () -> 0, 0));
        } else if (state.slot().isPresent()) {
            playTrack(receiver, state.slot().get());
        } else {
            receiver.silence();
        }
    }

    private static void playTrack(Receiver receiver, Playlist.Slot slot) {
        Track track = slot.track();
        Optional<Path> file = fetch(track);
        if (file.isEmpty()) {
            receiver.silence();
            return;
        }
        fetch(slot.next());
        long startedAt = CLOCK.now() - slot.positionMs();
        LongSupplier position = () -> CLOCK.now() - startedAt;
        float noise = Math.max(0, 1 - receiver.state.signal() / CLEAR_SIGNAL) * 0.5F;
        play(receiver, track.hash(), startedAt, track.durationMs() - slot.positionMs(), () -> {
            CACHE.touch(file.get(), System.currentTimeMillis());
            return new RadioStream(PcmSource.open(track.format(), file.get()), position, noise);
        });
    }

    /** @return the file, or empty while it still has to be downloaded or if it cannot be played */
    private static Optional<Path> fetch(Track track) {
        if (UNPLAYABLE.contains(track.hash()) || track.size() > Config.MAX_TRACK_MEGABYTES.get() * 1024L * 1024L) {
            return Optional.empty();
        }
        Optional<Path> file = CACHE.find(track);
        if (file.isEmpty()) CACHE.fetch(track, CLOCK.now());
        return file;
    }

    private interface StreamOpener {
        AudioStream open() throws IOException;
    }

    /** Stands in for a file that turned out to be unplayable. */
    private record EmptyStream() implements AudioStream {
        @Override
        public AudioFormat getFormat() {
            return new AudioFormat(22050, 16, 1, true, false);
        }

        @Override
        public ByteBuffer read(int size) {
            return null;
        }

        @Override
        public void close() {}
    }

    private static void play(Receiver receiver, String what, long startedAt, long remainingMs, StreamOpener opener) {
        boolean same = what.equals(receiver.playing) && Math.abs(startedAt - receiver.startedAt) < MAX_DRIFT_MS;
        // The sound can also stop by itself, for example when the player reloads resource packs.
        boolean active = receiver.sound != null && Minecraft.getInstance().getSoundManager().isActive(receiver.sound);
        if (same && active || remainingMs < TRACK_TAIL_MS) return;
        receiver.silence();
        receiver.playing = what;
        receiver.startedAt = startedAt;
        BlockPos pos = receiver.state.pos();
        receiver.sound = new RadioSound(pos, () -> {
            try {
                return opener.open();
            } catch (IOException e) {
                CommunicationsCraft.LOGGER.warn("Could not play {}", what, e);
                UNPLAYABLE.add(what);
                return new EmptyStream();
            }
        }, () -> receiver(pos).map(r -> r.volume() / 100.0).orElse(0.0));
        Minecraft.getInstance().getSoundManager().play(receiver.sound);
    }

    public static void onChunk(TrackChunk chunk) {
        CACHE.receive(chunk.hash(), chunk.data(), Config.CLIENT_CACHE_MEGABYTES.get() * 1024L * 1024L, CLOCK.now());
    }

    static void tick() {
        CLOCK.advance(System.nanoTime() / 1_000_000, Minecraft.getInstance().isPaused());
        RECEIVERS.entrySet().removeIf(entry -> {
            boolean gone = receiver(entry.getKey()).isEmpty() || CLOCK.now() - entry.getValue().updated > STATE_TIMEOUT_MS;
            if (gone) entry.getValue().silence();
            return gone;
        });
    }

    static void reset() {
        RECEIVERS.values().forEach(Receiver::silence);
        RECEIVERS.clear();
        CACHE.cancel();
    }

    /** Last thing a receiver picked up, for its screen. */
    static Optional<ReceiverState> state(BlockPos pos) {
        return Optional.ofNullable(RECEIVERS.get(pos)).map(r -> r.state);
    }

    /** Whether music, not static, is playing at a receiver. */
    static boolean isPlayingMusic(BlockPos pos) {
        Receiver r = RECEIVERS.get(pos);
        return r != null && r.sound != null && !STATIC.equals(r.playing)
                && Minecraft.getInstance().getSoundManager().isActive(r.sound);
    }

    private static Optional<RadioReceiverBlockEntity> receiver(BlockPos pos) {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.level != null && minecraft.level.getBlockEntity(pos) instanceof RadioReceiverBlockEntity r && r.isOn()
                ? Optional.of(r) : Optional.empty();
    }
}
