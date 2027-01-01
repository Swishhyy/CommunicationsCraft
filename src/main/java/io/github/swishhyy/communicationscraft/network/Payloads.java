package io.github.swishhyy.communicationscraft.network;

import io.github.swishhyy.communicationscraft.ModContent;
import io.github.swishhyy.communicationscraft.block.CodedBlockEntity;
import io.github.swishhyy.communicationscraft.block.RadioReceiverBlockEntity;
import io.github.swishhyy.communicationscraft.block.TowerBaseBlockEntity;
import io.github.swishhyy.communicationscraft.client.ClientMaps;
import io.github.swishhyy.communicationscraft.client.ClientRadio;
import io.github.swishhyy.communicationscraft.client.ClientUpload;
import io.github.swishhyy.communicationscraft.client.MapMarkers;
import io.github.swishhyy.communicationscraft.client.PhoneScreen;
import io.github.swishhyy.communicationscraft.item.CodeItem;
import io.github.swishhyy.communicationscraft.map.MapViews;
import io.github.swishhyy.communicationscraft.radio.Alerts;
import io.github.swishhyy.communicationscraft.radio.Phones;
import io.github.swishhyy.communicationscraft.radio.TrackSender;
import io.github.swishhyy.communicationscraft.radio.Uploads;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringUtil;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class Payloads {
    private Payloads() {}

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("2");
        // Keep these as lambdas: a method reference would load client classes on a dedicated server.
        registrar.playToClient(ReceiverState.TYPE, ReceiverState.CODEC, (payload, context) -> ClientRadio.onState(payload));
        registrar.playToClient(TrackChunk.TYPE, TrackChunk.CODEC, (payload, context) -> ClientRadio.onChunk(payload));
        registrar.playToClient(UploadReply.TYPE, UploadReply.CODEC, (payload, context) -> ClientUpload.onReply(payload));
        registrar.playToClient(MapView.TYPE, MapView.CODEC, (payload, context) -> ClientMaps.onView(payload));
        registrar.playToClient(TowerList.TYPE, TowerList.CODEC, (payload, context) -> MapMarkers.onTowers(payload));
        registrar.playToClient(PhoneState.TYPE, PhoneState.CODEC, (payload, context) -> PhoneScreen.onState(payload));
        registrar.playToServer(TrackRequest.TYPE, TrackRequest.CODEC,
                (payload, context) -> TrackSender.start((ServerPlayer) context.player(), payload.hash()));
        registrar.playToServer(ConfigureTower.TYPE, ConfigureTower.CODEC, (payload, context) -> {
            if (canEdit(context.player(), payload.pos())
                    && context.player().level().getBlockEntity(payload.pos()) instanceof TowerBaseBlockEntity base) {
                if (!base.mayEdit(context.player())) return;
                base.claim(context.player());
                base.setLocked(payload.locked());
                base.configure(StringUtil.filterText(payload.name()), payload.frequency(), payload.adEvery());
            }
        });
        registrar.playToServer(ConfigureReceiver.TYPE, ConfigureReceiver.CODEC, (payload, context) -> {
            if (canEdit(context.player(), payload.pos())
                    && context.player().level().getBlockEntity(payload.pos()) instanceof RadioReceiverBlockEntity receiver) {
                receiver.configure(payload.frequency(), payload.volume(), payload.on());
            }
        });
        registrar.playToServer(ConfigureCode.TYPE, ConfigureCode.CODEC, (payload, context) -> configureCode(context.player(), payload));
        registrar.playToServer(Sos.TYPE, Sos.CODEC, (payload, context) -> Alerts.sos((ServerPlayer) context.player(), CodeItem.code(
                context.player().getItemInHand(payload.offHand() ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND))));
        registrar.playToServer(MapRequest.TYPE, MapRequest.CODEC,
                (payload, context) -> MapViews.request((ServerPlayer) context.player(), payload));
        registrar.playToServer(PhoneAction.TYPE, PhoneAction.CODEC,
                (payload, context) -> Phones.act((ServerPlayer) context.player(), payload));
        registrar.playToServer(UploadStart.TYPE, UploadStart.CODEC, (payload, context) -> Uploads.start(
                (ServerPlayer) context.player(),
                new UploadStart(StringUtil.filterText(payload.title()).strip(), payload.format(), payload.size())));
        registrar.playToServer(UploadChunk.TYPE, UploadChunk.CODEC,
                (payload, context) -> Uploads.receive((ServerPlayer) context.player(), payload.data()));
    }

    private static void configureCode(Player player, ConfigureCode payload) {
        String code = StringUtil.filterText(payload.code());
        if (payload.pos().isPresent()) {
            if (canEdit(player, payload.pos().get())
                    && player.level().getBlockEntity(payload.pos().get()) instanceof CodedBlockEntity machine) {
                machine.configure(code, StringUtil.filterText(payload.message()));
            }
            return;
        }
        ItemStack stack = player.getItemInHand(payload.offHand() ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        if (stack.getItem() instanceof CodeItem) stack.set(ModContent.CODE.get(), code.strip());
    }

    private static boolean canEdit(Player player, BlockPos pos) {
        return !player.isSpectator() && player.canInteractWithBlock(pos, 4.0);
    }
}
