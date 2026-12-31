package io.github.swishhyy.communicationscraft.block;

import java.util.Optional;
import io.github.swishhyy.communicationscraft.Config;
import io.github.swishhyy.communicationscraft.ModContent;
import io.github.swishhyy.communicationscraft.radio.RadioServer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** The red light shows nearby players that they are being picked up. */
public final class MicrophoneBlockEntity extends DeviceBlockEntity {
    private Optional<BlockPos> station = Optional.empty();

    public MicrophoneBlockEntity(BlockPos pos, BlockState state) {
        super(ModContent.MICROPHONE_ENTITY.get(), pos, state);
    }

    @Override
    void serverTick() {
        if (!isLit() || level.getGameTime() % 20 != 0) return;
        findStation();
        if (station.isEmpty()) return;
        Component warning = Component.translatable("communicationscraft.microphone.on_air");
        for (ServerPlayer player : ((ServerLevel) level).players()) {
            if (hears(player)) player.displayClientMessage(warning, true);
        }
    }

    @Override
    void use(Player player) {
        if (!level.isClientSide) player.displayClientMessage(toggle(), true);
    }

    /** @return message for the player */
    private Component toggle() {
        if (!isLit()) {
            if (!RadioServer.hasVoice()) return Component.translatable("communicationscraft.needs_voicechat");
            Optional<TowerBaseBlockEntity> base = CableNetwork.findBase(level, worldPosition);
            if (base.isEmpty()) return Component.translatable("communicationscraft.microphone.no_base");
            if (!base.get().onAir()) return Component.translatable("communicationscraft.microphone.tower_off");
        }
        setLit(!isLit());
        findStation();
        return Component.translatable("communicationscraft.microphone." + (isLit() ? "on_air" : "off"));
    }

    private void findStation() {
        station = isLit()
                ? CableNetwork.findBase(level, worldPosition).filter(TowerBaseBlockEntity::onAir).map(BlockEntity::getBlockPos)
                : Optional.empty();
    }

    /** The tower this microphone is live on, if any. */
    public Optional<BlockPos> station() {
        return isLit() ? station : Optional.empty();
    }

    public boolean hears(ServerPlayer player) {
        return isNear(player, worldPosition);
    }

    /** Whether a machine at a place picks up a player's voice. */
    public static boolean isNear(ServerPlayer player, BlockPos machine) {
        double radius = Config.MIC_RADIUS.get();
        return !player.isSpectator() && player.distanceToSqr(machine.getCenter()) <= radius * radius;
    }
}
