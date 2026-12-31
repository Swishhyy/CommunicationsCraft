package io.github.swishhyy.communicationscraft.radio;

import com.mojang.brigadier.context.CommandContext;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import io.github.swishhyy.communicationscraft.CommunicationsCraft;
import io.github.swishhyy.communicationscraft.Config;
import net.minecraft.Util;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** The music folder of the server. Clients can only ask for files listed here, by hash. */
public final class MusicLibrary {
    private record Library(Playlist playlist, Map<String, Path> files) {}

    private static volatile Library library = new Library(Playlist.EMPTY, Map.of());

    private MusicLibrary() {}

    public static Path folder() {
        return FMLPaths.CONFIGDIR.get().resolve(CommunicationsCraft.ID).resolve("music");
    }

    public static Playlist playlist() {
        return library.playlist;
    }

    static Optional<Path> file(String hash) {
        return Optional.ofNullable(library.files.get(hash));
    }

    /** Scans the folder in the background and swaps the playlist when done. */
    public static CompletableFuture<Integer> reload() {
        long maxBytes = Config.MAX_TRACK_MEGABYTES.get() * 1024L * 1024L;
        return CompletableFuture.supplyAsync(() -> {
            Library scanned = scan(folder(), maxBytes);
            library = scanned;
            CommunicationsCraft.LOGGER.info("Found {} music tracks in {}", scanned.files.size(), folder());
            return scanned.files.size();
        }, Util.ioPool());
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
        return new Library(new Playlist(tracks), Map.copyOf(files));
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
                .then(Commands.literal("reload").executes(MusicLibrary::reloadCommand)));
    }

    private static int reloadCommand(CommandContext<CommandSourceStack> context) {
        CommandSourceStack source = context.getSource();
        reload().thenAcceptAsync(count -> source.sendSuccess(
                () -> Component.translatable("communicationscraft.reload", count), true), source.getServer());
        return 1;
    }
}
