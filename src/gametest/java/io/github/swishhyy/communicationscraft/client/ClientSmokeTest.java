package io.github.swishhyy.communicationscraft.client;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import io.github.swishhyy.communicationscraft.CommunicationsCraft;
import io.github.swishhyy.communicationscraft.Config;
import io.github.swishhyy.communicationscraft.ModContent;
import io.github.swishhyy.communicationscraft.block.CoalGeneratorBlockEntity;
import io.github.swishhyy.communicationscraft.block.CodedBlockEntity;
import io.github.swishhyy.communicationscraft.block.RadarScreenBlockEntity;
import io.github.swishhyy.communicationscraft.block.TowerBaseBlockEntity.Status;
import io.github.swishhyy.communicationscraft.block.TowerBaseBlockEntity;
import io.github.swishhyy.communicationscraft.network.MapView;
import io.github.swishhyy.communicationscraft.radio.MusicLibrary;
import io.github.swishhyy.communicationscraft.radio.TowerModule;
import io.github.swishhyy.communicationscraft.radio.TrackStore;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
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
    private static final BlockPos SCREEN = BASE.offset(5, 0, 0);
    private static final BlockPos SPEAKER = BASE.offset(6, 0, 1);
    private static boolean speakerPlayed;
    private static final int MAST = 9;

    private static Path upload;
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
        // For a while, because it is silent for a moment between two songs.
        if (tick >= 500 && tick < 570) speakerPlayed |= ClientRadio.isPlayingMusic(SPEAKER);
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
                onServer(minecraft, ClientSmokeTest::buildGadgets);
            }
            case 520 -> {
                RadarScreenBlockEntity screen = (RadarScreenBlockEntity) minecraft.level.getBlockEntity(SCREEN);
                check(screen.isController() && screen.width() == 3 && screen.height() == 2, "the panels form one screen");
                check(ClientMaps.find(Optional.of(SCREEN)).isPresent(), "the radar screen has a picture");
                shot(minecraft, "7_radar_screen");
            }
            case 521 -> onServer(minecraft, player -> ((RadarScreenBlockEntity) player.serverLevel().getBlockEntity(SCREEN))
                    .setMode(RadarScreenBlockEntity.Mode.STATUS));
            case 570 -> {
                check(speakerPlayed, "the speaker plays its tower, but it has "
                        + ClientRadio.state(SPEAKER) + " from a tower " + ((TowerBaseBlockEntity) minecraft.level.getBlockEntity(BASE)).status());
                shot(minecraft, "8_status_screen");
            }
            case 571 -> onServer(minecraft, player -> look(player, 13, -58.8, -2.4, 0, 30));
            case 585 -> shot(minecraft, "9_machines");
            case 586 -> onServer(minecraft, player -> look(player, 17.5, -58.8, -2.4, 0, 30));
            case 595 -> shot(minecraft, "9_more_machines");
            case 596 -> onServer(minecraft, player -> look(player, 4.5, -52, -3.5, 50, 15));
            case 608 -> shot(minecraft, "10_modules");
            case 609 -> ClientHooks.openTowerScreen(BASE);
            case 615 -> shot(minecraft, "10_tower_screen");
            case 616 -> ClientHooks.openMap(false);
            case 640 -> {
                check(ClientMaps.find(Optional.empty()).filter(p -> p.view.colors().length > 0).isPresent(), "GPS shows a map");
                shot(minecraft, "11_gps");
            }
            case 641 -> ClientHooks.openMap(true);
            case 670 -> shot(minecraft, "12_handheld_radar");
            case 671 -> ClientHooks.openPhone();
            case 690 -> {
                check(!PhoneScreen.state().number().isEmpty(), "the phone has a number");
                check(PhoneScreen.state().signal(), "the phone has a signal");
                shot(minecraft, "13_phone");
            }
            case 691 -> ClientHooks.openCodeScreen(BASE.offset(11, 0, 0));
            case 700 -> {
                check(minecraft.screen instanceof CodeScreen, "code screen opens");
                shot(minecraft, "14_code_screen");
                minecraft.setScreen(null);
            }
            case 705 -> {
                Config.UPLOAD_ACCESS.set(Config.UploadAccess.EVERYONE);
                Path song = MusicLibrary.folder().resolve("Test Tone.mp3");
                byte[] music;
                try {
                    // One byte more, or it would be the same track as the one in the folder.
                    music = Arrays.copyOf(Files.readAllBytes(song), (int) Files.size(song) + 1);
                    upload = Files.write(minecraft.gameDirectory.toPath().resolve("My Upload.mp3"), music);
                } catch (IOException e) {
                    throw new IllegalStateException(e);
                }
                minecraft.player.connection.sendCommand("radio upload " + upload);
            }
            case 715 -> {
                check(minecraft.screen instanceof ConfirmScreen, "an upload asks first");
                shot(minecraft, "15_upload_question");
            }
            case 725 -> {
                check(uploads(minecraft) == 0, "nothing is sent without an answer");
                Button yes = (Button) minecraft.screen.children().getFirst();
                yes.active = true;
                yes.onPress();
            }
            case 900 -> {
                check(uploads(minecraft) == 1, "the confirmed file arrived");
                check(MusicLibrary.playlist().tracks().size() == 2, "the upload is in the rotation");
                // Not a client command, so it has to get through to the server.
                minecraft.player.connection.sendCommand("radio delete "
                        + TrackStore.get(minecraft.getSingleplayerServer()).entries().iterator().next().track().hash().substring(0, 8));
            }
            case 920 -> {
                check(uploads(minecraft) == 0, "server commands still work next to the client command");
                check(MapMarkers.shown().stream().anyMatch(b -> b.kind() == MapView.Kind.TOWER) || !MapMarkers.hasListeners(),
                        "map mods know the tower");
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

    private static long uploads(Minecraft minecraft) {
        return TrackStore.get(minecraft.getSingleplayerServer()).entries().size();
    }

    private static void buildGadgets(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        for (TowerModule module : TowerModule.values()) {
            level.setBlockAndUpdate(BASE.above(8 - module.ordinal() / 2).relative(module.ordinal() % 2 == 0 ? Direction.NORTH : Direction.EAST),
                    ModContent.MODULES.get(module).get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING,
                            module.ordinal() % 2 == 0 ? Direction.NORTH : Direction.EAST));
        }
        // Facing north, so the bottom left panel for a viewer is the one farthest east.
        for (int x = 0; x < 3; x++) for (int y = 0; y < 2; y++) place(level, SCREEN.offset(-x, y, 0), ModContent.RADAR_SCREEN.get());
        for (int x = 2; x <= 5; x++) place(level, BASE.offset(x, 0, 1), ModContent.CABLE.get());
        place(level, BASE.offset(1, 0, 1), ModContent.CABLE.get());
        place(level, BASE.offset(2, 1, 1), ModContent.STATION_SIGN.get());
        place(level, SPEAKER, ModContent.SPEAKER.get());
        List<Block> machines = List.of(ModContent.TAPE_RECORDER.get(), ModContent.REMOTE_TRANSMITTER.get(), ModContent.REMOTE_RECEIVER.get(),
                ModContent.ALERT_SENSOR.get(), ModContent.JAMMER.get(), ModContent.AM_ANTENNA.get(), ModContent.SIREN.get(),
                ModContent.WARNING_LIGHT.get(), ModContent.GUY_WIRE.get(), ModContent.CATWALK.get());
        for (int i = 0; i < machines.size(); i++) place(level, BASE.offset(10 + i, 0, 0), machines.get(i));
        ((TowerBaseBlockEntity) level.getBlockEntity(BASE)).energy().receiveEnergy(50_000, false);
        ((CodedBlockEntity) level.getBlockEntity(BASE.offset(11, 0, 0))).configure("front door", "");
        Pig pig = EntityType.PIG.create(level);
        pig.moveTo(8, -60, -12);
        level.addFreshEntity(pig);
        player.getInventory().clearContent();
        List.of(ModContent.TAPE, ModContent.REMOTE, ModContent.PAGER, ModContent.GPS, ModContent.HANDHELD_RADAR, ModContent.PHONE)
                .forEach(item -> player.getInventory().add(item.toStack()));
        player.getInventory().add(ModContent.SPEAKER.toStack());
        look(player, 4.5, -59.6, -5.5, 0, 0);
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
