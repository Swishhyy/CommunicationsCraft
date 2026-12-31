package io.github.swishhyy.communicationscraft.radio;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/** @param hash lower case SHA-256 of the file, also its name in the client cache */
public record Track(String hash, String title, AudioFormatType format, long size, long durationMs) {
    public static final int MAX_TITLE = 128;

    private static final Codec<Long> POSITIVE =
            Codec.LONG.validate(v -> v > 0 ? DataResult.success(v) : DataResult.error(() -> "Not positive: " + v));
    private static final Codec<String> HASH =
            Codec.STRING.validate(h -> isHash(h) ? DataResult.success(h) : DataResult.error(() -> "Bad track hash"));
    private static final Codec<AudioFormatType> FORMAT = Codec.STRING.comapFlatMap(
            name -> AudioFormatType.fromFileName("." + name).map(DataResult::success)
                    .orElseGet(() -> DataResult.error(() -> "Unknown format " + name)), AudioFormatType::name);
    public static final Codec<Track> CODEC = RecordCodecBuilder.create(i -> i.group(
            HASH.fieldOf("hash").forGetter(Track::hash), Codec.STRING.fieldOf("title").forGetter(Track::title),
            FORMAT.fieldOf("format").forGetter(Track::format), POSITIVE.fieldOf("size").forGetter(Track::size),
            POSITIVE.fieldOf("duration").forGetter(Track::durationMs)).apply(i, Track::new));
    public static final StreamCodec<ByteBuf, Track> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(64), Track::hash, ByteBufCodecs.stringUtf8(MAX_TITLE), Track::title,
            ByteBufCodecs.idMapper(i -> AudioFormatType.values()[i], AudioFormatType::ordinal), Track::format,
            ByteBufCodecs.VAR_LONG, Track::size, ByteBufCodecs.VAR_LONG, Track::durationMs, Track::new);

    public Track {
        // The hash becomes a file name on the client, so never let a server send a path.
        if (!isHash(hash)) throw new IllegalArgumentException("Bad track hash");
        if (size <= 0 || durationMs <= 0) throw new IllegalArgumentException("Empty track");
        if (title.length() > MAX_TITLE) title = title.substring(0, MAX_TITLE);
    }

    private static boolean isHash(String text) {
        return text.matches("[0-9a-f]{64}");
    }
}
