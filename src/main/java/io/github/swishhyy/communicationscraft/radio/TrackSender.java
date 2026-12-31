package io.github.swishhyy.communicationscraft.radio;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import io.github.swishhyy.communicationscraft.CommunicationsCraft;
import io.github.swishhyy.communicationscraft.Config;
import io.github.swishhyy.communicationscraft.network.TrackChunk;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

/** Sends music files to clients at a limited speed, one file per player at a time. */
public final class TrackSender {
    private record Transfer(String hash, InputStream in) {}

    private static final Map<UUID, Transfer> TRANSFERS = new HashMap<>();

    private TrackSender() {}

    public static void start(ServerPlayer player, String hash) {
        Optional<Path> file = MusicLibrary.file(hash);
        if (file.isEmpty()) return;
        cancel(player.getUUID());
        try {
            TRANSFERS.put(player.getUUID(), new Transfer(hash, Files.newInputStream(file.get())));
        } catch (IOException e) {
            CommunicationsCraft.LOGGER.warn("Could not open music file {}", file.get(), e);
        }
    }

    static void tick(MinecraftServer server) {
        int budget = Math.min(TrackChunk.MAX_BYTES, Config.DOWNLOAD_KILOBYTES_PER_SECOND.get() * 1024 / 20);
        for (Iterator<Map.Entry<UUID, Transfer>> it = TRANSFERS.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Transfer> entry = it.next();
            Transfer transfer = entry.getValue();
            ServerPlayer player = server.getPlayerList().getPlayer(entry.getKey());
            byte[] data = new byte[0];
            try {
                if (player != null) data = transfer.in.readNBytes(budget);
            } catch (IOException e) {
                CommunicationsCraft.LOGGER.warn("Could not read music file {}", transfer.hash, e);
            }
            if (data.length > 0) PacketDistributor.sendToPlayer(player, new TrackChunk(transfer.hash, data));
            // The client knows the size, so the end needs no message of its own.
            if (data.length < budget) {
                close(transfer);
                it.remove();
            }
        }
    }

    static void cancel(UUID player) {
        Transfer transfer = TRANSFERS.remove(player);
        if (transfer != null) close(transfer);
    }

    static void cancelAll() {
        TRANSFERS.values().forEach(TrackSender::close);
        TRANSFERS.clear();
    }

    private static void close(Transfer transfer) {
        try {
            transfer.in.close();
        } catch (IOException e) {
            CommunicationsCraft.LOGGER.warn("Could not close music file {}", transfer.hash, e);
        }
    }
}
