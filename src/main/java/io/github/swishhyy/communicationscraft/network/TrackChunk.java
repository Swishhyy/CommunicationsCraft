package io.github.swishhyy.communicationscraft.network;

import io.github.swishhyy.communicationscraft.CommunicationsCraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** The next part of a requested track. Parts arrive in order. */
public record TrackChunk(String hash, byte[] data) implements CustomPacketPayload {
    public static final int MAX_BYTES = 512 * 1024;
    public static final Type<TrackChunk> TYPE = new Type<>(CommunicationsCraft.id("track_chunk"));
    public static final StreamCodec<FriendlyByteBuf, TrackChunk> CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(64), TrackChunk::hash, ByteBufCodecs.byteArray(MAX_BYTES), TrackChunk::data, TrackChunk::new);

    @Override
    public Type<TrackChunk> type() {
        return TYPE;
    }
}
