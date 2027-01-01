package io.github.swishhyy.communicationscraft;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import io.github.swishhyy.communicationscraft.block.CodedBlockEntity;
import io.github.swishhyy.communicationscraft.block.JammerBlockEntity;
import io.github.swishhyy.communicationscraft.block.RadarScreenBlockEntity;
import io.github.swishhyy.communicationscraft.block.RadioReceiverBlockEntity;
import io.github.swishhyy.communicationscraft.block.SpeakerBlockEntity;
import io.github.swishhyy.communicationscraft.block.TapeRecorderBlockEntity;
import io.github.swishhyy.communicationscraft.block.TowerBaseBlockEntity;
import io.github.swishhyy.communicationscraft.item.CodeItem;
import io.github.swishhyy.communicationscraft.map.MapViews;
import io.github.swishhyy.communicationscraft.network.MapView;
import io.github.swishhyy.communicationscraft.network.UploadChunk;
import io.github.swishhyy.communicationscraft.network.UploadStart;
import io.github.swishhyy.communicationscraft.radio.Alerts;
import io.github.swishhyy.communicationscraft.radio.AudioFormatType;
import io.github.swishhyy.communicationscraft.radio.Frequency;
import io.github.swishhyy.communicationscraft.radio.MusicLibrary;
import io.github.swishhyy.communicationscraft.radio.TowerModule;
import io.github.swishhyy.communicationscraft.radio.TowerNetwork;
import io.github.swishhyy.communicationscraft.radio.Track;
import io.github.swishhyy.communicationscraft.radio.TrackStore;
import io.github.swishhyy.communicationscraft.radio.Uploads;
import io.github.swishhyy.communicationscraft.radio.Wav;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Tower modules and everything that works through them. Frequencies 900 to 920 and AM. */
@GameTestHolder(CommunicationsCraft.ID)
@PrefixGameTestTemplate(false)
public final class FeatureGameTests {
    private static final String EMPTY = "empty";
    private static final List<Direction> SIDES = List.of(Direction.EAST, Direction.SOUTH, Direction.WEST, Direction.NORTH);
    private static final BlockPos BASE = new BlockPos(4, 2, 4);
    private static final int BOOT = 400;
    private static final int ON_AIR = 230;

    private FeatureGameTests() {}

    static TowerBaseBlockEntity tower(GameTestHelper helper, int frequency, TowerModule... modules) {
        TowerBaseBlockEntity base = RadioGameTests.tower(helper, 6, frequency);
        for (int i = 0; i < modules.length; i++) mount(helper, BASE, 1 + i / 4, SIDES.get(i % 4), modules[i]);
        return base;
    }

    static void mount(GameTestHelper helper, BlockPos base, int height, Direction side, TowerModule module) {
        helper.setBlock(base.above(height).relative(side), ModContent.MODULES.get(module).get().defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, side));
    }

    private static TowerNetwork network(GameTestHelper helper) {
        return TowerNetwork.get(helper.getLevel());
    }

    @GameTest(template = EMPTY, timeoutTicks = BOOT)
    public static void amReachesFartherOnItsOwnBand(GameTestHelper helper) {
        TowerBaseBlockEntity base = RadioGameTests.tower(helper, 6, 900);
        helper.setBlock(BASE.above(7), ModContent.AM_ANTENNA.get());
        helper.runAfterDelay(ON_AIR, () -> {
            helper.assertTrue(base.onAir() && base.isAm(), "AM tower on air, but it is " + base.status());
            helper.assertValueEqual(base.range(), Config.radius(Config.AM_RANGE, 6), "AM range");
            helper.assertTrue(base.range() > Config.radius(Config.FM_RANGE, 6), "farther than FM");
            helper.assertTrue(Frequency.isAm(base.frequency()), "moved to the AM band");
            base.configure("Talk", Frequency.parse(1230), 0);
            helper.assertTrue(network(helper).find(Frequency.parse(1230), base.getBlockPos()).isPresent(), "heard on AM");
            helper.setBlock(BASE.above(7), ModContent.FM_ANTENNA.get());
        });
        helper.runAfterDelay(ON_AIR + 5, () -> {
            helper.assertFalse(Frequency.isAm(base.frequency()), "back on the FM band");
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = BOOT)
    public static void higherModulesReachFarther(GameTestHelper helper) {
        TowerBaseBlockEntity base = tower(helper, 902, TowerModule.values());
        helper.runAfterDelay(ON_AIR, () -> {
            helper.assertValueEqual(base.modules().keySet(), Set.of(TowerModule.values()), "modules found");
            for (TowerModule module : TowerModule.values()) {
                if (!module.hasRange()) continue;
                int range = Config.radius(module == TowerModule.AE2 ? Config.AE2_RANGE : Config.MODULE_RANGE, 1 + module.ordinal() / 4);
                TowerNetwork.Station station = network(helper).station(base.getBlockPos()).orElseThrow();
                helper.assertTrue(station.covers(module, base.getBlockPos().east(range - 1)), module + " covers its range");
                helper.assertFalse(station.covers(module, base.getBlockPos().east(range + 1)), module + " ends there");
            }
            long powered = Arrays.stream(TowerModule.values()).filter(TowerModule::usesPower).count();
            int before = base.energy().getEnergyStored();
            helper.runAfterDelay(10, () -> {
                int expected = 10 * (Config.TOWER_USAGE.get() + (int) powered * Config.MODULE_USAGE.get() - base.windOutput());
                helper.assertValueEqual(before - base.energy().getEnergyStored(), expected, "energy used with modules");
                helper.setBlock(BASE.above(1).east(), Blocks.AIR);
                helper.runAfterDelay(3, () -> {
                    helper.assertFalse(base.modules().containsKey(TowerModule.REMOTE), "a removed module stops working");
                    helper.succeed();
                });
            });
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = BOOT)
    public static void remoteControlNeedsTheRightCode(GameTestHelper helper) {
        tower(helper, 904, TowerModule.REMOTE);
        BlockPos sender = new BlockPos(1, 2, 1);
        BlockPos receiver = new BlockPos(7, 2, 7);
        BlockPos other = new BlockPos(7, 2, 1);
        helper.setBlock(sender, ModContent.REMOTE_TRANSMITTER.get());
        helper.setBlock(receiver, ModContent.REMOTE_RECEIVER.get());
        helper.setBlock(other, ModContent.REMOTE_RECEIVER.get());
        helper.<CodedBlockEntity>getBlockEntity(sender).configure("door", "");
        helper.<CodedBlockEntity>getBlockEntity(receiver).configure("door", "");
        helper.<CodedBlockEntity>getBlockEntity(other).configure("gate", "");
        helper.setBlock(sender.west(), Blocks.REDSTONE_BLOCK);
        helper.runAfterDelay(20, () -> helper.assertBlockProperty(receiver, BlockStateProperties.LIT, false));
        helper.runAfterDelay(ON_AIR, () -> {
            helper.assertBlockProperty(receiver, BlockStateProperties.LIT, true);
            helper.assertBlockProperty(other, BlockStateProperties.LIT, false);
            helper.assertValueEqual(helper.getLevel().getBestNeighborSignal(helper.absolutePos(receiver).above()), 15, "redstone out");
            helper.setBlock(sender.west(), Blocks.AIR);
            CodeItem.press(helper.getLevel(), helper.absolutePos(sender), "gate");
        });
        helper.runAfterDelay(ON_AIR + 10, () -> {
            helper.assertBlockProperty(receiver, BlockStateProperties.LIT, false);
            helper.assertBlockProperty(other, BlockStateProperties.LIT, true);
            CodeItem.press(helper.getLevel(), helper.absolutePos(sender), "gate");
        });
        helper.runAfterDelay(ON_AIR + 20, () -> {
            helper.assertBlockProperty(other, BlockStateProperties.LIT, false);
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = BOOT)
    public static void alertsReachPagersWithTheCode(GameTestHelper helper) {
        tower(helper, 906, TowerModule.ALERT);
        ServerPlayer guard = RadioGameTests.player(helper, new BlockPos(1, 2, 1));
        ServerPlayer visitor = RadioGameTests.player(helper, new BlockPos(2, 2, 1));
        ItemStack pager = ModContent.PAGER.toStack();
        pager.set(ModContent.CODE.get(), "vault");
        guard.getInventory().setItem(20, pager);
        visitor.getInventory().setItem(20, ModContent.PAGER.toStack());
        BlockPos sensor = helper.absolutePos(BASE);
        helper.assertValueEqual(Alerts.page(helper.getLevel(), sensor, "vault", "Door open"), 0, "paged while the tower is off");
        helper.runAfterDelay(ON_AIR, () -> {
            helper.assertValueEqual(Alerts.page(helper.getLevel(), sensor, "vault", "Door open"), 1, "paged players");
            helper.assertValueEqual(Alerts.page(helper.getLevel(), sensor, "", ""), 0, "no code pages nobody");
            RadioGameTests.remove(guard);
            RadioGameTests.remove(visitor);
            helper.succeed();
        });
    }

    /** In a batch of its own, because it would jam the towers of all other tests. */
    @GameTest(template = EMPTY, timeoutTicks = BOOT, batch = "jammer")
    public static void jammerSilencesRadioAroundIt(GameTestHelper helper) {
        TowerBaseBlockEntity base = tower(helper, 908, TowerModule.GPS);
        BlockPos jammerPos = new BlockPos(1, 2, 1);
        helper.setBlock(jammerPos, ModContent.JAMMER.get());
        JammerBlockEntity jammer = helper.getBlockEntity(jammerPos);
        BlockPos at = base.getBlockPos();
        BlockPos outside = at.east(Config.JAMMER_RADIUS.get() + 20);
        helper.runAfterDelay(ON_AIR, () -> {
            helper.assertTrue(network(helper).find(908, at).isPresent(), "heard before");
            jammer.energy().receiveEnergy(Integer.MAX_VALUE, false);
        });
        helper.runAfterDelay(ON_AIR + 5, () -> {
            helper.assertTrue(jammer.isRunning(), "jammer runs");
            helper.assertTrue(network(helper).find(908, at).isEmpty(), "radio is jammed");
            helper.assertTrue(network(helper).covering(TowerModule.GPS, at).isEmpty(), "GPS is jammed");
            helper.assertTrue(network(helper).find(908, outside).isPresent(), "still heard outside");
            helper.setBlock(jammerPos.above(), Blocks.REDSTONE_BLOCK);
        });
        helper.runAfterDelay(ON_AIR + 10, () -> {
            helper.assertFalse(jammer.isRunning(), "redstone switches it off");
            helper.assertTrue(network(helper).find(908, at).isPresent(), "heard again");
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = BOOT)
    public static void tapesPlayAsAds(GameTestHelper helper) {
        TowerBaseBlockEntity base = tower(helper, 910);
        ServerPlayer player = RadioGameTests.player(helper, new BlockPos(1, 2, 1));
        MinecraftServer server = helper.getLevel().getServer();
        Track track = TrackStore.get(server).addRecording(Wav.encode(new short[24_000], 24_000, 24_000), "Buy bread",
                player.getUUID(), "Tester").orElseThrow();
        ItemStack tape = ModContent.TAPE.toStack(2);
        tape.set(ModContent.TRACK.get(), track);
        player.setItemInHand(InteractionHand.MAIN_HAND, tape);
        base.configure("Ads", 910, 1);
        helper.useBlock(BASE, player);
        // Test players are in creative mode, so the stack stays as it is.
        helper.assertValueEqual(base.tapes().size(), 1, "tapes in the tower");

        BlockPos recorderPos = new BlockPos(1, 2, 7);
        helper.setBlock(recorderPos, ModContent.TAPE_RECORDER.get());
        helper.useBlock(recorderPos, player);
        helper.useBlock(recorderPos, player);
        TapeRecorderBlockEntity recorder = helper.getBlockEntity(recorderPos);
        helper.assertTrue(recorder.isOn(), "recorder plays");
        helper.assertValueEqual(recorder.state().slot().orElseThrow().track(), track, "track on the recorder");
        helper.runAfterDelay(ON_AIR, () -> {
            TowerNetwork.Station station = network(helper).station(base.getBlockPos()).orElseThrow();
            helper.assertValueEqual(station.ads(), List.of(track), "ads of the station");
            CompoundTag saved = base.saveWithoutMetadata(helper.getLevel().registryAccess());
            base.loadWithComponents(saved, helper.getLevel().registryAccess());
            helper.assertValueEqual(base.tapes().size(), 1, "tapes after saving and loading");
            helper.setBlock(BASE, Blocks.AIR);
            helper.assertItemEntityPresent(ModContent.TAPE.get(), BASE, 3);
            RadioGameTests.remove(player);
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = BOOT)
    public static void speakersPlayWhatTheyAreWiredTo(GameTestHelper helper) {
        TowerBaseBlockEntity base = tower(helper, 912);
        BlockPos atTower = new BlockPos(1, 2, 4);
        helper.setBlock(atTower, ModContent.SPEAKER.get());
        helper.setBlock(new BlockPos(2, 2, 4), ModContent.CABLE.get());
        helper.setBlock(new BlockPos(3, 2, 4), ModContent.CABLE.get());
        BlockPos radio = new BlockPos(7, 2, 7);
        helper.setBlock(radio, ModContent.RADIO_RECEIVER.get());
        helper.<RadioReceiverBlockEntity>getBlockEntity(radio).configure(912, 100, true);
        helper.setBlock(radio.above(), ModContent.SPEAKER.get());
        BlockPos loose = new BlockPos(1, 2, 8);
        helper.setBlock(loose, ModContent.SPEAKER.get());
        helper.runAfterDelay(ON_AIR + 45, () -> {
            for (BlockPos pos : List.of(atTower, radio.above())) {
                SpeakerBlockEntity speaker = helper.getBlockEntity(pos);
                helper.assertValueEqual(speaker.reception().map(r -> r.station().pos()), Optional.of(base.getBlockPos()), "station of the speaker");
            }
            helper.assertTrue(helper.<SpeakerBlockEntity>getBlockEntity(loose).reception().isEmpty(), "a loose speaker is silent");
            helper.succeed();
        });
    }

    /** Alone, because it changes the server's settings. */
    @GameTest(template = EMPTY, timeoutTicks = BOOT, batch = "uploads")
    public static void uploadsAreCheckedBeforeTheyPlay(GameTestHelper helper) {
        ServerPlayer player = RadioGameTests.player(helper, BASE);
        TrackStore store = TrackStore.get(player.server);
        byte[] wav = RadioGameTests.silentWav(3);
        helper.assertValueEqual(Config.UPLOAD_ACCESS.get(), Config.UploadAccess.OFF, "uploads are off by default");
        upload(player, "Refused", wav, wav.length);
        helper.assertValueEqual(store.uploadedBytes(Optional.empty()), 0L, "nothing stored while uploads are off");
        Config.UPLOAD_ACCESS.set(Config.UploadAccess.WHITELIST);
        helper.assertFalse(Uploads.isAllowed(player), "not on the whitelist");
        Config.UPLOAD_ACCESS.set(Config.UploadAccess.EVERYONE);
        byte[] junk = new byte[5000];
        upload(player, "Junk", junk, junk.length);
        // More data than announced is dropped as a whole.
        upload(player, "Liar", wav, 100);
        // Parts nobody announced are ignored.
        Uploads.receive(player, wav);
        upload(player, "Song", wav, wav.length);
        helper.succeedWhen(() -> {
            List<TrackStore.Entry> uploads = store.entries().stream().filter(TrackStore.Entry::upload).toList();
            helper.assertTrue(uploads.size() == 1 && uploads.getFirst().track().title().equals("Song"), "stored uploads " + uploads);
            Track song = uploads.getFirst().track();
            helper.assertTrue(MusicLibrary.playlist().tracks().contains(song), "upload is in the rotation");
            Config.UPLOAD_ACCESS.set(Config.UploadAccess.OFF);
            player.server.getCommands().performPrefixedCommand(player.server.createCommandSourceStack(),
                    "radio delete " + song.hash().substring(0, 8));
            helper.assertFalse(MusicLibrary.playlist().tracks().contains(song), "deleted upload is gone");
            RadioGameTests.remove(player);
        });
    }

    private static void upload(ServerPlayer player, String title, byte[] data, long announced) {
        Uploads.start(player, new UploadStart(title, AudioFormatType.WAV, announced));
        for (int i = 0; i < data.length; i += UploadChunk.MAX_BYTES) {
            Uploads.receive(player, Arrays.copyOfRange(data, i, Math.min(data.length, i + UploadChunk.MAX_BYTES)));
        }
    }

    @GameTest(template = EMPTY, timeoutTicks = BOOT)
    public static void gpsMapsInsideCoverageOnly(GameTestHelper helper) {
        TowerBaseBlockEntity base = tower(helper, 914, TowerModule.GPS);
        ServerPlayer player = RadioGameTests.player(helper, new BlockPos(1, 2, 1));
        player.getInventory().setItem(20, ModContent.GPS.toStack());
        helper.runAfterDelay(ON_AIR + 60, () -> {
            MapView view = MapViews.gps(player, 1);
            int mapped = 0;
            for (byte color : view.colors()) if (color != 0) mapped++;
            helper.assertTrue(mapped > 0, "the area is mapped");
            helper.assertTrue(view.blips().stream().anyMatch(b -> b.kind() == MapView.Kind.TOWER && b.label().equals(base.displayName())), "tower on the map");
            RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess());
            MapView.CODEC.encode(buf, view);
            MapView copy = MapView.CODEC.decode(buf);
            helper.assertTrue(Arrays.equals(copy.colors(), view.colors()) && copy.blips().equals(view.blips())
                    && copy.lines().equals(view.lines()), "packet after a round trip");
            player.setPos(player.position().add(20_000, 0, 0));
            helper.assertValueEqual(MapViews.gps(player, 1).colors().length, 0, "no map without a signal");
            RadioGameTests.remove(player);
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = BOOT)
    public static void radarScreensJoinAndHideSneakers(GameTestHelper helper) {
        TowerBaseBlockEntity base = tower(helper, 916, TowerModule.RADAR);
        BlockPos corner = new BlockPos(2, 2, 3);
        // Facing north, so for a viewer the right side is west.
        for (int x = 0; x < 2; x++) for (int y = 0; y < 2; y++) helper.setBlock(corner.offset(x, y, 0), ModContent.RADAR_SCREEN.get());
        helper.setBlock(new BlockPos(3, 2, 4), ModContent.CABLE.get());
        ServerPlayer open = RadioGameTests.player(helper, new BlockPos(1, 2, 7));
        ServerPlayer hidden = RadioGameTests.player(helper, new BlockPos(7, 2, 7));
        hidden.setShiftKeyDown(true);
        helper.runAfterDelay(ON_AIR + 15, () -> {
            RadarScreenBlockEntity screen = helper.getBlockEntity(corner.east());
            helper.assertTrue(screen.isController(), "the bottom left panel runs the screen");
            helper.assertTrue(screen.width() == 2 && screen.height() == 2, "size " + screen.width() + "x" + screen.height());
            helper.assertFalse(helper.<RadarScreenBlockEntity>getBlockEntity(corner.above()).isController(), "only one panel runs it");
            helper.assertBlockProperty(corner.above(), BlockStateProperties.LIT, true);
            MapView view = MapViews.screen(helper.getLevel(), screen.getBlockPos(), base, RadarScreenBlockEntity.Mode.RADAR);
            BlockPos seen = open.blockPosition();
            BlockPos unseen = hidden.blockPosition();
            helper.assertTrue(view.blips().stream().anyMatch(b -> b.x() == seen.getX() && b.z() == seen.getZ()), "player on the radar");
            helper.assertTrue(view.blips().stream().noneMatch(b -> b.x() == unseen.getX() && b.z() == unseen.getZ()), "sneaking player is hidden");
            helper.setBlock(corner.above(), Blocks.AIR);
        });
        helper.runAfterDelay(ON_AIR + 30, () -> {
            RadarScreenBlockEntity screen = helper.getBlockEntity(corner.east());
            helper.assertTrue(screen.width() == 1 && screen.height() == 1, "an incomplete rectangle falls apart");
            RadioGameTests.remove(open);
            RadioGameTests.remove(hidden);
            helper.succeed();
        });
    }
}
