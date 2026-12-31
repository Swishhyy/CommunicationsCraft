package io.github.swishhyy.communicationscraft.network;

import io.github.swishhyy.communicationscraft.CommunicationsCraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record ConfigureReceiver(BlockPos pos, int frequency, int volume, boolean on) implements CustomPacketPayload {
    public static final Type<ConfigureReceiver> TYPE = new Type<>(CommunicationsCraft.id("configure_receiver"));
    public static final StreamCodec<FriendlyByteBuf, ConfigureReceiver> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, ConfigureReceiver::pos,
            ByteBufCodecs.VAR_INT, ConfigureReceiver::frequency,
            ByteBufCodecs.VAR_INT, ConfigureReceiver::volume,
            ByteBufCodecs.BOOL, ConfigureReceiver::on, ConfigureReceiver::new);

    @Override
    public Type<ConfigureReceiver> type() {
        return TYPE;
    }
}
