package io.github.swishhyy.communicationscraft.network;

import io.github.swishhyy.communicationscraft.CommunicationsCraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs;

/** @param argument the number to call or the hash of the message to delete */
public record PhoneAction(Action action, String argument) implements CustomPacketPayload {
    public static final Type<PhoneAction> TYPE = new Type<>(CommunicationsCraft.id("phone_action"));
    public static final StreamCodec<FriendlyByteBuf, PhoneAction> CODEC = StreamCodec.composite(
            NeoForgeStreamCodecs.enumCodec(Action.class), PhoneAction::action,
            ByteBufCodecs.stringUtf8(64), PhoneAction::argument, PhoneAction::new);

    public enum Action { OPEN, CALL, ANSWER, HANG_UP, DELETE }

    @Override
    public Type<PhoneAction> type() {
        return TYPE;
    }
}
