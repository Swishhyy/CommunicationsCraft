package io.github.swishhyy.communicationscraft.radio;

import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/** Every tower base of one dimension. Coverage is a distance check against this list. */
public final class TowerNetwork extends SavedData {
    private static final Factory<TowerNetwork> FACTORY = new Factory<>(TowerNetwork::new, TowerNetwork::load);

    public record Station(BlockPos pos, String name, int frequency, int range, boolean onAir, UUID owner, boolean keptLoaded) {}

    /** @param signal 1 at the tower, 0 at the edge of its range */
    public record Reception(Station station, float signal) {}

    private final Map<BlockPos, Station> stations = new HashMap<>();

    public static TowerNetwork get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(FACTORY, "communicationscraft_towers");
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
        if (s != null) put(new Station(s.pos, s.name, s.frequency, s.range, false, s.owner, s.keptLoaded));
    }

    public Optional<Station> station(BlockPos pos) {
        return Optional.ofNullable(stations.get(pos));
    }

    /** The strongest station on a frequency. Height differences do not count. */
    public Optional<Reception> find(int frequency, BlockPos at) {
        return stations.values().stream()
                .filter(s -> s.onAir && s.frequency == frequency && s.range > 0)
                .map(s -> new Reception(s, (float) (1 - Math.hypot(s.pos.getX() - at.getX(), s.pos.getZ() - at.getZ()) / s.range)))
                .filter(r -> r.signal > 0)
                .max(Comparator.comparingDouble(Reception::signal));
    }

    private static TowerNetwork load(CompoundTag tag, HolderLookup.Provider registries) {
        TowerNetwork network = new TowerNetwork();
        for (Tag entry : tag.getList("stations", Tag.TAG_COMPOUND)) {
            CompoundTag s = (CompoundTag) entry;
            BlockPos pos = BlockPos.of(s.getLong("pos"));
            // Off air until the base is loaded and confirms it.
            network.stations.put(pos, new Station(pos, s.getString("name"), s.getInt("frequency"), s.getInt("range"),
                    false, s.getUUID("owner"), s.getBoolean("kept_loaded")));
        }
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
        return tag;
    }
}
