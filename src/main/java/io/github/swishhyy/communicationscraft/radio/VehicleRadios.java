package io.github.swishhyy.communicationscraft.radio;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import io.github.swishhyy.communicationscraft.ModContent;
import io.github.swishhyy.communicationscraft.block.RadioOutputBlockEntity;
import io.github.swishhyy.communicationscraft.network.ReceiverState;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Saddleable;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/** Radios built into boats, minecarts and mounts. Everyone on board hears them, nobody else. */
public final class VehicleRadios {
    private static final String TAG = "communicationscraft_radio";

    private record Listener(ServerLevel level, TowerNetwork.Station station) {}

    /** Passengers who hear a station right now. */
    private static final Map<UUID, Listener> LISTENERS = new HashMap<>();

    private VehicleRadios() {}

    public static boolean isVehicle(Entity entity) {
        return entity instanceof VehicleEntity || entity instanceof Saddleable;
    }

    private static boolean hasRadio(Entity entity) {
        return entity.getPersistentData().contains(TAG);
    }

    /** Builds a radio in, retunes it, or takes it out while sneaking. */
    public static void use(ServerPlayer player, Entity vehicle, ItemStack stack) {
        if (player.isSecondaryUseActive()) {
            if (!hasRadio(vehicle)) return;
            vehicle.getPersistentData().remove(TAG);
            player.getInventory().placeItemBackInInventory(ModContent.VEHICLE_RADIO.toStack());
            player.displayClientMessage(Component.translatable("communicationscraft.vehicle_radio.removed"), true);
            return;
        }
        if (!hasRadio(vehicle)) {
            vehicle.getPersistentData().putInt(TAG, Frequency.DEFAULT);
            stack.consume(1, player);
        }
        retune(player, vehicle);
    }

    /** @return false if the player does not ride anything with a radio */
    public static boolean retuneRidden(ServerPlayer player) {
        Optional<Entity> vehicle = ridden(player);
        vehicle.ifPresent(v -> retune(player, v));
        return vehicle.isPresent();
    }

    private static void retune(ServerPlayer player, Entity vehicle) {
        TowerNetwork network = TowerNetwork.get(player.serverLevel());
        OptionalInt next = network.next(vehicle.getPersistentData().getInt(TAG), vehicle.blockPosition());
        next.ifPresent(frequency -> vehicle.getPersistentData().putInt(TAG, frequency));
        player.displayClientMessage(next.isEmpty() ? Component.translatable("communicationscraft.finder.nothing")
                : Component.translatable("communicationscraft.vehicle_radio.tuned", Frequency.format(next.getAsInt())), true);
    }

    private static Optional<Entity> ridden(ServerPlayer player) {
        for (Entity vehicle = player.getVehicle(); vehicle != null; vehicle = vehicle.getVehicle()) {
            if (hasRadio(vehicle)) return Optional.of(vehicle);
        }
        return Optional.empty();
    }

    static void tick(MinecraftServer server) {
        LISTENERS.clear();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            ridden(player).ifPresent(vehicle -> {
                ServerLevel level = player.serverLevel();
                Optional<TowerNetwork.Reception> heard =
                        TowerNetwork.get(level).find(vehicle.getPersistentData().getInt(TAG), vehicle.blockPosition());
                heard.ifPresent(reception -> {
                    LISTENERS.put(player.getUUID(), new Listener(level, reception.station()));
                    RadioOutputBlockEntity.warn(player, reception.station());
                });
                if (player.connection.hasChannel(ReceiverState.TYPE)) {
                    PacketDistributor.sendToPlayer(player, RadioOutputBlockEntity.describe(level, ReceiverState.VEHICLE, heard));
                }
            });
        }
    }

    /** Everyone whose vehicle plays the program of a tower. */
    public static Set<UUID> listeners(GlobalPos source) {
        Set<UUID> players = new HashSet<>();
        LISTENERS.forEach((player, heard) -> {
            if (StationLinks.sourceOf(heard.level, heard.station.pos()).equals(source)) players.add(player);
        });
        return players;
    }

    static void destroyed(ServerLevel level, Entity entity) {
        if (!hasRadio(entity)) return;
        Containers.dropItemStack(level, entity.getX(), entity.getY(), entity.getZ(), ModContent.VEHICLE_RADIO.toStack());
    }

    static void clear() {
        LISTENERS.clear();
    }
}
