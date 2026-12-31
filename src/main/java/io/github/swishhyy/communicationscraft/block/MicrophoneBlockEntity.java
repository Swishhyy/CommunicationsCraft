package io.github.swishhyy.communicationscraft.block;

import java.util.Optional;
import io.github.swishhyy.communicationscraft.Config;
import io.github.swishhyy.communicationscraft.ModContent;
import io.github.swishhyy.communicationscraft.radio.RadioServer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

public final class MicrophoneBlockEntity extends BlockEntity {
    private Optional<BlockPos> station = Optional.empty();

    public MicrophoneBlockEntity(BlockPos pos, BlockState state) {
        super(ModContent.MICROPHONE_ENTITY.get(), pos, state);
    }

    void serverTick() {
        if (!isSwitchedOn() || level.getGameTime() % 20 != 0) return;
        findStation();
        if (station.isEmpty()) return;
        Component warning = Component.translatable("communicationscraft.microphone.on_air");
        for (ServerPlayer player : ((ServerLevel) level).players()) {
            if (hears(player)) player.displayClientMessage(warning, true);
        }
    }

    /** @return message for the player */
    Component toggle() {
        if (!isSwitchedOn()) {
            if (!RadioServer.hasVoice()) return Component.translatable("communicationscraft.needs_voicechat");
            Optional<TowerBaseBlockEntity> base = CableNetwork.findBase(level, worldPosition);
            if (base.isEmpty()) return Component.translatable("communicationscraft.microphone.no_base");
            if (!base.get().onAir()) return Component.translatable("communicationscraft.microphone.tower_off");
        }
        boolean on = !isSwitchedOn();
        level.setBlockAndUpdate(worldPosition, getBlockState().setValue(BlockStateProperties.LIT, on));
        findStation();
        return Component.translatable("communicationscraft.microphone." + (on ? "on_air" : "off"));
    }

    private void findStation() {
        station = isSwitchedOn()
                ? CableNetwork.findBase(level, worldPosition).filter(TowerBaseBlockEntity::onAir).map(BlockEntity::getBlockPos)
                : Optional.empty();
    }

    private boolean isSwitchedOn() {
        return getBlockState().getValue(BlockStateProperties.LIT);
    }

    /** The tower this microphone is live on, if any. */
    public Optional<BlockPos> station() {
        return isSwitchedOn() ? station : Optional.empty();
    }

    public boolean hears(ServerPlayer player) {
        double radius = Config.MIC_RADIUS.get();
        return !player.isSpectator() && player.distanceToSqr(worldPosition.getCenter()) <= radius * radius;
    }

    @Override
    public void onLoad() {
        super.onLoad();
        RadioServer.addDevice(this);
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        RadioServer.removeDevice(this);
    }
}
