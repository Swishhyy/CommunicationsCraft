package io.github.swishhyy.communicationscraft.network;

import io.github.swishhyy.communicationscraft.CommunicationsCraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** A client asks for a track of the server's playlist. */
public record TrackRequest(String hash) implements CustomPacketPayload {
    public static final Type<TrackRequest> TYPE = new Type<>(CommunicationsCraft.id("track_request"));
    public static final StreamCodec<FriendlyByteBuf, TrackRequest> CODEC =
            ByteBufCodecs.stringUtf8(64).map(TrackRequest::new, TrackRequest::hash).cast();

    @Override
    public Type<TrackRequest> type() {
        return TYPE;
    }
}
