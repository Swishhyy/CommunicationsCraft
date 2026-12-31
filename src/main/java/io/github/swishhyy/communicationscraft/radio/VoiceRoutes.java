package io.github.swishhyy.communicationscraft.radio;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import io.github.swishhyy.communicationscraft.Config;
import io.github.swishhyy.communicationscraft.ModContent;
import io.github.swishhyy.communicationscraft.block.MicrophoneBlockEntity;
import io.github.swishhyy.communicationscraft.block.RadioReceiverBlockEntity;
import io.github.swishhyy.communicationscraft.item.WalkieTalkieItem;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

/**
 * Who hears whom over the radio. Voice packets arrive on another thread many times a second,
 * so the server thread works the routes out ahead and the voice thread only reads them.
 */
public final class VoiceRoutes {
    /** @param volume 0 to 1 */
    public record Speaker(ServerLevel level, BlockPos pos, float volume) {}

    /** @param walkies players who hear this on a walkie-talkie
     *  @param receivers radio receivers that play it */
    public record Route(Set<UUID> walkies, List<Speaker> receivers) {}

    private static volatile Map<UUID, Route> routes = Map.of();

    private VoiceRoutes() {}

    /** The route for a talking player, or null if only normal voice chat applies. */
    public static Route get(UUID player) {
        return routes.get(player);
    }

    static void clear() {
        routes = Map.of();
    }

    public static void refresh(MinecraftServer server) {
        Map<UUID, Route> next = new HashMap<>();
        for (ServerLevel level : server.getAllLevels()) addWalkies(level.players(), next);
        RadioServer.devices(MicrophoneBlockEntity.class).forEach(mic -> mic.station().ifPresent(station -> {
            List<Speaker> speakers = receivers((ServerLevel) mic.getLevel(), station);
            for (ServerPlayer player : ((ServerLevel) mic.getLevel()).players()) {
                if (!mic.hears(player)) continue;
                List<Speaker> heard = route(next, player).receivers;
                // Two microphones on one station must not play the same voice twice.
                for (Speaker speaker : speakers) if (!heard.contains(speaker)) heard.add(speaker);
            }
        }));
        routes = Map.copyOf(next);
    }

    private static void addWalkies(List<? extends ServerPlayer> players, Map<UUID, Route> next) {
        double range = Config.WALKIE_RANGE.get();
        Map<ServerPlayer, Set<Integer>> listening = new HashMap<>();
        for (ServerPlayer player : players) {
            Set<Integer> channels = new HashSet<>();
            for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                ItemStack stack = player.getInventory().getItem(i);
                if (stack.is(ModContent.WALKIE_TALKIE)) channels.add(WalkieTalkieItem.channel(stack));
            }
            if (!channels.isEmpty()) listening.put(player, channels);
        }
        for (ServerPlayer talker : listening.keySet()) {
            for (InteractionHand hand : InteractionHand.values()) {
                ItemStack stack = talker.getItemInHand(hand);
                if (!stack.is(ModContent.WALKIE_TALKIE) || !WalkieTalkieItem.isTransmitting(stack)) continue;
                listening.forEach((listener, channels) -> {
                    if (listener != talker && channels.contains(WalkieTalkieItem.channel(stack))
                            && listener.distanceToSqr(talker) <= range * range) {
                        route(next, talker).walkies.add(listener.getUUID());
                    }
                });
            }
        }
    }

    private static List<Speaker> receivers(ServerLevel level, BlockPos station) {
        return RadioServer.devices(RadioReceiverBlockEntity.class)
                .filter(r -> r.getLevel() == level && r.volume() > 0
                        && r.reception().filter(found -> found.station().pos().equals(station)).isPresent())
                .map(r -> new Speaker(level, r.getBlockPos(), r.volume() / 100F)).toList();
    }

    private static Route route(Map<UUID, Route> routes, ServerPlayer player) {
        return routes.computeIfAbsent(player.getUUID(), id -> new Route(new HashSet<>(), new ArrayList<>()));
    }
}
