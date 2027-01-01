package io.github.swishhyy.communicationscraft.network;

import io.github.swishhyy.communicationscraft.CommunicationsCraft;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** A call for help from the pager in a hand. */
public record Sos(boolean offHand) implements CustomPacketPayload {
    public static final Type<Sos> TYPE = new Type<>(CommunicationsCraft.id("sos"));
    public static final StreamCodec<ByteBuf, Sos> CODEC = ByteBufCodecs.BOOL.map(Sos::new, Sos::offHand);

    @Override
    public Type<Sos> type() {
        return TYPE;
    }
}
