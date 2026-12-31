package io.github.swishhyy.communicationscraft.map;

import java.util.Arrays;
import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.saveddata.SavedData;

/** Map colors of every chunk that a GPS or radar has seen in one dimension. */
public final class MapStore extends SavedData {
    private static final Factory<MapStore> FACTORY = new Factory<>(MapStore::new, MapStore::load);
    // shortcut: the oldest chunks are forgotten beyond a 2048 by 2048 block area, split into region files if that is too small
    private static final int MAX_CHUNKS = 16_384;

    private final Long2ObjectLinkedOpenHashMap<byte[]> chunks = new Long2ObjectLinkedOpenHashMap<>();

    public static MapStore get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(FACTORY, "communicationscraft_map");
    }

    /** The colors of a chunk, x first, or null if it was never mapped. */
    byte[] colors(int chunkX, int chunkZ) {
        return chunks.get(ChunkPos.asLong(chunkX, chunkZ));
    }

    /** Maps a few loaded chunks around a place, new ones first, and refreshes a known one. */
    public void scan(ServerLevel level, ChunkPos center, int radius, int budget) {
        if (level.dimensionType().hasCeiling()) return;
        for (int ring = 0; ring <= radius && budget > 0; ring++) {
            for (int x = -ring; x <= ring && budget > 0; x++) {
                for (int z = -ring; z <= ring && budget > 0; z++) {
                    if (Math.max(Math.abs(x), Math.abs(z)) != ring || colors(center.x + x, center.z + z) != null) continue;
                    if (map(level, center.x + x, center.z + z)) budget--;
                }
            }
        }
        int side = 2 * radius + 1;
        map(level, center.x + level.random.nextInt(side) - radius, center.z + level.random.nextInt(side) - radius);
    }

    private boolean map(ServerLevel level, int chunkX, int chunkZ) {
        LevelChunk chunk = level.getChunkSource().getChunkNow(chunkX, chunkZ);
        if (chunk == null) return false;
        byte[] colors = new byte[256];
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = 0; x < 16; x++) {
            int northHeight = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, 0);
            for (int z = 0; z < 16; z++) {
                int height = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
                pos.set(chunk.getPos().getBlockX(x), height, chunk.getPos().getBlockZ(z));
                MapColor color = MapColor.NONE;
                while (color == MapColor.NONE && pos.getY() >= level.getMinBuildHeight()) {
                    color = chunk.getBlockState(pos).getMapColor(level, pos);
                    pos.move(0, -1, 0);
                }
                MapColor.Brightness light = height > northHeight ? MapColor.Brightness.HIGH
                        : height < northHeight ? MapColor.Brightness.LOW : MapColor.Brightness.NORMAL;
                colors[x + z * 16] = color.getPackedId(light);
                northHeight = height;
            }
        }
        long key = ChunkPos.asLong(chunkX, chunkZ);
        if (Arrays.equals(colors, chunks.putAndMoveToLast(key, colors))) return true;
        if (chunks.size() > MAX_CHUNKS) chunks.removeFirst();
        setDirty();
        return true;
    }

    private static MapStore load(CompoundTag tag, HolderLookup.Provider registries) {
        MapStore store = new MapStore();
        long[] keys = tag.getLongArray("chunks");
        byte[] colors = tag.getByteArray("colors");
        for (int i = 0; i < keys.length && (i + 1) * 256 <= colors.length; i++) {
            store.chunks.put(keys[i], Arrays.copyOfRange(colors, i * 256, (i + 1) * 256));
        }
        return store;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        byte[] colors = new byte[chunks.size() * 256];
        int at = 0;
        for (byte[] chunk : chunks.values()) System.arraycopy(chunk, 0, colors, 256 * at++, 256);
        tag.putLongArray("chunks", chunks.keySet().toLongArray());
        tag.putByteArray("colors", colors);
        return tag;
    }
}
