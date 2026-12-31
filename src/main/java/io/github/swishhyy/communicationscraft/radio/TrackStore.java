package io.github.swishhyy.communicationscraft.radio;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import io.github.swishhyy.communicationscraft.CommunicationsCraft;
import io.github.swishhyy.communicationscraft.Config;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;

/** Audio made in this world: uploads, tapes and voicemail. Files are named by hash, never by a player. */
public final class TrackStore extends SavedData {
    private static final Factory<TrackStore> FACTORY = new Factory<>(TrackStore::new, TrackStore::load);
    private static final LevelResource FOLDER = new LevelResource("communicationscraft_audio");

    public record Entry(Track track, UUID owner, String ownerName, boolean upload) {
        static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                Track.CODEC.fieldOf("track").forGetter(Entry::track), UUIDUtil.CODEC.fieldOf("owner").forGetter(Entry::owner),
                Codec.STRING.fieldOf("owner_name").forGetter(Entry::ownerName),
                Codec.BOOL.fieldOf("upload").forGetter(Entry::upload)).apply(i, Entry::new));
    }

    private final Map<String, Entry> entries = new LinkedHashMap<>();
    private Path folder;

    public static TrackStore get(MinecraftServer server) {
        TrackStore store = server.overworld().getDataStorage().computeIfAbsent(FACTORY, "communicationscraft_audio");
        store.folder = server.getWorldPath(FOLDER);
        return store;
    }

    public Collection<Entry> entries() {
        return entries.values();
    }

    List<Track> uploads() {
        return entries.values().stream().filter(Entry::upload).map(Entry::track).toList();
    }

    Optional<Path> file(String hash) {
        return entries.containsKey(hash) ? Optional.of(folder.resolve(hash)) : Optional.empty();
    }

    public long uploadedBytes(Optional<UUID> owner) {
        return entries.values().stream().filter(e -> e.upload && owner.map(e.owner::equals).orElse(true))
                .mapToLong(e -> e.track.size()).sum();
    }

    /** Stores a recording made in the game. Empty if the disk is full or the storage limit is reached. */
    public Optional<Track> addRecording(byte[] wav, String title, UUID owner, String ownerName) {
        long used = entries.values().stream().filter(e -> !e.upload).mapToLong(e -> e.track.size()).sum();
        if (used + wav.length > Config.RECORDING_STORAGE_MEGABYTES.get() * 1024L * 1024L) return Optional.empty();
        try {
            Track track = new Track(HexFormat.of().formatHex(MusicLibrary.sha256().digest(wav)), title,
                    AudioFormatType.WAV, wav.length, AudioProbe.durationMs(AudioFormatType.WAV, wav));
            return add(new Entry(track, owner, ownerName, false), wav) ? Optional.of(track) : Optional.empty();
        } catch (IOException e) {
            CommunicationsCraft.LOGGER.error("Could not store a recording", e);
            return Optional.empty();
        }
    }

    boolean add(Entry entry, byte[] data) {
        try {
            Files.createDirectories(folder);
            Files.write(folder.resolve(entry.track.hash()), data);
        } catch (IOException e) {
            CommunicationsCraft.LOGGER.error("Could not write to {}", folder, e);
            return false;
        }
        entries.putIfAbsent(entry.track.hash(), entry);
        setDirty();
        return true;
    }

    public boolean delete(String hash) {
        if (entries.remove(hash) == null) return false;
        setDirty();
        try {
            Files.deleteIfExists(folder.resolve(hash));
        } catch (IOException e) {
            CommunicationsCraft.LOGGER.warn("Could not delete {}", folder.resolve(hash), e);
        }
        return true;
    }

    private static TrackStore load(CompoundTag tag, HolderLookup.Provider registries) {
        TrackStore store = new TrackStore();
        Entry.CODEC.listOf().parse(NbtOps.INSTANCE, tag.get("entries"))
                .resultOrPartial(error -> CommunicationsCraft.LOGGER.error("Damaged audio list: {}", error))
                .ifPresent(list -> list.forEach(e -> store.entries.put(e.track.hash(), e)));
        return store;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.put("entries", Entry.CODEC.listOf().encodeStart(NbtOps.INSTANCE, List.copyOf(entries.values())).getOrThrow());
        return tag;
    }
}
