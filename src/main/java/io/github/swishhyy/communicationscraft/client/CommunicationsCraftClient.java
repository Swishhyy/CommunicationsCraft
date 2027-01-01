package io.github.swishhyy.communicationscraft.client;

import io.github.swishhyy.communicationscraft.CommunicationsCraft;
import io.github.swishhyy.communicationscraft.ModContent;
import io.github.swishhyy.communicationscraft.compat.xaero.XaeroCompat;
import io.github.swishhyy.communicationscraft.item.WalkieTalkieItem;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.world.item.DyeColor;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = CommunicationsCraft.ID, dist = Dist.CLIENT)
public final class CommunicationsCraftClient {
    public CommunicationsCraftClient(IEventBus modBus) {
        modBus.addListener((EntityRenderersEvent.RegisterRenderers event) -> {
            event.registerBlockEntityRenderer(ModContent.TOWER_BASE_ENTITY.get(), context -> new TowerRenderer());
            event.registerBlockEntityRenderer(ModContent.RADAR_SCREEN_ENTITY.get(), context -> new RadarScreenRenderer());
            event.registerBlockEntityRenderer(ModContent.STATION_SIGN_ENTITY.get(), context -> new StationSignRenderer());
        });
        modBus.addListener((RegisterMenuScreensEvent event) ->
                event.register(ModContent.COAL_GENERATOR_MENU.get(), CoalGeneratorScreen::new));
        modBus.addListener((RegisterColorHandlersEvent.Block event) -> {
            for (DyeColor color : DyeColor.values()) {
                event.register((state, level, pos, tint) -> color.getTextureDiffuseColor(), ModContent.FRAMING.get(color).get());
            }
        });
        modBus.addListener((RegisterColorHandlersEvent.Item event) -> {
            for (DyeColor color : DyeColor.values()) {
                event.register((stack, tint) -> color.getTextureDiffuseColor(), ModContent.FRAMING.get(color).get());
            }
        });
        // Shows the walkie-talkie's red light while it is switched to talk.
        modBus.addListener((FMLClientSetupEvent event) -> event.enqueueWork(() -> ItemProperties.register(
                ModContent.WALKIE_TALKIE.get(), CommunicationsCraft.id("transmitting"),
                (stack, level, entity, seed) -> WalkieTalkieItem.isTransmitting(stack) ? 1 : 0)));
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> {
            ClientRadio.tick();
            ClientUpload.tick();
            ClientMaps.tick();
            MapMarkers.tick();
        });
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> {
            ClientRadio.reset();
            ClientUpload.reset();
            ClientMaps.reset();
            MapMarkers.reset();
            PhoneScreen.reset();
        });
        NeoForge.EVENT_BUS.addListener(ClientUpload::registerCommand);
        if (ModList.get().isLoaded("xaerominimap")) XaeroCompat.register();
    }
}
