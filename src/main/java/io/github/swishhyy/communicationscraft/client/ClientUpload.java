package io.github.swishhyy.communicationscraft.client;

import com.mojang.brigadier.arguments.StringArgumentType;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import io.github.swishhyy.communicationscraft.CommunicationsCraft;
import io.github.swishhyy.communicationscraft.Config;
import io.github.swishhyy.communicationscraft.network.UploadChunk;
import io.github.swishhyy.communicationscraft.network.UploadReply;
import io.github.swishhyy.communicationscraft.network.UploadStart;
import io.github.swishhyy.communicationscraft.radio.AudioFormatType;
import io.github.swishhyy.communicationscraft.radio.Track;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Sends one music file after the player typed the command and confirmed the exact file. The server's
 * answer can only allow or refuse that file; it cannot name one.
 */
public final class ClientUpload {
    private static byte[] file;
    /** Bytes already sent, or -1 while the server has not agreed yet. */
    private static int sent;

    private ClientUpload() {}

    static void registerCommand(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("radio").then(Commands.literal("upload")
                .then(Commands.argument("path", StringArgumentType.greedyString()).executes(context -> {
                    ask(StringArgumentType.getString(context, "path"));
                    return 1;
                }))));
    }

    private static void ask(String typed) {
        Path path;
        long size;
        try {
            path = Path.of(typed.strip().replaceAll("^\"|\"$", "")).toAbsolutePath().normalize();
            size = Files.size(path);
        } catch (InvalidPathException | IOException e) {
            say(Component.translatable("communicationscraft.upload.no_file", typed));
            return;
        }
        Optional<AudioFormatType> format = AudioFormatType.fromFileName(path.toString());
        if (format.isEmpty() || !Files.isRegularFile(path)) {
            say(Component.translatable("communicationscraft.upload.wrong_type"));
            return;
        }
        if (size > Config.MAX_TRACK_MEGABYTES.get() * 1024L * 1024L) {
            say(Component.translatable("communicationscraft.upload.too_large", Config.MAX_TRACK_MEGABYTES.get()));
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        Component question = Component.translatable("communicationscraft.upload.confirm", path.toString(),
                String.format(Locale.ROOT, "%.1f", size / 1048576.0));
        // Next tick, because the chat closes itself after running a command.
        minecraft.tell(() -> minecraft.setScreen(new ConfirmScreen(yes -> {
            minecraft.setScreen(null);
            if (yes) begin(path, format.get());
        }, Component.translatable("communicationscraft.upload.title"), question)));
    }

    private static void begin(Path path, AudioFormatType format) {
        String name = path.getFileName().toString();
        String title = name.substring(0, name.lastIndexOf('.'));
        CompletableFuture.supplyAsync(() -> {
            try {
                return Files.readAllBytes(path);
            } catch (IOException e) {
                CommunicationsCraft.LOGGER.warn("Could not read {}", path, e);
                return new byte[0];
            }
        }, Util.ioPool()).thenAcceptAsync(data -> {
            if (data.length == 0 || Minecraft.getInstance().getConnection() == null) {
                say(Component.translatable("communicationscraft.upload.no_file", path.toString()));
                return;
            }
            file = data;
            sent = -1;
            PacketDistributor.sendToServer(new UploadStart(
                    title.substring(0, Math.min(title.length(), Track.MAX_TITLE)), format, data.length));
        }, Minecraft.getInstance());
    }

    public static void onReply(UploadReply reply) {
        say(reply.message());
        if (!reply.send()) file = null;
        else if (file != null && sent < 0) sent = 0;
    }

    /** One part per tick is about 600 KB per second, which leaves room for the game itself. */
    static void tick() {
        if (file == null || sent < 0) return;
        int end = Math.min(file.length, sent + UploadChunk.MAX_BYTES);
        PacketDistributor.sendToServer(new UploadChunk(Arrays.copyOfRange(file, sent, end)));
        sent = end;
        if (sent == file.length) file = null;
    }

    static void reset() {
        file = null;
    }

    private static void say(Component message) {
        Minecraft.getInstance().gui.getChat().addMessage(message);
    }
}
