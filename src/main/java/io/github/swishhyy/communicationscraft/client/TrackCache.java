package io.github.swishhyy.communicationscraft.client;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.Stream;
import io.github.swishhyy.communicationscraft.CommunicationsCraft;
import io.github.swishhyy.communicationscraft.radio.MusicLibrary;
import io.github.swishhyy.communicationscraft.radio.Track;

/** Downloaded tracks, stored by hash. Fetches one track at a time. Main thread only. */
final class TrackCache {
    private static final long TIMEOUT_MS = 15_000;

    private final Path folder;
    private final Consumer<String> requester;
    private Track downloading;
    private Path partFile;
    private OutputStream out;
    private MessageDigest digest;
    private long received;
    private long lastProgress;
    private boolean failed;

    /** @param requester asks the server for a hash */
    TrackCache(Path folder, Consumer<String> requester) {
        this.folder = folder;
        this.requester = requester;
    }

    Optional<Path> find(Track track) {
        Path file = folder.resolve(track.hash());
        return Files.isRegularFile(file) ? Optional.of(file) : Optional.empty();
    }

    /** Starts a download unless one is running. */
    void fetch(Track track, long now) {
        if (downloading != null && now - lastProgress < TIMEOUT_MS) return;
        cancel();
        try {
            Files.createDirectories(folder);
            partFile = folder.resolve(track.hash() + ".part");
            out = Files.newOutputStream(partFile);
        } catch (IOException e) {
            CommunicationsCraft.LOGGER.error("Could not write to the music cache {}", folder, e);
            return;
        }
        downloading = track;
        digest = MusicLibrary.sha256();
        received = 0;
        failed = false;
        lastProgress = now;
        requester.accept(track.hash());
    }

    void receive(String hash, byte[] data, long maxCacheBytes, long now) {
        if (downloading == null || failed || !downloading.hash().equals(hash)) return;
        lastProgress = now;
        received += data.length;
        try {
            if (received > downloading.size()) throw new IOException("Server sent more data than announced");
            out.write(data);
            digest.update(data);
            if (received < downloading.size()) return;
            out.close();
            if (!HexFormat.of().formatHex(digest.digest()).equals(hash)) throw new IOException("Hash does not match");
            Files.move(partFile, folder.resolve(hash), StandardCopyOption.REPLACE_EXISTING);
            downloading = null;
            evict(maxCacheBytes, hash);
        } catch (IOException e) {
            CommunicationsCraft.LOGGER.warn("Download of {} failed: {}", downloading == null ? hash : downloading.title(), e.getMessage());
            // Stay in the downloading state, so a broken file is only tried again after the timeout.
            failed = true;
        }
    }

    void cancel() {
        if (downloading == null) return;
        downloading = null;
        try {
            out.close();
            Files.deleteIfExists(partFile);
        } catch (IOException e) {
            CommunicationsCraft.LOGGER.warn("Could not clean up {}", partFile, e);
        }
    }

    /** Marks a track as recently used. */
    void touch(Path file, long wallTime) {
        try {
            Files.setLastModifiedTime(file, FileTime.fromMillis(wallTime));
        } catch (IOException e) {
            CommunicationsCraft.LOGGER.debug("Could not touch {}", file, e);
        }
    }

    private void evict(long maxBytes, String keep) throws IOException {
        record Entry(Path path, long size, FileTime used) {}
        List<Entry> entries = new ArrayList<>();
        try (Stream<Path> files = Files.list(folder)) {
            for (Path file : files.toList()) entries.add(new Entry(file, Files.size(file), Files.getLastModifiedTime(file)));
        }
        long total = entries.stream().mapToLong(Entry::size).sum();
        entries.sort(Comparator.comparing(Entry::used));
        for (Entry entry : entries) {
            if (total <= maxBytes) return;
            if (entry.path.getFileName().toString().equals(keep)) continue;
            try {
                Files.deleteIfExists(entry.path);
                total -= entry.size;
            } catch (IOException e) {
                // Windows refuses to delete a file that is playing. It goes next time.
                CommunicationsCraft.LOGGER.debug("Could not delete {}", entry.path, e);
            }
        }
    }
}
