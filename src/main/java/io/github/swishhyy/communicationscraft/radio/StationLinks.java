package io.github.swishhyy.communicationscraft.radio;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import io.github.swishhyy.communicationscraft.radio.TowerNetwork.Station;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

/**
 * Towers on one frequency that carry the same program. A tower with a relay dish joins any station it
 * can hear, and towers with a satellite uplink join each other, also between dimensions. One tower of each
 * group is the source that decides what plays; a live voice at any of them is heard on all.
 */
public final class StationLinks {
    private record Node(ServerLevel level, Station station) {
        GlobalPos pos() {
            return GlobalPos.of(level.dimension(), station.pos());
        }
    }

    /** Towers that carry another tower's program. Server thread only. */
    private static Map<GlobalPos, GlobalPos> sources = Map.of();

    private StationLinks() {}

    static void clear() {
        sources = Map.of();
    }

    public static void refresh(MinecraftServer server) {
        Map<Integer, List<Node>> byFrequency = new HashMap<>();
        for (ServerLevel level : server.getAllLevels()) {
            TowerNetwork.get(level).onAir().filter(station -> !Jamming.isJammed(level, station.pos())).forEach(station ->
                    byFrequency.computeIfAbsent(station.frequency(), f -> new ArrayList<>()).add(new Node(level, station)));
        }
        Map<GlobalPos, GlobalPos> next = new HashMap<>();
        for (List<Node> nodes : byFrequency.values()) {
            // Towers that only repeat come last, so the original decides what plays.
            nodes.sort(Comparator.comparing((Node n) -> n.station.has(TowerModule.RELAY))
                    .thenComparing(n -> n.level.dimension().location()).thenComparing(n -> n.station.pos()));
            Set<Node> left = new LinkedHashSet<>(nodes);
            while (!left.isEmpty()) {
                Node source = left.iterator().next();
                left.remove(source);
                ArrayDeque<Node> queue = new ArrayDeque<>(List.of(source));
                while (!queue.isEmpty()) {
                    Node node = queue.poll();
                    for (Node other : List.copyOf(left)) {
                        if (!isLinked(node, other)) continue;
                        left.remove(other);
                        queue.add(other);
                        next.put(other.pos(), source.pos());
                    }
                }
            }
        }
        sources = next;
    }

    private static boolean isLinked(Node a, Node b) {
        if (a.station.has(TowerModule.UPLINK) && b.station.has(TowerModule.UPLINK)) return true;
        return a.level == b.level && (a.station.has(TowerModule.RELAY) && b.station.signal(a.station.pos()) > 0
                || b.station.has(TowerModule.RELAY) && a.station.signal(b.station.pos()) > 0);
    }

    /** The tower whose program a tower carries, usually itself. */
    public static GlobalPos sourceOf(Level level, BlockPos tower) {
        GlobalPos pos = GlobalPos.of(level.dimension(), tower);
        return sources.getOrDefault(pos, pos);
    }

    public static Station source(ServerLevel level, Station station) {
        GlobalPos source = sourceOf(level, station.pos());
        ServerLevel there = level.getServer().getLevel(source.dimension());
        if (!station.emergency().isEmpty() || there == null) return station;
        return TowerNetwork.get(there).station(source.pos()).filter(Station::onAir).orElse(station);
    }
}
