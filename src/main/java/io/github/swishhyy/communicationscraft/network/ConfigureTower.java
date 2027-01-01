package io.github.swishhyy.communicationscraft.network;

import io.github.swishhyy.communicationscraft.CommunicationsCraft;
import io.github.swishhyy.communicationscraft.block.TowerBaseBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public record ConfigureTower(BlockPos pos, String name, int frequency, int adEvery, boolean locked) implements CustomPacketPayload {
    public static final Type<ConfigureTower> TYPE = new Type<>(CommunicationsCraft.id("configure_tower"));
    public static final StreamCodec<FriendlyByteBuf, ConfigureTower> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, ConfigureTower::pos,
            ByteBufCodecs.stringUtf8(TowerBaseBlockEntity.MAX_NAME), ConfigureTower::name,
            ByteBufCodecs.VAR_INT, ConfigureTower::frequency,
            ByteBufCodecs.VAR_INT, ConfigureTower::adEvery,
            ByteBufCodecs.BOOL, ConfigureTower::locked, ConfigureTower::new);

    @Override
    public Type<ConfigureTower> type() {
        return TYPE;
    }
}
