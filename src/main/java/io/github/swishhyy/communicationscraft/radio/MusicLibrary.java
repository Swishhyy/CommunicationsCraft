package io.github.swishhyy.communicationscraft.radio;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import io.github.swishhyy.communicationscraft.CommunicationsCraft;
import io.github.swishhyy.communicationscraft.Config;
import io.github.swishhyy.communicationscraft.world.AbandonedTowers;
import net.minecraft.Util;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** The music folder of the server. Clients can only ask for files listed here, by hash. */
public final class MusicLibrary {
    private record Library(List<Track> tracks, Map<String, Path> files) {}

    private static volatile Library library = new Library(List.of(), Map.of());
    private static volatile Playlist playlist = Playlist.EMPTY;

    private MusicLibrary() {}

    public static Path folder() {
        return FMLPaths.CONFIGDIR.get().resolve(CommunicationsCraft.ID).resolve("music");
    }

    public static Playlist playlist() {
        return playlist;
    }

    /** Puts folder music and uploads together. Server thread only. */
    public static void rebuildPlaylist(MinecraftServer server) {
        List<Track> all = new ArrayList<>(library.tracks);
        for (Track upload : TrackStore.get(server).uploads()) {
            if (!library.files.containsKey(upload.hash())) all.add(upload);
        }
        playlist = new Playlist(all);
    }

    /** What a station plays right now, not counting live voice. */
    public static Optional<Playlist.Slot> slot(TowerNetwork.Station station) {
        long clock = RadioServer.clock().now();
        long seed = station.pos().asLong();
        if (!station.emergency().isEmpty()) return new Playlist(List.of(EmergencyTone.TRACK)).at(0, clock);
        // An abandoned tower only repeats its own message.
        if (station.owner().equals(AbandonedTowers.OWNER)) return new Playlist(station.ads()).at(seed, clock);
        return playlist.at(seed, clock, station.ads(), station.adEvery());
    }

    /** Opens a track for a client. Empty if there is no such track. */
    static Optional<InputStream> open(MinecraftServer server, String hash) throws IOException {
        Optional<byte[]> signal = AbandonedTowers.signal(hash).or(() -> EmergencyTone.file(hash));
        if (signal.isPresent()) return Optional.of(new ByteArrayInputStream(signal.get()));
        Optional<Path> file = Optional.ofNullable(library.files.get(hash)).or(() -> TrackStore.get(server).file(hash));
        return file.isEmpty() ? Optional.empty() : Optional.of(Files.newInputStream(file.get()));
    }

    /** Scans the folder in the background and swaps the playlist when done. */
    public static CompletableFuture<Integer> reload(MinecraftServer server) {
        long maxBytes = Config.MAX_TRACK_MEGABYTES.get() * 1024L * 1024L;
        return CompletableFuture.supplyAsync(() -> {
            Library scanned = scan(folder(), maxBytes);
            library = scanned;
            CommunicationsCraft.LOGGER.info("Found {} music tracks in {}", scanned.files.size(), folder());
            return scanned.files.size();
        }, Util.ioPool()).thenApplyAsync(count -> {
            rebuildPlaylist(server);
            return count;
        }, server);
    }

    private static Library scan(Path folder, long maxBytes) {
        List<Track> tracks = new ArrayList<>();
        Map<String, Path> files = new HashMap<>();
        try {
            Files.createDirectories(folder);
            List<Path> paths;
            try (Stream<Path> walk = Files.walk(folder)) {
                paths = walk.filter(Files::isRegularFile).sorted().toList();
            }
            for (Path path : paths) {
                String name = path.getFileName().toString();
                Optional<AudioFormatType> format = AudioFormatType.fromFileName(name);
                if (format.isEmpty()) continue;
                try {
                    long size = Files.size(path);
                    if (size > maxBytes) throw new IOException("Larger than maxTrackMegabytes");
                    byte[] data = Files.readAllBytes(path);
                    String hash = HexFormat.of().formatHex(sha256().digest(data));
                    if (files.putIfAbsent(hash, path) != null) continue;
                    String title = name.substring(0, name.lastIndexOf('.'));
                    try {
                        tracks.add(new Track(hash, title, format.get(), size, AudioProbe.durationMs(format.get(), data)));
                    } catch (IOException e) {
                        files.remove(hash);
                        throw e;
                    }
                } catch (IOException e) {
                    CommunicationsCraft.LOGGER.warn("Skipping music file {}: {}", path, e.getMessage());
                }
            }
        } catch (IOException e) {
            CommunicationsCraft.LOGGER.error("Could not read the music folder {}", folder, e);
        }
        return new Library(List.copyOf(tracks), Map.copyOf(files));
    }

    public static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public static void registerCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("radio").requires(source -> source.hasPermission(2))
                .then(Commands.literal("reload").executes(MusicLibrary::reloadCommand))
                .then(Commands.literal("list").executes(MusicLibrary::listCommand))
                .then(Commands.literal("delete").then(Commands.argument("id", StringArgumentType.word())
                        .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                TrackStore.get(context.getSource().getServer()).entries().stream().map(MusicLibrary::id), builder))
                        .executes(MusicLibrary::deleteCommand))));
    }

    private static int reloadCommand(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        reload(source.getServer()).thenAccept(count -> source.sendSuccess(
                () -> Component.translatable("communicationscraft.reload", count), true));
        return 1;
    }

    /** Enough of the hash to name an entry in a command. */
    private static String id(TrackStore.Entry entry) {
        return entry.track().hash().substring(0, 8);
    }

    private static int listCommand(CommandContext<CommandSourceStack> context) {
        Collection<TrackStore.Entry> entries = TrackStore.get(context.getSource().getServer()).entries();
        context.getSource().sendSuccess(() -> Component.translatable("communicationscraft.list", entries.size()), false);
        for (TrackStore.Entry e : entries) {
            context.getSource().sendSuccess(() -> Component.translatable("communicationscraft.list." + (e.upload() ? "upload" : "tape"),
                    id(e), e.track().title(), e.ownerName(), e.track().size() / 1024), false);
        }
        return entries.size();
    }

    private static int deleteCommand(CommandContext<CommandSourceStack> context) {
        MinecraftServer server = context.getSource().getServer();
        String id = StringArgumentType.getString(context, "id");
        Optional<TrackStore.Entry> entry = TrackStore.get(server).entries().stream().filter(e -> id(e).equals(id)).findFirst();
        if (entry.isEmpty()) {
            context.getSource().sendFailure(Component.translatable("communicationscraft.delete.unknown", id));
            return 0;
        }
        TrackStore.get(server).delete(entry.get().track().hash());
        rebuildPlaylist(server);
        context.getSource().sendSuccess(() -> Component.translatable("communicationscraft.delete", entry.get().track().title()), true);
        return 1;
    }
}
