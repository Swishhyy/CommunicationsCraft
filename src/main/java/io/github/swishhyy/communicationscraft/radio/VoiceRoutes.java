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
import io.github.swishhyy.communicationscraft.block.RadioOutputBlockEntity;
import io.github.swishhyy.communicationscraft.block.TapeRecorderBlockEntity;
import io.github.swishhyy.communicationscraft.item.Carried;
import io.github.swishhyy.communicationscraft.item.WalkieTalkieItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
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
    /** @param range how far it carries, in blocks */
    public record Speaker(ServerLevel level, BlockPos pos, float range) {}

    /** @param walkies players who hear this on a walkie-talkie or phone
     *  @param receivers radio receivers and speakers that play it
     *  @param recordings tapes and voicemails it goes on */
    public record Route(Set<UUID> walkies, List<Speaker> receivers, List<VoiceRecording> recordings) {}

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
        for (ServerLevel level : server.getAllLevels()) addWalkies(level, next);
        RadioServer.devices(MicrophoneBlockEntity.class).forEach(mic -> mic.station().ifPresent(station -> {
            GlobalPos source = StationLinks.sourceOf(mic.getLevel(), station);
            List<Speaker> speakers = receivers(source);
            Set<UUID> passengers = VehicleRadios.listeners(source);
            for (ServerPlayer player : ((ServerLevel) mic.getLevel()).players()) {
                if (!mic.hears(player)) continue;
                passengers.stream().filter(id -> !id.equals(player.getUUID())).forEach(route(next, player.getUUID()).walkies::add);
                List<Speaker> heard = route(next, player.getUUID()).receivers;
                // Two microphones on one station must not play the same voice twice.
                for (Speaker speaker : speakers) if (!heard.contains(speaker)) heard.add(speaker);
            }
        }));
        RadioServer.devices(TapeRecorderBlockEntity.class).forEach(recorder -> recorder.recording().ifPresent(recording -> {
            for (ServerPlayer player : ((ServerLevel) recorder.getLevel()).players()) {
                if (MicrophoneBlockEntity.isNear(player, recorder.getBlockPos())) route(next, player.getUUID()).recordings.add(recording);
            }
        }));
        Phones.addRoutes((from, to) -> route(next, from).walkies.add(to), (from, recording) -> route(next, from).recordings.add(recording));
        routes = Map.copyOf(next);
    }

    private static void addWalkies(ServerLevel level, Map<UUID, Route> next) {
        double range = Config.WALKIE_RANGE.get();
        Map<ServerPlayer, Set<String>> listening = new HashMap<>();
        for (ServerPlayer player : level.players()) {
            Set<String> channels = new HashSet<>();
            Carried.stacks(player, ModContent.WALKIE_TALKIE).forEach(stack -> channels.add(WalkieTalkieItem.line(stack)));
            if (!channels.isEmpty() && !Jamming.isJammed(level, player.blockPosition())) listening.put(player, channels);
        }
        for (ServerPlayer talker : listening.keySet()) {
            for (InteractionHand hand : InteractionHand.values()) {
                ItemStack stack = talker.getItemInHand(hand);
                if (!stack.is(ModContent.WALKIE_TALKIE) || !WalkieTalkieItem.isTransmitting(stack)) continue;
                listening.forEach((listener, channels) -> {
                    if (listener != talker && channels.contains(WalkieTalkieItem.line(stack))
                            && (listener.distanceToSqr(talker) <= range * range || TowerNetwork.get(level)
                            .connects(TowerModule.REPEATER, talker.blockPosition(), listener.blockPosition()))) {
                        route(next, talker.getUUID()).walkies.add(listener.getUUID());
                    }
                });
            }
        }
    }

    private static List<Speaker> receivers(GlobalPos source) {
        return RadioServer.devices(RadioOutputBlockEntity.class)
                .filter(r -> r.volume() > 0 && r.reception()
                        .filter(found -> StationLinks.sourceOf(r.getLevel(), found.station().pos()).equals(source)).isPresent())
                .map(r -> new Speaker((ServerLevel) r.getLevel(), r.getBlockPos(), r.hearingRange() * r.volume() / 100F)).toList();
    }

    private static Route route(Map<UUID, Route> routes, UUID player) {
        return routes.computeIfAbsent(player, id -> new Route(new HashSet<>(), new ArrayList<>(), new ArrayList<>()));
    }
}
