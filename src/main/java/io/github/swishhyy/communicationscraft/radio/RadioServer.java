package io.github.swishhyy.communicationscraft.radio;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import io.github.swishhyy.communicationscraft.ModContent;
import io.github.swishhyy.communicationscraft.block.MicrophoneBlockEntity;
import io.github.swishhyy.communicationscraft.block.RadioOutputBlockEntity;
import io.github.swishhyy.communicationscraft.block.TowerBaseBlockEntity;
import io.github.swishhyy.communicationscraft.map.MapViews;
import io.github.swishhyy.communicationscraft.network.TowerList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Server wide state that only exists while the server runs. */
public final class RadioServer {
    private static final int VOICE_ROUTE_TICKS = 5;
    private static final int SLOW_TICKS = 20;

    private static RadioClock clock = new RadioClock(0, 0);
    /** Every loaded machine except towers and generators. */
    private static final Set<BlockEntity> DEVICES = Collections.newSetFromMap(new IdentityHashMap<>());

    private static final Map<UUID, TowerList> SENT_TOWERS = new HashMap<>();

    private RadioServer() {}

    public static RadioClock clock() {
        return clock;
    }

    public static boolean hasVoice() {
        return ModList.get().isLoaded("voicechat");
    }

    public static void addDevice(BlockEntity device) {
        if (device.getLevel() != null && !device.getLevel().isClientSide) DEVICES.add(device);
    }

    public static void removeDevice(BlockEntity device) {
        if (device.getLevel() != null && !device.getLevel().isClientSide) DEVICES.remove(device);
    }

    public static <T extends BlockEntity> Stream<T> devices(Class<T> type) {
        return DEVICES.stream().filter(type::isInstance).map(type::cast);
    }

    /** Whether a microphone is live on the station, which mutes its music. */
    public static boolean isLive(Level level, BlockPos station) {
        GlobalPos source = StationLinks.sourceOf(level, station);
        return devices(MicrophoneBlockEntity.class).anyMatch(mic -> mic.station()
                .filter(tower -> StationLinks.sourceOf(mic.getLevel(), tower).equals(source)).isPresent());
    }

    /** Players close enough to a radio or speaker that plays the station, or to one in their vehicle. */
    public static int listeners(Level level, BlockPos station) {
        GlobalPos source = StationLinks.sourceOf(level, station);
        Set<UUID> players = new HashSet<>();
        devices(RadioOutputBlockEntity.class).filter(radio -> radio.reception()
                .filter(heard -> StationLinks.sourceOf(radio.getLevel(), heard.station().pos()).equals(source)).isPresent()).forEach(radio -> {
            double range = radio.hearingRange() * radio.volume() / 100.0;
            for (Player player : radio.getLevel().players()) {
                if (player.distanceToSqr(radio.getBlockPos().getCenter()) < range * range) players.add(player.getUUID());
            }
        });
        players.addAll(VehicleRadios.listeners(source));
        return players.size();
    }

    @SubscribeEvent
    static void starting(ServerAboutToStartEvent event) {
        MinecraftServer server = event.getServer();
        // A paused single player world sends no ticks, so there a long gap means a pause.
        clock = new RadioClock(System.currentTimeMillis(), server.isDedicatedServer() ? Long.MAX_VALUE : 1000);
        MusicLibrary.reload(server);
    }

    @SubscribeEvent
    static void tick(ServerTickEvent.Post event) {
        clock.advance(System.nanoTime() / 1_000_000, false);
        MinecraftServer server = event.getServer();
        TrackSender.tick(server);
        Phones.tick(server);
        server.getAllLevels().forEach(Alerts::tickWeather);
        if (server.getTickCount() % SLOW_TICKS == 0) {
            StationLinks.refresh(server);
            VehicleRadios.tick(server);
            Trackers.get(server).tick(server);
            Uploads.tick();
            MapViews.tick(server);
            sendTowers(server);
        }
        if (hasVoice() && server.getTickCount() % VOICE_ROUTE_TICKS == 0) VoiceRoutes.refresh(server);
    }

    private static void sendTowers(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            if (!player.connection.hasChannel(TowerList.TYPE)) continue;
            TowerList towers = MapViews.towerList(player);
            if (!towers.equals(SENT_TOWERS.put(player.getUUID(), towers))) PacketDistributor.sendToPlayer(player, towers);
        }
    }

    @SubscribeEvent
    static void died(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) Alerts.died(player);
    }

    /** Leads lightning to the top of a tower that has a rod. */
    @SubscribeEvent
    static void joined(EntityJoinLevelEvent event) {
        if (!(event.getEntity() instanceof LightningBolt bolt) || !(event.getLevel() instanceof ServerLevel level)) return;
        TowerNetwork.get(level).lightningRod(bolt.blockPosition()).filter(station -> level.isLoaded(station.pos())).ifPresent(station -> {
            if (!(level.getBlockEntity(station.pos()) instanceof TowerBaseBlockEntity base)) return;
            bolt.setPos(Vec3.atBottomCenterOf(station.pos().above(base.height() + 2)));
            bolt.setVisualOnly(true);
            base.struck();
        });
    }

    @SubscribeEvent
    static void left(EntityLeaveLevelEvent event) {
        Entity.RemovalReason reason = event.getEntity().getRemovalReason();
        if (!(event.getLevel() instanceof ServerLevel level) || reason == null || !reason.shouldDestroy()) return;
        VehicleRadios.destroyed(level, event.getEntity());
        Trackers.get(level.getServer()).destroyed(level, event.getEntity());
    }

    /** Before the entity itself reacts, or a boat would be boarded instead. */
    @SubscribeEvent
    static void interact(PlayerInteractEvent.EntityInteract event) {
        ItemStack stack = event.getItemStack();
        Entity target = event.getTarget();
        boolean radio = stack.is(ModContent.VEHICLE_RADIO) && VehicleRadios.isVehicle(target);
        boolean tracker = stack.is(ModContent.TRACKER) && !(target instanceof Player);
        if (!radio && !tracker) return;
        if (event.getEntity() instanceof ServerPlayer player) {
            if (radio) VehicleRadios.use(player, target, stack);
            else Trackers.get(player.server).use(player, target, stack);
        }
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
        event.setCanceled(true);
    }

    @SubscribeEvent
    static void loggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID player = event.getEntity().getUUID();
        TrackSender.cancel(player);
        Uploads.cancel(player);
        MapViews.forget(player);
        SENT_TOWERS.remove(player);
    }

    @SubscribeEvent
    static void stopped(ServerStoppedEvent event) {
        DEVICES.clear();
        TrackSender.cancelAll();
        VoiceRoutes.clear();
        Uploads.cancelAll();
        Phones.clear();
        StationLinks.clear();
        VehicleRadios.clear();
        SENT_TOWERS.clear();
    }
}
