package io.github.swishhyy.communicationscraft.network;

import java.util.List;
import io.github.swishhyy.communicationscraft.CommunicationsCraft;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Towers for map mods, sent when the list changes. */
public record TowerList(List<MapView.Blip> towers) implements CustomPacketPayload {
    public static final Type<TowerList> TYPE = new Type<>(CommunicationsCraft.id("tower_list"));
    public static final StreamCodec<FriendlyByteBuf, TowerList> CODEC =
            MapView.Blip.CODEC.apply(ByteBufCodecs.list(256)).map(TowerList::new, TowerList::towers);

    @Override
    public Type<TowerList> type() {
        return TYPE;
    }
}
