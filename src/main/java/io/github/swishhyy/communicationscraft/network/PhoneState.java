package io.github.swishhyy.communicationscraft.network;

import java.util.List;
import io.github.swishhyy.communicationscraft.CommunicationsCraft;
import io.github.swishhyy.communicationscraft.radio.Phones;
import io.github.swishhyy.communicationscraft.radio.Track;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs;

/** What a player's phone shows. */
public record PhoneState(String number, Phones.State state, String other, boolean signal, List<Phones.Message> inbox) implements CustomPacketPayload {
    public static final Type<PhoneState> TYPE = new Type<>(CommunicationsCraft.id("phone_state"));
    private static final StreamCodec<FriendlyByteBuf, Phones.Message> MESSAGE = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(16), Phones.Message::from, Track.STREAM_CODEC, Phones.Message::track, Phones.Message::new);
    public static final StreamCodec<FriendlyByteBuf, PhoneState> CODEC = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(16), PhoneState::number, NeoForgeStreamCodecs.enumCodec(Phones.State.class), PhoneState::state,
            ByteBufCodecs.stringUtf8(16), PhoneState::other, ByteBufCodecs.BOOL, PhoneState::signal,
            MESSAGE.apply(ByteBufCodecs.list(32)), PhoneState::inbox, PhoneState::new);

    @Override
    public Type<PhoneState> type() {
        return TYPE;
    }
}
