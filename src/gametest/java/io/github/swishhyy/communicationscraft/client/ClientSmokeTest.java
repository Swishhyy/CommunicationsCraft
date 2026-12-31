package io.github.swishhyy.communicationscraft.client;

import java.util.List;
import java.util.function.Consumer;
import io.github.swishhyy.communicationscraft.CommunicationsCraft;
import io.github.swishhyy.communicationscraft.ModContent;
import io.github.swishhyy.communicationscraft.block.CoalGeneratorBlockEntity;
import io.github.swishhyy.communicationscraft.block.TowerBaseBlockEntity;
import io.github.swishhyy.communicationscraft.block.TowerBaseBlockEntity.Status;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Started by the clientSmoke run: plays through a small scene in a real client and saves screenshots. */
@EventBusSubscriber(modid = CommunicationsCraft.ID, value = Dist.CLIENT)
public final class ClientSmokeTest {
    private static final boolean ENABLED = Boolean.getBoolean("communicationscraft.smoke");
    private static final BlockPos BASE = new BlockPos(0, -60, 0);
    private static final BlockPos GENERATOR = BASE.west(4);
    private static final BlockPos RECEIVER = BASE.east(3);
    private static final int MAST = 9;

    private static boolean started;
    private static int ticks;

    private ClientSmokeTest() {}

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        if (!ENABLED) return;
        Minecraft minecraft = Minecraft.getInstance();
        try {
            if (!started && minecraft.screen instanceof TitleScreen && minecraft.getOverlay() == null) {
                started = true;
                createWorld(minecraft);
            } else if (minecraft.player != null && minecraft.level != null) {
                step(minecraft, ticks++);
            }
        } catch (RuntimeException | AssertionError e) {
            CommunicationsCraft.LOGGER.error("Client smoke test failed", e);
            minecraft.stop();
        }
    }

    private static void createWorld(Minecraft minecraft) {
        LevelSettings settings = new LevelSettings("smoke", GameType.CREATIVE, false, Difficulty.PEACEFUL, true,
                new GameRules(), WorldDataConfiguration.DEFAULT);
        minecraft.createWorldOpenFlows().createFreshLevel("smoke" + System.currentTimeMillis(), settings,
                new WorldOptions(1, false, false),
                registries -> registries.registryOrThrow(Registries.WORLD_PRESET)
                        .getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(),
                minecraft.screen);
    }

    private static void step(Minecraft minecraft, int tick) {
        switch (tick) {
            case 40 -> onServer(minecraft, ClientSmokeTest::build);
            case 110 -> shot(minecraft, "1_booting");
            case 260 -> {
                TowerBaseBlockEntity base = (TowerBaseBlockEntity) minecraft.level.getBlockEntity(BASE);
                check(base.status() == Status.ON_AIR, "tower on air on the client, but it is " + base.status());
                check(base.range() > 0, "client knows the range");
                shot(minecraft, "2_on_air");
            }
            case 340 -> check(ClientRadio.isPlayingMusic(RECEIVER), "the receiver plays the downloaded track");
            case 341 -> ClientHooks.openTowerScreen(BASE);
            case 350 -> shot(minecraft, "3_tower_screen");
            case 351 -> ClientHooks.openReceiverScreen(RECEIVER);
            case 360 -> {
                check(ClientRadio.state(RECEIVER).filter(s -> s.slot().isPresent()).isPresent(), "receiver screen has a track");
                shot(minecraft, "4_receiver_screen");
            }
            case 361 -> {
                minecraft.setScreen(null);
                onServer(minecraft, player -> look(player, 3.5, -58, -3.5, 35, 30));
            }
            case 365 -> minecraft.player.getInventory().selected = 8;
            case 380 -> shot(minecraft, "5_close_up");
            case 381 -> onServer(minecraft, player -> look(player, -3.5, -60, -2.5, 0, 20));
            case 390 -> onServer(minecraft, player ->
                    player.openMenu((CoalGeneratorBlockEntity) player.serverLevel().getBlockEntity(GENERATOR)));
            case 409 -> {
                check(minecraft.screen instanceof CoalGeneratorScreen, "generator screen opens");
                shot(minecraft, "6_generator_screen");
            }
            case 410 -> {
                minecraft.player.closeContainer();
                onServer(minecraft, player -> player.serverLevel().setBlockAndUpdate(
                        RECEIVER, ModContent.CABLE.get().defaultBlockState()));
            }
            case 430 -> {
                check(!ClientRadio.isPlayingMusic(RECEIVER), "a removed receiver is silent");
                CommunicationsCraft.LOGGER.info("Client smoke test passed");
                minecraft.stop();
            }
            default -> {}
        }
    }

    private static void build(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        level.setDayTime(12_400);
        place(level, BASE, ModContent.TOWER_BASE.get());
        for (int i = 1; i <= MAST; i++) place(level, BASE.above(i), ModContent.MAST.get());
        place(level, BASE.above(MAST + 1), ModContent.FM_ANTENNA.get());
        place(level, GENERATOR, ModContent.COAL_GENERATOR.get());
        for (int i = 1; i < 4; i++) place(level, BASE.west(i), ModContent.CABLE.get());
        place(level, BASE.east(), ModContent.CABLE.get());
        place(level, BASE.east().north(), ModContent.CABLE.get());
        place(level, BASE.east().north(2), ModContent.MICROPHONE.get());
        place(level, RECEIVER, ModContent.RADIO_RECEIVER.get());
        for (DyeColor color : DyeColor.values()) {
            place(level, new BlockPos(color.getId() % 8 - 4, -60 + color.getId() / 8, 4), ModContent.FRAMING.get(color).get());
        }
        ((CoalGeneratorBlockEntity) level.getBlockEntity(GENERATOR)).fuel().insertItem(0, new ItemStack(Items.COAL, 32), false);
        ((TowerBaseBlockEntity) level.getBlockEntity(BASE)).energy().receiveEnergy(30_000, false);
        List.of(ModContent.TOWER_BASE, ModContent.MAST, ModContent.FM_ANTENNA, ModContent.CABLE, ModContent.COAL_GENERATOR,
                        ModContent.RADIO_RECEIVER, ModContent.MICROPHONE, ModContent.FRAMING.get(DyeColor.ORANGE))
                .forEach(block -> player.getInventory().add(block.toStack()));
        ItemStack walkie = ModContent.WALKIE_TALKIE.toStack();
        walkie.set(ModContent.TRANSMITTING.get(), true);
        player.getInventory().setItem(8, walkie);
        look(player, 0.5, -58, -9.5, 0, -8);
    }

    private static void place(ServerLevel level, BlockPos pos, Block block) {
        // Placed like a player would, so cables connect to what is already there.
        level.setBlockAndUpdate(pos, Block.updateFromNeighbourShapes(block.defaultBlockState(), level, pos));
    }

    private static void look(ServerPlayer player, double x, double y, double z, float yaw, float pitch) {
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
        player.teleportTo(player.serverLevel(), x, y, z, yaw, pitch);
    }

    private static void onServer(Minecraft minecraft, Consumer<ServerPlayer> action) {
        var server = minecraft.getSingleplayerServer();
        server.execute(() -> action.accept(server.getPlayerList().getPlayer(minecraft.player.getUUID())));
    }

    private static void shot(Minecraft minecraft, String name) {
        Screenshot.grab(minecraft.gameDirectory, name + ".png", minecraft.getMainRenderTarget(), message -> {});
    }

    private static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError("Expected: " + what);
    }
}
