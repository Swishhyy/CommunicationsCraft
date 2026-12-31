package io.github.swishhyy.communicationscraft.network;

import io.github.swishhyy.communicationscraft.CommunicationsCraft;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** @param send whether the client may send the file it just asked about; ignored if it did not ask */
public record UploadReply(boolean send, Component message) implements CustomPacketPayload {
    public static final Type<UploadReply> TYPE = new Type<>(CommunicationsCraft.id("upload_reply"));
    public static final StreamCodec<RegistryFriendlyByteBuf, UploadReply> CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL, UploadReply::send, ComponentSerialization.STREAM_CODEC, UploadReply::message, UploadReply::new);

    @Override
    public Type<UploadReply> type() {
        return TYPE;
    }
}
