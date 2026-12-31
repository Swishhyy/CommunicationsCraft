package io.github.swishhyy.communicationscraft.network;

import java.util.Optional;
import io.github.swishhyy.communicationscraft.CommunicationsCraft;
import io.github.swishhyy.communicationscraft.block.CodedBlockEntity;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** @param pos the machine, or empty for the item in the main or off hand */
public record ConfigureCode(Optional<BlockPos> pos, boolean offHand, String code, String message) implements CustomPacketPayload {
    public static final Type<ConfigureCode> TYPE = new Type<>(CommunicationsCraft.id("configure_code"));
    public static final StreamCodec<ByteBuf, ConfigureCode> CODEC = StreamCodec.composite(
            ByteBufCodecs.optional(BlockPos.STREAM_CODEC), ConfigureCode::pos,
            ByteBufCodecs.BOOL, ConfigureCode::offHand,
            ByteBufCodecs.stringUtf8(CodedBlockEntity.MAX_CODE), ConfigureCode::code,
            ByteBufCodecs.stringUtf8(CodedBlockEntity.MAX_MESSAGE), ConfigureCode::message, ConfigureCode::new);

    @Override
    public Type<ConfigureCode> type() {
        return TYPE;
    }
}
