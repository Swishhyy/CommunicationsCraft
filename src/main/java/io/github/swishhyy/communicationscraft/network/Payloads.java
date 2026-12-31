package io.github.swishhyy.communicationscraft.network;

import io.github.swishhyy.communicationscraft.block.RadioReceiverBlockEntity;
import io.github.swishhyy.communicationscraft.block.TowerBaseBlockEntity;
import io.github.swishhyy.communicationscraft.client.ClientRadio;
import io.github.swishhyy.communicationscraft.radio.TrackSender;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringUtil;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class Payloads {
    private Payloads() {}

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        // Keep these as lambdas: a method reference would load client classes on a dedicated server.
        registrar.playToClient(ReceiverState.TYPE, ReceiverState.CODEC, (payload, context) -> ClientRadio.onState(payload));
        registrar.playToClient(TrackChunk.TYPE, TrackChunk.CODEC, (payload, context) -> ClientRadio.onChunk(payload));
        registrar.playToServer(TrackRequest.TYPE, TrackRequest.CODEC,
                (payload, context) -> TrackSender.start((ServerPlayer) context.player(), payload.hash()));
        registrar.playToServer(ConfigureTower.TYPE, ConfigureTower.CODEC, (payload, context) -> {
            if (canEdit(context.player(), payload.pos())
                    && context.player().level().getBlockEntity(payload.pos()) instanceof TowerBaseBlockEntity base) {
                base.configure(StringUtil.filterText(payload.name()), payload.frequency());
            }
        });
        registrar.playToServer(ConfigureReceiver.TYPE, ConfigureReceiver.CODEC, (payload, context) -> {
            if (canEdit(context.player(), payload.pos())
                    && context.player().level().getBlockEntity(payload.pos()) instanceof RadioReceiverBlockEntity receiver) {
                receiver.configure(payload.frequency(), payload.volume(), payload.on());
            }
        });
    }

    private static boolean canEdit(Player player, BlockPos pos) {
        return !player.isSpectator() && player.canInteractWithBlock(pos, 4.0);
    }
}
