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
import io.github.swishhyy.communicationscraft.block.RadioOutputBlockEntity;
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
    private static final float AM_NOISE = 0.15F;
    private static final long IN_EAR_TIMEOUT_MS = 20_000;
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

    private static Track inEar;
    private static long inEarSince;
    private static RadioSound inEarSound;

    private ClientRadio() {}

    public static void onState(ReceiverState state) {
        if (!isThere(state.pos())) return;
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
        float noise = Math.max(receiver.state.am() ? AM_NOISE : 0, (1 - receiver.state.signal() / CLEAR_SIGNAL) * 0.5F);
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
        boolean vehicle = pos.equals(ReceiverState.VEHICLE);
        receiver.sound = new RadioSound(vehicle ? null : pos, receiver(pos).map(RadioOutputBlockEntity::hearingRange).orElse(1),
                () -> openOrSilence(what, opener), () -> vehicle ? 1 : receiver(pos).map(r -> r.volume() / 100.0).orElse(0.0));
        Minecraft.getInstance().getSoundManager().play(receiver.sound);
    }

    private static AudioStream openOrSilence(String what, StreamOpener opener) {
        try {
            return opener.open();
        } catch (IOException e) {
            CommunicationsCraft.LOGGER.warn("Could not play {}", what, e);
            UNPLAYABLE.add(what);
            return new EmptyStream();
        }
    }

    /** Plays a voicemail for this player only, as soon as it is downloaded. */
    static void playInEar(Track track) {
        inEar = track;
        inEarSince = CLOCK.now();
    }

    private static void tickInEar() {
        if (inEar == null) return;
        Track track = inEar;
        Optional<Path> file = fetch(track);
        if (file.isEmpty()) {
            if (CLOCK.now() - inEarSince > IN_EAR_TIMEOUT_MS) inEar = null;
            return;
        }
        inEar = null;
        if (inEarSound != null) inEarSound.end();
        inEarSound = new RadioSound(null, 1, () -> openOrSilence(track.hash(),
                () -> new RadioStream(PcmSource.open(track.format(), file.get()), () -> 0, 0)), () -> 1);
        Minecraft.getInstance().getSoundManager().play(inEarSound);
    }

    public static void onChunk(TrackChunk chunk) {
        CACHE.receive(chunk.hash(), chunk.data(), Config.CLIENT_CACHE_MEGABYTES.get() * 1024L * 1024L, CLOCK.now());
    }

    static void tick() {
        CLOCK.advance(System.nanoTime() / 1_000_000, Minecraft.getInstance().isPaused());
        tickInEar();
        RECEIVERS.entrySet().removeIf(entry -> {
            boolean gone = !isThere(entry.getKey()) || CLOCK.now() - entry.getValue().updated > STATE_TIMEOUT_MS;
            if (gone) entry.getValue().silence();
            return gone;
        });
    }

    static void reset() {
        RECEIVERS.values().forEach(Receiver::silence);
        RECEIVERS.clear();
        inEar = null;
        if (inEarSound != null) inEarSound.end();
        inEarSound = null;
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

    private static boolean isThere(BlockPos pos) {
        Minecraft minecraft = Minecraft.getInstance();
        return pos.equals(ReceiverState.VEHICLE) ? minecraft.player != null && minecraft.player.isPassenger() : receiver(pos).isPresent();
    }

    private static Optional<RadioOutputBlockEntity> receiver(BlockPos pos) {
        Minecraft minecraft = Minecraft.getInstance();
        return minecraft.level != null && minecraft.level.getBlockEntity(pos) instanceof RadioOutputBlockEntity r && r.isOn()
                ? Optional.of(r) : Optional.empty();
    }
}
