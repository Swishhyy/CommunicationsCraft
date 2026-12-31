package io.github.swishhyy.communicationscraft.world;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import io.github.swishhyy.communicationscraft.Config;
import io.github.swishhyy.communicationscraft.block.TowerBaseBlockEntity;
import io.github.swishhyy.communicationscraft.radio.AudioFormatType;
import io.github.swishhyy.communicationscraft.radio.AudioProbe;
import io.github.swishhyy.communicationscraft.radio.Frequency;
import io.github.swishhyy.communicationscraft.radio.Morse;
import io.github.swishhyy.communicationscraft.radio.MusicLibrary;
import io.github.swishhyy.communicationscraft.radio.TowerNetwork;
import io.github.swishhyy.communicationscraft.radio.Track;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.event.level.ChunkEvent;

/**
 * Old towers in the overworld that still repeat a message with their own position. Where they are follows
 * from the seed, so their signal works before anyone has loaded the place.
 */
public final class AbandonedTowers {
    public static final UUID OWNER = UUID.nameUUIDFromBytes("communicationscraft:abandoned".getBytes(StandardCharsets.UTF_8));
    private static final int RANGE = 1500;
    private static final int MAX_SIGNALS = 32;

    /** @param id never 0 */
    public record Site(long id, BlockPos pos, int frequency) {
        public String message() {
            return "SOS X " + pos.getX() + " Z " + pos.getZ();
        }
    }

    private record Signal(Track track, byte[] wav) {}

    /** The sounds of the towers heard last. Server thread only. */
    private static final Map<Long, Signal> SIGNALS = new LinkedHashMap<>(16, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, Signal> eldest) {
            return size() > MAX_SIGNALS;
        }
    };

    private AbandonedTowers() {}

    /** The only site in a square of spacing by spacing chunks. */
    static Site site(long seed, int spacing, int regionX, int regionZ) {
        Random random = new Random(seed ^ regionX * 341_873_128_712L + regionZ * 132_897_987_541L + 0x7261_6469_6FL);
        int x = regionX * spacing + random.nextInt(spacing);
        int z = regionZ * spacing + random.nextInt(spacing);
        int frequency = Frequency.MIN + random.nextInt(Frequency.MAX - Frequency.MIN + 1);
        return new Site(ChunkPos.asLong(x, z) ^ Long.MIN_VALUE, new BlockPos((x << 4) + 8, 0, (z << 4) + 8), frequency);
    }

    /** The site in a chunk, if it has one. */
    static Optional<Site> in(ServerLevel level, ChunkPos chunk) {
        if (!Config.ABANDONED_TOWERS.get() || level.dimension() != Level.OVERWORLD) return Optional.empty();
        int spacing = Config.ABANDONED_SPACING.get();
        Site site = site(level.getSeed(), spacing, Math.floorDiv(chunk.x, spacing), Math.floorDiv(chunk.z, spacing));
        return new ChunkPos(site.pos).equals(chunk) ? Optional.of(site) : Optional.empty();
    }

    /** Every site that can be heard at a place. */
    public static Stream<TowerNetwork.Station> near(ServerLevel level, BlockPos at, Set<Long> silenced) {
        return sites(level, at).filter(site -> !silenced.contains(site.id)).map(AbandonedTowers::station)
                .filter(station -> station.distance(at) < RANGE);
    }

    static Stream<Site> sites(ServerLevel level, BlockPos at) {
        if (!Config.ABANDONED_TOWERS.get() || level.dimension() != Level.OVERWORLD) return Stream.empty();
        int spacing = Config.ABANDONED_SPACING.get();
        int side = spacing * 16;
        long seed = level.getSeed();
        return IntStream.rangeClosed(Math.floorDiv(at.getX() - RANGE, side), Math.floorDiv(at.getX() + RANGE, side)).boxed()
                .flatMap(x -> IntStream.rangeClosed(Math.floorDiv(at.getZ() - RANGE, side), Math.floorDiv(at.getZ() + RANGE, side))
                        .mapToObj(z -> site(seed, spacing, x, z)));
    }

    private static TowerNetwork.Station station(Site site) {
        return new TowerNetwork.Station(site.pos, "SOS", site.frequency, RANGE, true, OWNER, false, Map.of(),
                List.of(signal(site).track), 0);
    }

    private static Signal signal(Site site) {
        Signal known = SIGNALS.get(site.id);
        if (known != null && known.track.title().equals(site.message())) return known;
        byte[] wav = Morse.wav(site.message());
        try {
            Signal signal = new Signal(new Track(HexFormat.of().formatHex(MusicLibrary.sha256().digest(wav)), site.message(),
                    AudioFormatType.WAV, wav.length, AudioProbe.durationMs(AudioFormatType.WAV, wav)), wav);
            SIGNALS.put(site.id, signal);
            return signal;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The file of a signal that a client was told about. */
    public static Optional<byte[]> signal(String hash) {
        return SIGNALS.values().stream().filter(signal -> signal.track.hash().equals(hash)).map(Signal::wav).findFirst();
    }

    /** Chunks from before the mod have no tower, so their signal would lead nowhere. */
    public static void chunkLoaded(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getChunk() instanceof LevelChunk chunk)) return;
        in(level, chunk.getPos()).ifPresent(site -> {
            if (chunk.getBlockEntities().values().stream().noneMatch(TowerBaseBlockEntity.class::isInstance)) {
                // Not during the event, because loading saved data there can load chunks again.
                level.getServer().execute(() -> TowerNetwork.get(level).silence(site.id));
            }
        });
    }
}
