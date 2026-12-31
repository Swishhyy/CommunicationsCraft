package io.github.swishhyy.communicationscraft.radio;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.stream.Stream;
import io.github.swishhyy.communicationscraft.block.MicrophoneBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Server wide state that only exists while the server runs. */
public final class RadioServer {
    private static final int VOICE_ROUTE_TICKS = 5;

    private static RadioClock clock = new RadioClock(0, 0);
    /** Loaded receivers and microphones. */
    private static final Set<BlockEntity> DEVICES = Collections.newSetFromMap(new IdentityHashMap<>());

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

    static <T extends BlockEntity> Stream<T> devices(Class<T> type) {
        return DEVICES.stream().filter(type::isInstance).map(type::cast);
    }

    /** Whether a microphone is live on the station, which mutes its music. */
    public static boolean isLive(Level level, BlockPos station) {
        return devices(MicrophoneBlockEntity.class)
                .anyMatch(mic -> mic.getLevel() == level && mic.station().filter(station::equals).isPresent());
    }

    @SubscribeEvent
    static void starting(ServerAboutToStartEvent event) {
        MinecraftServer server = event.getServer();
        // A paused single player world sends no ticks, so there a long gap means a pause.
        clock = new RadioClock(System.currentTimeMillis(), server.isDedicatedServer() ? Long.MAX_VALUE : 1000);
        MusicLibrary.reload();
    }

    @SubscribeEvent
    static void tick(ServerTickEvent.Post event) {
        clock.advance(System.nanoTime() / 1_000_000, false);
        TrackSender.tick(event.getServer());
        if (hasVoice() && event.getServer().getTickCount() % VOICE_ROUTE_TICKS == 0) VoiceRoutes.refresh(event.getServer());
    }

    @SubscribeEvent
    static void loggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        TrackSender.cancel(event.getEntity().getUUID());
    }

    @SubscribeEvent
    static void stopped(ServerStoppedEvent event) {
        DEVICES.clear();
        TrackSender.cancelAll();
        VoiceRoutes.clear();
    }
}
