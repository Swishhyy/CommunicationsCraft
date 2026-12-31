package io.github.swishhyy.communicationscraft.network;

import io.github.swishhyy.communicationscraft.CommunicationsCraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Sent again and again while the screen of a GPS or handheld radar is open. */
public record MapRequest(boolean radar, int zoom) implements CustomPacketPayload {
    public static final Type<MapRequest> TYPE = new Type<>(CommunicationsCraft.id("map_request"));
    public static final StreamCodec<ByteBuf, MapRequest> CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, MapRequest::radar, ByteBufCodecs.VAR_INT, MapRequest::zoom, MapRequest::new);

    @Override
    public Type<MapRequest> type() {
        return TYPE;
    }
}
