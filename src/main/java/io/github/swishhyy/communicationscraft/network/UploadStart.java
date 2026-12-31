package io.github.swishhyy.communicationscraft.network;

import io.github.swishhyy.communicationscraft.CommunicationsCraft;
import io.github.swishhyy.communicationscraft.radio.AudioFormatType;
import io.github.swishhyy.communicationscraft.radio.Track;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs;

/** The player confirmed an upload. The server checks it and answers with {@link UploadReply}. */
public record UploadStart(String title, AudioFormatType format, long size) implements CustomPacketPayload {
    public static final Type<UploadStart> TYPE = new Type<>(CommunicationsCraft.id("upload_start"));
    public static final StreamCodec<FriendlyByteBuf, UploadStart> CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(Track.MAX_TITLE), UploadStart::title,
            NeoForgeStreamCodecs.enumCodec(AudioFormatType.class), UploadStart::format,
            ByteBufCodecs.VAR_LONG, UploadStart::size, UploadStart::new);

    @Override
    public Type<UploadStart> type() {
        return TYPE;
    }
}
