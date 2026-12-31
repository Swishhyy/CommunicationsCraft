package io.github.swishhyy.communicationscraft.network;

import io.github.swishhyy.communicationscraft.CommunicationsCraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** The next part of an upload. */
public record UploadChunk(byte[] data) implements CustomPacketPayload {
    public static final Type<UploadChunk> TYPE = new Type<>(CommunicationsCraft.id("upload_chunk"));
    /** The game refuses larger packets from clients than 32 KB. */
    public static final int MAX_BYTES = 30_000;
    public static final StreamCodec<FriendlyByteBuf, UploadChunk> CODEC =
            ByteBufCodecs.byteArray(MAX_BYTES).map(UploadChunk::new, UploadChunk::data).cast();

    @Override
    public Type<UploadChunk> type() {
        return TYPE;
    }
}
