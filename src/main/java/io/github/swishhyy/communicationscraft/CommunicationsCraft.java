package io.github.swishhyy.communicationscraft;

import com.mojang.logging.LogUtils;
import io.github.swishhyy.communicationscraft.network.Payloads;
import io.github.swishhyy.communicationscraft.radio.MusicLibrary;
import io.github.swishhyy.communicationscraft.radio.RadioServer;
import io.github.swishhyy.communicationscraft.world.AbandonedTowers;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;

@Mod(CommunicationsCraft.ID)
public final class CommunicationsCraft {
    public static final String ID = "communicationscraft";
    public static final Logger LOGGER = LogUtils.getLogger();

    public CommunicationsCraft(IEventBus modBus, ModContainer container) {
        ModContent.register(modBus);
        modBus.addListener(Payloads::register);
        modBus.addListener(ChunkLoading::register);
        container.registerConfig(ModConfig.Type.COMMON, Config.SPEC);
        NeoForge.EVENT_BUS.register(RadioServer.class);
        NeoForge.EVENT_BUS.addListener(AbandonedTowers::chunkLoaded);
        NeoForge.EVENT_BUS.addListener(MusicLibrary::registerCommands);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(ID, path);
    }
}
