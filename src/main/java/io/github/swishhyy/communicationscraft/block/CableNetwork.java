package io.github.swishhyy.communicationscraft.block;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import io.github.swishhyy.communicationscraft.ModContent;
import io.github.swishhyy.communicationscraft.radio.Jamming;
import io.github.swishhyy.communicationscraft.radio.TowerModule;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;

/** Cables have no block entity and never tick. Whatever pushes energy in delivers it to the other ends at once. */
public final class CableNetwork {
    /** Catches changes that give cables no block update, such as chunks loading. */
    private static final int CACHE_TICKS = 100;
    // shortcut: longer networks are cut off here, raise it if someone wires up a whole base
    private static final int MAX_CABLES = 4096;

    /** @param side the face of the block at pos that the cable touches */
    public record Endpoint(BlockPos pos, Direction side) {}

    private record Cached(List<Endpoint> endpoints, long time) {}

    private static final Map<Level, Map<BlockPos, Cached>> CACHE = new WeakHashMap<>();
    /** Stops two networks that feed each other through another mod's block from recursing forever. */
    private static boolean pushing;

    private CableNetwork() {}

    static void invalidate(Level level) {
        if (!level.isClientSide) CACHE.remove(level);
    }

    static boolean connects(Level level, BlockPos pos, Direction fromCable) {
        if (!level.isLoaded(pos)) return false;
        BlockState state = level.getBlockState(pos);
        return state.is(ModContent.CABLE) || state.is(ModContent.CABLE_CONNECTS)
                || level.getCapability(Capabilities.EnergyStorage.BLOCK, pos, fromCable.getOpposite()) != null;
    }

    public static List<Endpoint> endpoints(Level level, BlockPos cable) {
        Map<BlockPos, Cached> cache = CACHE.computeIfAbsent(level, l -> new HashMap<>());
        Cached cached = cache.get(cable);
        long now = level.getGameTime();
        if (cached == null || now - cached.time > CACHE_TICKS) {
            cached = new Cached(search(level, cable), now);
            cache.put(cable.immutable(), cached);
        }
        return cached.endpoints;
    }

    private static List<Endpoint> search(Level level, BlockPos start) {
        List<Endpoint> found = new ArrayList<>();
        Set<BlockPos> seen = new HashSet<>(Set.of(start));
        ArrayDeque<BlockPos> queue = new ArrayDeque<>(seen);
        while (!queue.isEmpty()) {
            BlockPos cable = queue.poll();
            for (Direction side : Direction.values()) {
                BlockPos next = cable.relative(side);
                if (!connects(level, next, side)) continue;
                if (!level.getBlockState(next).is(ModContent.CABLE)) {
                    found.add(new Endpoint(next, side.getOpposite()));
                } else if (seen.size() < MAX_CABLES && seen.add(next)) {
                    queue.add(next);
                }
            }
        }
        return List.copyOf(found);
    }

    /** The tower base wired to a block, either touching it or through cables. */
    public static Optional<TowerBaseBlockEntity> findBase(Level level, BlockPos device) {
        return find(level, device, TowerBaseBlockEntity.class);
    }

    static <T extends BlockEntity> Optional<T> find(Level level, BlockPos device, Class<T> type) {
        for (Direction side : Direction.values()) {
            BlockPos next = device.relative(side);
            if (!level.isLoaded(next)) continue;
            BlockEntity touching = level.getBlockEntity(next);
            if (type.isInstance(touching)) return Optional.of(type.cast(touching));
            if (!level.getBlockState(next).is(ModContent.CABLE)) continue;
            for (Endpoint end : endpoints(level, next)) {
                BlockEntity wired = level.isLoaded(end.pos) && !end.pos.equals(device) ? level.getBlockEntity(end.pos) : null;
                if (type.isInstance(wired)) return Optional.of(type.cast(wired));
            }
        }
        return Optional.empty();
    }

    /** How far a wired tower carries an AE2 access point, 0 without one. */
    public static int accessPointRange(BlockEntity accessPoint) {
        Level level = accessPoint.getLevel();
        if (level == null || level.isClientSide) return 0;
        return findBase(level, accessPoint.getBlockPos()).filter(TowerBaseBlockEntity::onAir)
                .filter(base -> !Jamming.isJammed(level, base.getBlockPos()))
                .map(base -> base.modules().getOrDefault(TowerModule.AE2, 0)).orElse(0);
    }

    private static int push(Level level, BlockPos cable, BlockPos source, int amount, boolean simulate) {
        if (level.isClientSide || pushing || amount <= 0) return 0;
        pushing = true;
        try {
            List<IEnergyStorage> targets = new ArrayList<>();
            for (Endpoint end : endpoints(level, cable)) {
                if (end.pos.equals(source) || !level.isLoaded(end.pos)) continue;
                IEnergyStorage target = level.getCapability(Capabilities.EnergyStorage.BLOCK, end.pos, end.side);
                if (target != null && target.canReceive()) targets.add(target);
            }
            int left = amount;
            for (int i = 0; i < targets.size() && left > 0; i++) {
                int share = Math.ceilDiv(left, targets.size() - i);
                left -= targets.get(i).receiveEnergy(share, simulate);
            }
            // Second round for what full machines turned down. A simulation would count the same space twice.
            for (int i = 0; i < targets.size() && left > 0 && !simulate; i++) {
                left -= targets.get(i).receiveEnergy(left, false);
            }
            return amount - left;
        } finally {
            pushing = false;
        }
    }

    /** What a machine sees when it pushes energy into a cable from the given side. */
    public record Input(Level level, BlockPos cable, Direction side) implements IEnergyStorage {
        @Override
        public int receiveEnergy(int amount, boolean simulate) {
            return push(level, cable, side == null ? cable : cable.relative(side), amount, simulate);
        }

        @Override
        public int extractEnergy(int amount, boolean simulate) {
            return 0;
        }

        @Override
        public int getEnergyStored() {
            return 0;
        }

        @Override
        public int getMaxEnergyStored() {
            return Integer.MAX_VALUE;
        }

        @Override
        public boolean canExtract() {
            return false;
        }

        @Override
        public boolean canReceive() {
            return true;
        }
    }
}
