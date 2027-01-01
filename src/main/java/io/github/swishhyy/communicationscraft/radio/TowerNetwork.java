package io.github.swishhyy.communicationscraft.radio;

import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import io.github.swishhyy.communicationscraft.world.AbandonedTowers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/** Every tower base of one dimension. Coverage is a distance check against this list. */
public final class TowerNetwork extends SavedData {
    private static final Factory<TowerNetwork> FACTORY = new Factory<>(TowerNetwork::new, TowerNetwork::load);
    private static final int MAX_REMOTES = 4096;
    private static final int LIGHTNING_RADIUS = 64;

    /**
     * @param modules range of each module on the mast
     * @param ads recordings played between songs
     * @param adEvery songs between two ads, 0 for never
     * @param beam where a directional dish points
     * @param emergency message that takes over all radios in range, or empty
     */
    public record Station(BlockPos pos, String name, int frequency, int range, boolean onAir, UUID owner, boolean keptLoaded,
                          Map<TowerModule, Integer> modules, List<Track> ads, int adEvery,
                          Optional<Direction> beam, String emergency) {
        /** Inside its beam a dish reaches this much farther than its range to the sides. */
        public static final int BEAM_FACTOR = 6;
        private static final double BEAM_COSINE = Math.cos(Math.toRadians(20));

        public double distance(BlockPos at) {
            return Math.hypot(pos.getX() - at.getX(), pos.getZ() - at.getZ());
        }

        /** 1 at the tower, 0 or less where it is not heard. */
        public float signal(BlockPos at) {
            double distance = distance(at);
            double reach = range;
            if (beam.isPresent()) {
                double along = (at.getX() - pos.getX()) * beam.get().getStepX() + (at.getZ() - pos.getZ()) * beam.get().getStepZ();
                if (along >= distance * BEAM_COSINE) reach *= BEAM_FACTOR;
            }
            return reach <= 0 ? 0 : (float) (1 - distance / reach);
        }

        public boolean has(TowerModule module) {
            return modules.containsKey(module);
        }

        Station offAir() {
            return new Station(pos, name, frequency, range, false, owner, keptLoaded, modules, ads, adEvery, beam, "");
        }

        public boolean covers(TowerModule module, BlockPos at) {
            return onAir && distance(at) < modules.getOrDefault(module, 0);
        }
    }

    /** @param signal 1 at the tower, 0 at the edge of its range */
    public record Reception(Station station, float signal) {}

    private final Map<BlockPos, Station> stations = new HashMap<>();
    /** Codes switched on with a handheld remote. */
    private final Set<String> remotes = new HashSet<>();
    /** Abandoned towers that were taken over or torn down. */
    private final Set<Long> silenced = new HashSet<>();
    private ServerLevel level;

    public static TowerNetwork get(ServerLevel level) {
        TowerNetwork network = level.getDataStorage().computeIfAbsent(FACTORY, "communicationscraft_towers");
        network.level = level;
        return network;
    }

    public static long countKeptLoaded(ServerLevel anyLevel, UUID owner) {
        long count = 0;
        for (ServerLevel level : anyLevel.getServer().getAllLevels()) {
            count += get(level).stations.values().stream().filter(s -> s.keptLoaded && s.owner.equals(owner)).count();
        }
        return count;
    }

    public void put(Station station) {
        if (!station.equals(stations.put(station.pos, station))) setDirty();
    }

    public void remove(BlockPos pos) {
        if (stations.remove(pos) != null) setDirty();
    }

    /** Called when a base unloads. It reports itself again once it ticks. */
    public void setOffAir(BlockPos pos) {
        Station s = stations.get(pos);
        if (s == null) return;
        put(s.offAir());
    }

    public Optional<Station> station(BlockPos pos) {
        return Optional.ofNullable(stations.get(pos));
    }

    public Stream<Station> onAir() {
        return stations.values().stream().filter(Station::onAir);
    }

    /** The strongest station on a frequency, or an emergency broadcast on any. Height differences do not count. */
    public Optional<Reception> find(int frequency, BlockPos at) {
        List<Reception> heard = heard(at);
        return heard.stream().filter(r -> !r.station.emergency.isEmpty()).findFirst()
                .or(() -> heard.stream().filter(r -> r.station.frequency == frequency).findFirst());
    }

    /** Every station that can be received at a place, strongest first. */
    public List<Reception> heard(BlockPos at) {
        if (Jamming.isJammed(level, at)) return List.of();
        return Stream.concat(onAir(), AbandonedTowers.near(level, at, silenced))
                .map(s -> new Reception(s, s.signal(at))).filter(r -> r.signal > 0)
                .sorted(Comparator.comparingDouble(Reception::signal).reversed()).toList();
    }

    /** The next frequency up with a station, starting over at the bottom. */
    public OptionalInt next(int frequency, BlockPos at) {
        int[] found = heard(at).stream().mapToInt(r -> r.station.frequency).sorted().toArray();
        OptionalInt higher = Arrays.stream(found).filter(f -> f > frequency).findFirst();
        return higher.isPresent() ? higher : Arrays.stream(found).findFirst();
    }

    /** A tower with a lightning rod close enough to catch a strike. */
    public Optional<Station> lightningRod(BlockPos strike) {
        return stations.values().stream().filter(s -> s.has(TowerModule.LIGHTNING) && s.distance(strike) <= LIGHTNING_RADIUS)
                .min(Comparator.comparingDouble(s -> s.distance(strike)));
    }

    /** The nearest tower that offers a module at a place. */
    public Optional<Station> covering(TowerModule module, BlockPos at) {
        if (Jamming.isJammed(level, at)) return Optional.empty();
        return onAir().filter(s -> s.covers(module, at)).min(Comparator.comparingDouble(s -> s.distance(at)));
    }

    /** Whether one tower offers a module at both places. */
    public boolean connects(TowerModule module, BlockPos a, BlockPos b) {
        return !Jamming.isJammed(level, a) && !Jamming.isJammed(level, b)
                && onAir().anyMatch(s -> s.covers(module, a) && s.covers(module, b));
    }

    /** @return the new state, or empty if there are too many codes */
    public Optional<Boolean> toggleRemote(String code) {
        if (!remotes.contains(code) && remotes.size() >= MAX_REMOTES) return Optional.empty();
        boolean on = !remotes.remove(code);
        if (on) remotes.add(code);
        setDirty();
        return Optional.of(on);
    }

    public boolean isRemoteOn(String code) {
        return remotes.contains(code);
    }

    public void silence(long abandonedTower) {
        if (silenced.add(abandonedTower)) setDirty();
    }

    private static TowerNetwork load(CompoundTag tag, HolderLookup.Provider registries) {
        TowerNetwork network = new TowerNetwork();
        for (Tag entry : tag.getList("stations", Tag.TAG_COMPOUND)) {
            CompoundTag s = (CompoundTag) entry;
            BlockPos pos = BlockPos.of(s.getLong("pos"));
            // Off air until the base is loaded and confirms it, which also brings back modules and ads.
            network.stations.put(pos, new Station(pos, s.getString("name"), s.getInt("frequency"), s.getInt("range"),
                    false, s.getUUID("owner"), s.getBoolean("kept_loaded"), Map.of(), List.of(), 0,
                    Optional.empty(), ""));
        }
        for (Tag code : tag.getList("remotes", Tag.TAG_STRING)) network.remotes.add(code.getAsString());
        for (long id : tag.getLongArray("silenced")) network.silenced.add(id);
        return network;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (Station station : stations.values()) {
            CompoundTag s = new CompoundTag();
            s.putLong("pos", station.pos.asLong());
            s.putString("name", station.name);
            s.putInt("frequency", station.frequency);
            s.putInt("range", station.range);
            s.putUUID("owner", station.owner);
            s.putBoolean("kept_loaded", station.keptLoaded);
            list.add(s);
        }
        tag.put("stations", list);
        ListTag codes = new ListTag();
        remotes.forEach(code -> codes.add(StringTag.valueOf(code)));
        tag.put("remotes", codes);
        tag.put("silenced", new LongArrayTag(silenced.stream().mapToLong(Long::longValue).toArray()));
        return tag;
    }
}
