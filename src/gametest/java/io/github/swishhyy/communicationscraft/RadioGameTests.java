package io.github.swishhyy.communicationscraft;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import io.github.swishhyy.communicationscraft.block.CoalGeneratorBlockEntity;
import io.github.swishhyy.communicationscraft.block.MicrophoneBlockEntity;
import io.github.swishhyy.communicationscraft.block.RadioReceiverBlockEntity;
import io.github.swishhyy.communicationscraft.block.TowerBaseBlockEntity.Status;
import io.github.swishhyy.communicationscraft.block.TowerBaseBlockEntity;
import io.github.swishhyy.communicationscraft.item.WalkieTalkieItem;
import io.github.swishhyy.communicationscraft.network.ReceiverState;
import io.github.swishhyy.communicationscraft.radio.MusicLibrary;
import io.github.swishhyy.communicationscraft.radio.RadioServer;
import io.github.swishhyy.communicationscraft.radio.TowerNetwork;
import io.github.swishhyy.communicationscraft.radio.VoiceRoutes;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CommunicationsCraft.ID)
@PrefixGameTestTemplate(false)
@EventBusSubscriber(modid = CommunicationsCraft.ID)
public final class RadioGameTests {
    private static final String EMPTY = "empty";
    private static final int BOOT = 400;
    private static final BlockPos BASE = new BlockPos(4, 2, 4);

    private RadioGameTests() {}

    /** Real abandoned towers could happen to be on the frequency of a test. */
    @SubscribeEvent
    static void started(ServerStartedEvent event) {
        if (event.getServer() instanceof GameTestServer) Config.ABANDONED_TOWERS.set(false);
    }

    /** Every test uses its own frequency, because towers of parallel tests reach each other. */
    public static TowerBaseBlockEntity tower(GameTestHelper helper, int height, int frequency) {
        TowerBaseBlockEntity base = unpoweredTower(helper, height, frequency);
        base.energy().receiveEnergy(Integer.MAX_VALUE, false);
        return base;
    }

    private static TowerBaseBlockEntity unpoweredTower(GameTestHelper helper, int height, int frequency) {
        helper.setBlock(BASE, ModContent.TOWER_BASE.get());
        for (int i = 1; i <= height; i++) helper.setBlock(BASE.above(i), ModContent.MAST.get());
        helper.setBlock(BASE.above(height + 1), ModContent.FM_ANTENNA.get());
        TowerBaseBlockEntity base = helper.getBlockEntity(BASE);
        base.configure("Test " + frequency, frequency, 0);
        return base;
    }

    private static void assertStatus(GameTestHelper helper, TowerBaseBlockEntity base, Status expected) {
        helper.assertValueEqual(base.status(), expected, "tower status");
    }

    private static Optional<TowerNetwork.Reception> find(GameTestHelper helper, int frequency, BlockPos pos) {
        return TowerNetwork.get(helper.getLevel()).find(frequency, pos);
    }

    @GameTest(template = EMPTY, timeoutTicks = BOOT)
    public static void towerBootsAndCoversItsRange(GameTestHelper helper) {
        TowerBaseBlockEntity base = tower(helper, 6, 880);
        helper.runAfterDelay(10, () -> {
            assertStatus(helper, base, Status.BOOTING);
            helper.assertTrue(find(helper, 880, base.getBlockPos()).isEmpty(), "no signal while booting");
        });
        helper.runAfterDelay(200, () -> {
            assertStatus(helper, base, Status.ON_AIR);
            helper.assertValueEqual(base.range(), Config.radius(Config.FM_RANGE, 6), "range");
            helper.assertTrue(find(helper, 880, base.getBlockPos().east(base.range() - 1)).isPresent(), "signal inside the range");
            helper.assertTrue(find(helper, 880, base.getBlockPos().east(base.range() + 1)).isEmpty(), "no signal outside the range");
            helper.assertTrue(find(helper, 881, base.getBlockPos()).isEmpty(), "no signal on another frequency");
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = BOOT)
    public static void brokenMastIsReportedAndRepairable(GameTestHelper helper) {
        TowerBaseBlockEntity base = tower(helper, 6, 882);
        helper.runAfterDelay(200, () -> {
            assertStatus(helper, base, Status.ON_AIR);
            helper.setBlock(BASE.above(4), Blocks.AIR);
        });
        helper.runAfterDelay(205, () -> {
            assertStatus(helper, base, Status.MAST_BROKEN);
            helper.assertValueEqual(base.brokenY(), helper.absolutePos(BASE.above(4)).getY(), "height of the break");
            helper.assertTrue(find(helper, 882, base.getBlockPos()).isEmpty(), "off air");
            helper.setBlock(BASE.above(4), ModContent.MAST.get());
        });
        helper.runAfterDelay(210, () -> {
            assertStatus(helper, base, Status.ON_AIR);
            helper.setBlock(BASE.above(7), Blocks.AIR);
        });
        helper.runAfterDelay(215, () -> {
            assertStatus(helper, base, Status.NO_ANTENNA);
            helper.setBlock(BASE, Blocks.AIR);
            helper.assertTrue(TowerNetwork.get(helper.getLevel()).station(base.getBlockPos()).isEmpty(), "removed towers are forgotten");
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = BOOT)
    public static void towerStopsWithoutPowerAndBootsAgain(GameTestHelper helper) {
        TowerBaseBlockEntity base = unpoweredTower(helper, 2, 884);
        int usage = Config.TOWER_USAGE.get();
        helper.runAfterDelay(5, () -> {
            assertStatus(helper, base, Status.LOW_POWER);
            base.energy().receiveEnergy(usage * 200, false);
        });
        helper.runAfterDelay(190, () -> assertStatus(helper, base, Status.ON_AIR));
        helper.runAfterDelay(230, () -> {
            assertStatus(helper, base, Status.LOW_POWER);
            helper.assertTrue(find(helper, 884, base.getBlockPos()).isEmpty(), "off air without power");
            base.energy().receiveEnergy(usage * 200, false);
        });
        helper.runAfterDelay(240, () -> {
            assertStatus(helper, base, Status.BOOTING);
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = 200)
    public static void generatorPowersTheBaseThroughCables(GameTestHelper helper) {
        TowerBaseBlockEntity base = unpoweredTower(helper, 1, 886);
        BlockPos generatorPos = new BlockPos(0, 2, 4);
        helper.setBlock(generatorPos, ModContent.COAL_GENERATOR.get());
        for (int x = 1; x <= 3; x++) helper.setBlock(new BlockPos(x, 2, 4), ModContent.CABLE.get());
        CoalGeneratorBlockEntity generator = helper.getBlockEntity(generatorPos);
        helper.assertFalse(generator.fuel().isItemValid(0, new ItemStack(Items.STICK)), "only burns coal");
        generator.fuel().insertItem(0, new ItemStack(Items.CHARCOAL, 2), false);
        helper.runAfterDelay(50, () -> {
            int stored = base.energy().getEnergyStored();
            int output = Config.GENERATOR_OUTPUT.get();
            helper.assertTrue(stored > 40 * output && stored <= 51 * output, "generator output reaches the base, got " + stored);
            helper.assertBlockProperty(generatorPos, BlockStateProperties.LIT, true);
            helper.assertValueEqual(generator.fuel().getStackInSlot(0).getCount(), 1, "coal left");
            helper.setBlock(new BlockPos(2, 2, 4), Blocks.AIR);
        });
        helper.runAfterDelay(52, () -> {
            int stored = base.energy().getEnergyStored();
            helper.runAfterDelay(20, () -> {
                helper.assertValueEqual(base.energy().getEnergyStored(), stored, "energy after cutting the cable");
                helper.succeed();
            });
        });
    }

    @GameTest(template = EMPTY)
    public static void baseAcceptsForgeEnergyFromAnySide(GameTestHelper helper) {
        helper.setBlock(BASE, ModContent.TOWER_BASE.get());
        for (Direction side : Direction.values()) {
            IEnergyStorage energy = helper.getLevel().getCapability(
                    Capabilities.EnergyStorage.BLOCK, helper.absolutePos(BASE), side);
            helper.assertTrue(energy != null && energy.canReceive() && !energy.canExtract(), "energy input on " + side);
            helper.assertValueEqual(energy.receiveEnergy(100, false), 100, "accepted energy");
        }
        helper.succeed();
    }

    @GameTest(template = EMPTY, timeoutTicks = BOOT)
    public static void receiverFollowsTuning(GameTestHelper helper) {
        TowerBaseBlockEntity base = tower(helper, 3, 888);
        BlockPos pos = new BlockPos(1, 2, 1);
        helper.setBlock(pos, ModContent.RADIO_RECEIVER.get());
        RadioReceiverBlockEntity receiver = helper.getBlockEntity(pos);
        receiver.configure(888, 80, true);
        helper.runAfterDelay(210, () -> {
            helper.assertTrue(receiver.reception().isPresent(), "tuned in");
            helper.assertValueEqual(receiver.state().station(), base.displayName(), "station name");
            receiver.configure(889, 80, true);
        });
        helper.runAfterDelay(215, () -> {
            helper.assertTrue(receiver.reception().isEmpty(), "nothing on the next frequency");
            receiver.configure(888, 80, false);
        });
        helper.runAfterDelay(220, () -> {
            helper.assertTrue(receiver.reception().isEmpty(), "switched off");
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = BOOT)
    public static void microphoneCutsInAndHandsBack(GameTestHelper helper) {
        TowerBaseBlockEntity base = tower(helper, 3, 890);
        BlockPos micPos = new BlockPos(1, 2, 4);
        BlockPos receiverPos = new BlockPos(7, 2, 7);
        helper.setBlock(micPos, ModContent.MICROPHONE.get());
        helper.setBlock(new BlockPos(2, 2, 4), ModContent.CABLE.get());
        helper.setBlock(new BlockPos(3, 2, 4), ModContent.CABLE.get());
        helper.setBlock(receiverPos, ModContent.RADIO_RECEIVER.get());
        MicrophoneBlockEntity mic = helper.getBlockEntity(micPos);
        RadioReceiverBlockEntity receiver = helper.getBlockEntity(receiverPos);
        receiver.configure(890, 50, true);
        ServerPlayer dj = player(helper, micPos.above());
        helper.runAfterDelay(210, () -> {
            // Switched on directly, because using the block needs Simple Voice Chat.
            helper.setBlock(micPos, ModContent.MICROPHONE.get().defaultBlockState().setValue(BlockStateProperties.LIT, true));
        });
        helper.runAfterDelay(235, () -> {
            helper.assertValueEqual(mic.station(), Optional.of(base.getBlockPos()), "station of the microphone");
            helper.assertTrue(RadioServer.isLive(helper.getLevel(), base.getBlockPos()), "station is live");
            helper.assertTrue(receiver.state().live(), "receivers know it is live");
            VoiceRoutes.refresh(helper.getLevel().getServer());
            VoiceRoutes.Route route = VoiceRoutes.get(dj.getUUID());
            helper.assertTrue(route != null && route.receivers().equals(List.of(
                    new VoiceRoutes.Speaker(helper.getLevel(), receiver.getBlockPos(), 16F))), "voice goes to the receiver");
            helper.setBlock(micPos, ModContent.MICROPHONE.get());
        });
        helper.runAfterDelay(260, () -> {
            helper.assertFalse(RadioServer.isLive(helper.getLevel(), base.getBlockPos()), "music is back");
            VoiceRoutes.refresh(helper.getLevel().getServer());
            helper.assertTrue(VoiceRoutes.get(dj.getUUID()) == null, "nobody is picked up any more");
            remove(dj);
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY)
    public static void walkiesReachTheirChannelOnly(GameTestHelper helper) {
        ServerPlayer talker = player(helper, new BlockPos(1, 2, 1));
        ServerPlayer same = player(helper, new BlockPos(3, 2, 1));
        ServerPlayer other = player(helper, new BlockPos(5, 2, 1));
        ServerPlayer without = player(helper, new BlockPos(7, 2, 1));
        ItemStack walkie = walkie(7);
        talker.setItemInHand(InteractionHand.MAIN_HAND, walkie);
        same.getInventory().setItem(20, walkie(7));
        other.getInventory().setItem(20, walkie(8));
        VoiceRoutes.refresh(helper.getLevel().getServer());
        helper.assertTrue(VoiceRoutes.get(talker.getUUID()) == null, "silent until switched to talk");
        walkie.set(ModContent.TRANSMITTING.get(), true);
        VoiceRoutes.refresh(helper.getLevel().getServer());
        helper.assertValueEqual(VoiceRoutes.get(talker.getUUID()).walkies(), Set.of(same.getUUID()), "listeners");
        List.of(talker, same, other, without).forEach(RadioGameTests::remove);
        helper.succeed();
    }

    private static ItemStack walkie(int channel) {
        ItemStack stack = new ItemStack(ModContent.WALKIE_TALKIE.get());
        stack.set(ModContent.CHANNEL.get(), channel);
        if (WalkieTalkieItem.channel(stack) != channel) throw new AssertionError("channel not stored");
        return stack;
    }

    @SuppressWarnings("removal")
    public static ServerPlayer player(GameTestHelper helper, BlockPos pos) {
        ServerPlayer player = helper.makeMockServerPlayerInLevel();
        player.setPos(helper.absolutePos(pos).getCenter());
        return player;
    }

    public static void remove(ServerPlayer player) {
        player.server.getPlayerList().remove(player);
    }

    /** A tower 4000 blocks away has to boot and stay on air although nobody ever goes there. */
    @GameTest(template = EMPTY, timeoutTicks = 6000)
    public static void unloadedTowerKeepsWorking(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos far = helper.absolutePos(BASE).offset(4000, 20, 4000);
        // Game tests tick much faster than chunks generate, so generate everything the tower needs to tick first.
        for (int x = -4; x <= 4; x++) {
            for (int z = -4; z <= 4; z++) level.getChunk((far.getX() >> 4) + x, (far.getZ() >> 4) + z);
        }
        level.setBlockAndUpdate(far, ModContent.TOWER_BASE.get().defaultBlockState());
        level.setBlockAndUpdate(far.above(), ModContent.MAST.get().defaultBlockState());
        level.setBlockAndUpdate(far.above(2), ModContent.FM_ANTENNA.get().defaultBlockState());
        TowerBaseBlockEntity base = (TowerBaseBlockEntity) level.getBlockEntity(far);
        // Its own owner, or the towers of the other tests use up the chunk loading limit.
        base.setOwner(UUID.randomUUID(), "Nobody");
        base.configure("Far", 892, 0);
        base.energy().receiveEnergy(Integer.MAX_VALUE, false);
        // The first boot needs a loaded chunk, as if the builder were still there.
        level.setChunkForced(far.getX() >> 4, far.getZ() >> 4, true);
        int[] stored = new int[1];
        helper.startSequence()
                .thenWaitUntil(() -> helper.assertTrue(base.onAir() && base.keptLoaded(), "on air with its own chunk ticket"))
                .thenExecute(() -> level.setChunkForced(far.getX() >> 4, far.getZ() >> 4, false))
                .thenIdle(500)
                .thenExecute(() -> {
                    helper.assertTrue(level.isLoaded(far) && level.getBlockEntity(far) == base, "still loaded");
                    stored[0] = base.energy().getEnergyStored();
                })
                .thenIdle(20)
                .thenExecute(() -> {
                    int used = stored[0] - base.energy().getEnergyStored();
                    helper.assertValueEqual(used, 20 * Config.TOWER_USAGE.get(), "energy used while unattended");
                    helper.assertTrue(find(helper, 892, far).isPresent(), "still on air");
                    level.setBlockAndUpdate(far.above(), Blocks.AIR.defaultBlockState());
                })
                .thenIdle(5)
                .thenExecute(() -> {
                    helper.assertFalse(base.keptLoaded(), "a broken tower gives its chunk ticket back");
                    level.setBlockAndUpdate(far, Blocks.AIR.defaultBlockState());
                })
                .thenSucceed();
    }

    /** Drops a file in the music folder and follows it to the packet a client gets. */
    @GameTest(template = EMPTY, timeoutTicks = BOOT)
    public static void stationPlaysTheMusicFolder(GameTestHelper helper) throws IOException {
        Files.createDirectories(MusicLibrary.folder());
        Path song = MusicLibrary.folder().resolve("Test Song.wav");
        Path junk = MusicLibrary.folder().resolve("junk.mp3");
        Files.write(song, silentWav(5));
        Files.writeString(junk, "not music");
        var server = helper.getLevel().getServer();
        var reloaded = MusicLibrary.reload(server);
        server.managedBlock(reloaded::isDone);
        Files.delete(junk);
        helper.assertValueEqual(MusicLibrary.playlist().tracks().size(), 1, "tracks found");

        tower(helper, 1, 894);
        BlockPos pos = new BlockPos(1, 2, 1);
        helper.setBlock(pos, ModContent.RADIO_RECEIVER.get());
        RadioReceiverBlockEntity receiver = helper.getBlockEntity(pos);
        receiver.configure(894, 100, true);
        helper.runAfterDelay(210, () -> {
            ReceiverState state = receiver.state();
            helper.assertTrue(state.slot().isPresent(), "music is playing");
            helper.assertValueEqual(state.slot().get().track().title(), "Test Song", "title");
            helper.assertValueEqual(state.slot().get().track().durationMs(), 5000L, "duration");
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
            ReceiverState.CODEC.encode(buf, state);
            helper.assertValueEqual(ReceiverState.CODEC.decode(buf), state, "packet after a round trip");
            helper.succeed();
        });
    }

    static byte[] silentWav(int seconds) {
        int rate = 8000;
        int size = rate * seconds;
        ByteBuffer wav = ByteBuffer.allocate(44 + size).order(ByteOrder.LITTLE_ENDIAN);
        wav.put("RIFF".getBytes()).putInt(36 + size).put("WAVEfmt ".getBytes()).putInt(16).putShort((short) 1).putShort((short) 1)
                .putInt(rate).putInt(rate).putShort((short) 1).putShort((short) 8).put("data".getBytes()).putInt(size);
        return wav.array();
    }

    @GameTest(template = EMPTY)
    public static void everythingHasARecipeAndDropsItself(GameTestHelper helper) {
        var level = helper.getLevel();
        var recipes = level.getRecipeManager().getRecipes();
        ModContent.ITEMS.getEntries().forEach(item -> helper.assertTrue(
                recipes.stream().anyMatch(r -> r.value().getResultItem(level.registryAccess()).is(item.get())), "recipe for " + item.getId()));
        ModContent.BLOCKS.getEntries().forEach(entry -> {
            Block block = entry.get();
            List<ItemStack> drops = Block.getDrops(block.defaultBlockState(), level, helper.absolutePos(BASE), null,
                    null, new ItemStack(Items.IRON_PICKAXE));
            helper.assertTrue(drops.size() == 1 && drops.getFirst().is(block.asItem()), "drop of " + entry.getId());
            helper.assertTrue(BuiltInRegistries.ITEM.getKey(block.asItem()).equals(entry.getId()), "item of " + entry.getId());
        });
        helper.assertValueEqual(ModContent.FRAMING.size(), DyeColor.values().length, "framing colors");
        helper.succeed();
    }
}
