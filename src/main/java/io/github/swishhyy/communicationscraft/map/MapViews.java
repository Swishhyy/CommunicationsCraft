package io.github.swishhyy.communicationscraft.map;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import io.github.swishhyy.communicationscraft.Config;
import io.github.swishhyy.communicationscraft.ModContent;
import io.github.swishhyy.communicationscraft.block.RadarScreenBlockEntity;
import io.github.swishhyy.communicationscraft.block.TowerBaseBlockEntity;
import io.github.swishhyy.communicationscraft.item.Carried;
import io.github.swishhyy.communicationscraft.network.MapRequest;
import io.github.swishhyy.communicationscraft.network.MapView.Blip;
import io.github.swishhyy.communicationscraft.network.MapView.Kind;
import io.github.swishhyy.communicationscraft.network.MapView;
import io.github.swishhyy.communicationscraft.network.TowerList;
import io.github.swishhyy.communicationscraft.radio.Frequency;
import io.github.swishhyy.communicationscraft.radio.Jamming;
import io.github.swishhyy.communicationscraft.radio.TowerModule;
import io.github.swishhyy.communicationscraft.radio.TowerNetwork;
import io.github.swishhyy.communicationscraft.radio.Trackers;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.network.PacketDistributor;

/** Draws what GPS, radars and screens show. Runs on the server, so clients never get data they may not see. */
public final class MapViews {
    private static final int MAP_CHUNKS = 6;
    private static final int CHUNKS_PER_SCAN = 4;
    private static final int GPS_RADIUS = 64;
    private static final int MIN_REQUEST_TICKS = 4;
    private static final int MAX_BLIPS = 200;
    private static final Map<UUID, Integer> LAST_REQUEST = new HashMap<>();

    private MapViews() {}

    /** Answers a player who has the screen of a GPS or handheld radar open. */
    public static void request(ServerPlayer player, MapRequest request) {
        int now = player.server.getTickCount();
        Integer last = LAST_REQUEST.get(player.getUUID());
        if (last != null && now >= last && now - last < MIN_REQUEST_TICKS) return;
        if (Carried.stacks(player, request.radar() ? ModContent.HANDHELD_RADAR : ModContent.GPS).findAny().isEmpty()) return;
        LAST_REQUEST.put(player.getUUID(), now);
        PacketDistributor.sendToPlayer(player, request.radar() ? handheldRadar(player) : gps(player, request.zoom()));
    }

    public static MapView gps(ServerPlayer player, int zoom) {
        ServerLevel level = player.serverLevel();
        BlockPos at = player.blockPosition();
        boolean covered = TowerNetwork.get(level).covering(TowerModule.GPS, at).isPresent();
        if (!covered) return blank(at, Component.translatable("communicationscraft.gps.no_signal"));
        int radius = GPS_RADIUS * Math.clamp(zoom, 1, 16);
        List<Blip> blips = new ArrayList<>(towers(level, at, radius));
        Trackers.get(player.server).of(player.getUUID()).filter(t -> t.dimension() == level.dimension())
                .forEach(t -> blips.add(new Blip(Kind.TRACKED, t.pos().getX(), t.pos().getZ(), 0, t.name())));
        blips.add(new Blip(Kind.SELF, at.getX(), at.getZ(), 0, ""));
        return view(level, Optional.empty(), at, radius, blips,
                List.of(Component.translatable("communicationscraft.gps.position", at.getX(), at.getY(), at.getZ())));
    }

    public static MapView handheldRadar(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        BlockPos at = player.blockPosition();
        if (Jamming.isJammed(level, at)) return blank(at, Component.translatable("communicationscraft.radar.jammed"));
        int radius = Config.HANDHELD_RADAR_RADIUS.get();
        MapStore.get(level).scan(level, new ChunkPos(at), Math.ceilDiv(radius, 16), CHUNKS_PER_SCAN);
        List<Blip> blips = contacts(level, at, radius, player);
        Component count = Component.translatable("communicationscraft.radar.contacts", blips.size());
        blips.add(new Blip(Kind.SELF, at.getX(), at.getZ(), 0, ""));
        return view(level, Optional.empty(), at, radius, blips, List.of(count));
    }

    public static MapView screen(ServerLevel level, BlockPos screen, TowerBaseBlockEntity base, RadarScreenBlockEntity.Mode mode) {
        BlockPos at = base.getBlockPos();
        Component name = Component.literal(base.displayName());
        return switch (mode) {
            case RADAR -> {
                int range = base.modules().getOrDefault(TowerModule.RADAR, 0);
                if (range == 0) yield text(screen, at, List.of(name, Component.translatable("communicationscraft.radar.no_module")));
                if (Jamming.isJammed(level, at)) {
                    yield text(screen, at, List.of(name, Component.translatable("communicationscraft.radar.jammed")));
                }
                int radius = Math.min(range, Config.SCREEN_RADAR_RADIUS.get());
                MapStore.get(level).scan(level, new ChunkPos(at), Math.ceilDiv(radius, 16), CHUNKS_PER_SCAN);
                List<Blip> blips = contacts(level, at, radius, null);
                blips.add(new Blip(Kind.TOWER, at.getX(), at.getZ(), 0, base.displayName()));
                yield view(level, Optional.of(screen), at, radius, blips, List.of());
            }
            case COVERAGE -> {
                int radius = Math.max(64, base.range() + base.range() / 10);
                yield view(level, Optional.of(screen), at, radius, towers(level, at, radius), List.of());
            }
            case STATUS -> {
                List<Component> lines = new ArrayList<>(List.of(name, base.status().text(base.brokenY()),
                        Component.literal(Frequency.format(base.frequency())),
                        Component.translatable("communicationscraft.radar.range", base.range()),
                        Component.translatable("communicationscraft.screen.stored",
                                base.energy().getEnergyStored() * 100L / Math.max(1, base.energy().getMaxEnergyStored()))));
                base.modules().forEach((module, range) -> lines.add(module.hasRange()
                        ? module.text().copy().append(": " + range) : module.text()));
                if (base.onAir()) lines.add(Component.translatable("communicationscraft.radar.listeners", base.listeners()));
                yield text(screen, at, lines);
            }
        };
    }

    private static MapView blank(BlockPos at, Component line) {
        return new MapView(Optional.empty(), at.getX(), at.getZ(), 1, new byte[0], List.of(), List.of(line));
    }

    private static MapView text(BlockPos screen, BlockPos at, List<Component> lines) {
        return new MapView(Optional.of(screen), at.getX(), at.getZ(), 1, new byte[0], List.of(), lines);
    }

    /** Living things in loaded chunks. Sneaking, invisible and jammed ones stay hidden. */
    public static List<Blip> contacts(ServerLevel level, BlockPos center, int radius, ServerPlayer viewer) {
        AABB area = new AABB(center).inflate(radius).setMinY(level.getMinBuildHeight()).setMaxY(level.getMaxBuildHeight());
        List<Blip> blips = new ArrayList<>();
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, area, entity -> entity != viewer
                && !(entity instanceof ArmorStand) && !entity.isSpectator() && !entity.isInvisible() && !entity.isShiftKeyDown()
                && !Jamming.isJammed(level, entity.blockPosition()))) {
            if (blips.size() >= MAX_BLIPS) break;
            Kind kind = entity instanceof Player ? Kind.PLAYER : entity instanceof Enemy ? Kind.MONSTER : Kind.ANIMAL;
            blips.add(new Blip(kind, entity.getBlockX(), entity.getBlockZ(), 0,
                    kind == Kind.PLAYER ? entity.getScoreboardName() : ""));
        }
        return blips;
    }

    private static List<Blip> towers(ServerLevel level, BlockPos center, int radius) {
        return TowerNetwork.get(level).onAir()
                .filter(s -> Math.abs(s.pos().getX() - center.getX()) <= radius && Math.abs(s.pos().getZ() - center.getZ()) <= radius)
                .limit(MAX_BLIPS)
                .map(s -> new Blip(Kind.TOWER, s.pos().getX(), s.pos().getZ(), s.range(), s.name())).toList();
    }

    private static MapView view(ServerLevel level, Optional<BlockPos> screen, BlockPos center, int radius,
                                List<Blip> blips, List<Component> lines) {
        int scale = Math.max(1, Math.ceilDiv(2 * radius, MapView.SIZE));
        MapStore map = MapStore.get(level);
        byte[] colors = new byte[MapView.SIZE * MapView.SIZE];
        for (int py = 0; py < MapView.SIZE; py++) {
            int z = center.getZ() + (py - MapView.SIZE / 2) * scale;
            int loadedX = Integer.MIN_VALUE;
            byte[] chunk = null;
            for (int px = 0; px < MapView.SIZE; px++) {
                int x = center.getX() + (px - MapView.SIZE / 2) * scale;
                if (x >> 4 != loadedX) {
                    loadedX = x >> 4;
                    chunk = map.colors(loadedX, z >> 4);
                }
                if (chunk != null) colors[px + py * MapView.SIZE] = chunk[(x & 15) + (z & 15) * 16];
            }
        }
        return new MapView(screen, center.getX(), center.getZ(), scale, colors, blips, lines);
    }

    /** GPS maps the area by itself while its owner walks around. */
    public static void tick(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            ServerLevel level = player.serverLevel();
            if (Carried.stacks(player, ModContent.GPS).findAny().isPresent()
                    && TowerNetwork.get(level).covering(TowerModule.GPS, player.blockPosition()).isPresent()) {
                MapStore.get(level).scan(level, player.chunkPosition(), MAP_CHUNKS, CHUNKS_PER_SCAN);
            }
        }
    }

    public static void forget(UUID player) {
        LAST_REQUEST.remove(player);
    }

    /** What map mods show: towers that cover the player or belong to them. */
    public static TowerList towerList(ServerPlayer player) {
        return new TowerList(TowerNetwork.get(player.serverLevel()).onAir()
                .filter(s -> s.owner().equals(player.getUUID()) || s.signal(player.blockPosition()) > 0)
                .limit(MAX_BLIPS)
                .map(s -> new Blip(Kind.TOWER, s.pos().getX(), s.pos().getZ(), s.range(), s.name())).toList());
    }
}
