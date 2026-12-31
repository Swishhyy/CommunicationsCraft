package io.github.swishhyy.communicationscraft.block;

import java.util.Optional;
import io.github.swishhyy.communicationscraft.ModContent;
import io.github.swishhyy.communicationscraft.radio.TowerNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;

/** Plays the station of the tower or receiver it is wired to, over a larger area than a receiver. */
public final class SpeakerBlockEntity extends RadioOutputBlockEntity {
    private static final int VOLUME_STEP = 25;

    public SpeakerBlockEntity(BlockPos pos, BlockState state) {
        super(ModContent.SPEAKER_ENTITY.get(), pos, state);
    }

    @Override
    public int hearingRange() {
        return 64;
    }

    @Override
    Optional<TowerNetwork.Reception> receive() {
        Optional<TowerBaseBlockEntity> base = CableNetwork.findBase(level, worldPosition);
        if (base.isPresent()) {
            return TowerNetwork.get((ServerLevel) level).station(base.get().getBlockPos())
                    .filter(TowerNetwork.Station::onAir).map(station -> new TowerNetwork.Reception(station, 1));
        }
        return CableNetwork.find(level, worldPosition, RadioReceiverBlockEntity.class)
                .flatMap(RadioReceiverBlockEntity::reception);
    }

    /** Louder with each use, then off. */
    @Override
    void use(Player player) {
        if (level.isClientSide) return;
        volume = volume >= 100 ? 0 : volume + VOLUME_STEP;
        setLit(volume > 0);
        updateSoon();
        player.displayClientMessage(volume == 0 ? Component.translatable("communicationscraft.speaker.off")
                : Component.translatable("communicationscraft.screen.volume", volume), true);
    }
}
