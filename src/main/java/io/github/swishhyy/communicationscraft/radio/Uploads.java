package io.github.swishhyy.communicationscraft.radio;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import io.github.swishhyy.communicationscraft.CommunicationsCraft;
import io.github.swishhyy.communicationscraft.Config;
import io.github.swishhyy.communicationscraft.network.UploadReply;
import io.github.swishhyy.communicationscraft.network.UploadStart;
import net.minecraft.Util;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Receives music from players. A transfer only ever starts with the player's own confirmed request;
 * no message exists with which a server could ask for a file.
 */
public final class Uploads {
    private static final long TIMEOUT_MS = 30_000;

    private static final class Transfer {
        final UploadStart info;
        final ByteArrayOutputStream data = new ByteArrayOutputStream();
        long lastProgress = System.currentTimeMillis();

        Transfer(UploadStart info) {
            this.info = info;
        }
    }

    private static final Map<UUID, Transfer> TRANSFERS = new HashMap<>();

    private Uploads() {}

    public static void start(ServerPlayer player, UploadStart info) {
        cancel(player.getUUID());
        Optional<Component> refusal = refuse(player, info.size());
        if (refusal.isPresent()) {
            reply(player, false, refusal.get());
            return;
        }
        TRANSFERS.put(player.getUUID(), new Transfer(info));
        reply(player, true, Component.translatable("communicationscraft.upload.sending", info.title()));
    }

    private static Optional<Component> refuse(ServerPlayer player, long size) {
        if (!isAllowed(player)) return Optional.of(Component.translatable("communicationscraft.upload.not_allowed"));
        long megabyte = 1024L * 1024L;
        long max = Math.min(Config.UPLOAD_MEGABYTES.get(), Config.MAX_TRACK_MEGABYTES.get());
        if (size <= 0 || size > max * megabyte) {
            return Optional.of(Component.translatable("communicationscraft.upload.too_large", max));
        }
        TrackStore store = TrackStore.get(player.server);
        long pending = TRANSFERS.values().stream().mapToLong(t -> t.info.size()).sum();
        if (store.uploadedBytes(Optional.of(player.getUUID())) + size > Config.UPLOAD_MEGABYTES_PER_PLAYER.get() * megabyte) {
            return Optional.of(Component.translatable("communicationscraft.upload.player_full", Config.UPLOAD_MEGABYTES_PER_PLAYER.get()));
        }
        if (store.uploadedBytes(Optional.empty()) + pending + size > Config.UPLOAD_MEGABYTES_TOTAL.get() * megabyte) {
            return Optional.of(Component.translatable("communicationscraft.upload.server_full"));
        }
        return Optional.empty();
    }

    public static boolean isAllowed(ServerPlayer player) {
        return switch (Config.UPLOAD_ACCESS.get()) {
            case OFF -> false;
            case OPS -> player.hasPermissions(2);
            case WHITELIST -> Config.UPLOAD_WHITELIST.get().stream()
                    .anyMatch(name -> name.equalsIgnoreCase(player.getGameProfile().getName()));
            case EVERYONE -> true;
        };
    }

    public static void receive(ServerPlayer player, byte[] data) {
        Transfer transfer = TRANSFERS.get(player.getUUID());
        if (transfer == null) return;
        transfer.lastProgress = System.currentTimeMillis();
        long received = (long) transfer.data.size() + data.length;
        if (data.length == 0 || received > transfer.info.size()) {
            cancel(player.getUUID());
            return;
        }
        transfer.data.writeBytes(data);
        if (received < transfer.info.size()) return;
        TRANSFERS.remove(player.getUUID());
        check(player, transfer.info, transfer.data.toByteArray());
    }

    /** Reads the file off the main thread, then stores it if it really is music. */
    private static void check(ServerPlayer player, UploadStart info, byte[] data) {
        MinecraftServer server = player.server;
        CompletableFuture.supplyAsync(() -> {
            try {
                return Optional.of(new Track(HexFormat.of().formatHex(MusicLibrary.sha256().digest(data)), info.title(),
                        info.format(), data.length, AudioProbe.durationMs(info.format(), data)));
            } catch (IOException e) {
                return Optional.<Track>empty();
            }
        }, Util.ioPool()).thenAcceptAsync(track -> reply(player, false, store(player, track, data)), server);
    }

    private static Component store(ServerPlayer player, Optional<Track> track, byte[] data) {
        if (track.isEmpty()) return Component.translatable("communicationscraft.upload.not_audio");
        if (track.get().durationMs() > Config.UPLOAD_MINUTES.get() * 60_000L) {
            return Component.translatable("communicationscraft.upload.too_long", Config.UPLOAD_MINUTES.get());
        }
        // Checked again, because other uploads may have finished in the meantime.
        Optional<Component> refusal = refuse(player, data.length);
        if (refusal.isPresent()) return refusal.get();
        if (!TrackStore.get(player.server).add(
                new TrackStore.Entry(track.get(), player.getUUID(), player.getGameProfile().getName(), true), data)) {
            return Component.translatable("communicationscraft.upload.failed");
        }
        MusicLibrary.rebuildPlaylist(player.server);
        CommunicationsCraft.LOGGER.info("{} uploaded \"{}\" ({} bytes)",
                player.getGameProfile().getName(), track.get().title(), data.length);
        return Component.translatable("communicationscraft.upload.done", track.get().title());
    }

    private static void reply(ServerPlayer player, boolean send, Component message) {
        if (!player.connection.hasChannel(UploadReply.TYPE)) return;
        PacketDistributor.sendToPlayer(player, new UploadReply(send, message));
    }

    static void tick() {
        long now = System.currentTimeMillis();
        TRANSFERS.values().removeIf(transfer -> now - transfer.lastProgress > TIMEOUT_MS);
    }

    static void cancel(UUID player) {
        TRANSFERS.remove(player);
    }

    static void cancelAll() {
        TRANSFERS.clear();
    }
}
