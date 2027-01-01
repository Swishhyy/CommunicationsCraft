package io.github.swishhyy.communicationscraft;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import io.github.swishhyy.communicationscraft.block.CodedBlockEntity;
import io.github.swishhyy.communicationscraft.block.RadioReceiverBlockEntity;
import io.github.swishhyy.communicationscraft.block.TowerBaseBlockEntity;
import io.github.swishhyy.communicationscraft.item.CodeItem;
import io.github.swishhyy.communicationscraft.radio.Alerts;
import io.github.swishhyy.communicationscraft.radio.MusicLibrary;
import io.github.swishhyy.communicationscraft.radio.StationLinks;
import io.github.swishhyy.communicationscraft.radio.TowerModule;
import io.github.swishhyy.communicationscraft.radio.TowerNetwork;
import io.github.swishhyy.communicationscraft.radio.Track;
import io.github.swishhyy.communicationscraft.radio.TrackStore;
import io.github.swishhyy.communicationscraft.radio.Trackers;
import io.github.swishhyy.communicationscraft.radio.VehicleRadios;
import io.github.swishhyy.communicationscraft.radio.VoiceRoutes;
import io.github.swishhyy.communicationscraft.radio.Wav;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** What only the design document asked for. Frequencies 930 to 950. In a batch of its own, because rods and repeaters reach other tests. */
@GameTestHolder(CommunicationsCraft.ID)
@PrefixGameTestTemplate(false)
public final class DesignGameTests {
    private static final String EMPTY = "empty";
    private static final String BATCH = "design";
    private static final BlockPos BASE = new BlockPos(4, 2, 4);
    private static final int BOOT = 400;
    private static final int ON_AIR = 230;

    private DesignGameTests() {}

    private static TowerNetwork network(GameTestHelper helper) {
        return TowerNetwork.get(helper.getLevel());
    }

    /** A second, minimal tower in the same test. */
    private static TowerBaseBlockEntity smallTower(GameTestHelper helper, BlockPos pos, int frequency, TowerModule module) {
        helper.setBlock(pos, ModContent.TOWER_BASE.get());
        helper.setBlock(pos.above(), ModContent.MAST.get());
        helper.setBlock(pos.above(2), ModContent.FM_ANTENNA.get());
        if (module != null) FeatureGameTests.mount(helper, pos, 1, Direction.WEST, module);
        TowerBaseBlockEntity base = helper.getBlockEntity(pos);
        base.configure("Second " + frequency, frequency, 0);
        base.energy().receiveEnergy(Integer.MAX_VALUE, false);
        return base;
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public static void lockedTowersObeyTheirOwner(GameTestHelper helper) {
        TowerBaseBlockEntity base = RadioGameTests.tower(helper, 1, 930);
        ServerPlayer player = RadioGameTests.player(helper, new BlockPos(1, 2, 1));
        helper.assertTrue(base.mayEdit(player), "a tower without an owner is open");
        base.setOwner(UUID.randomUUID(), "Somebody");
        helper.assertFalse(base.mayEdit(player), "a stranger may not edit");
        ItemStack tape = ModContent.TAPE.toStack();
        Track track = TrackStore.get(helper.getLevel().getServer()).addRecording(Wav.encode(new short[24_000], 24_000, 24_000), "Spam",
                player.getUUID(), "Tester").orElseThrow();
        tape.set(ModContent.TRACK.get(), track);
        player.setItemInHand(InteractionHand.MAIN_HAND, tape);
        helper.useBlock(BASE, player);
        helper.assertTrue(base.tapes().isEmpty(), "a stranger may not add tapes");
        Scoreboard scoreboard = helper.getLevel().getScoreboard();
        PlayerTeam team = scoreboard.addPlayerTeam("lock_test");
        scoreboard.addPlayerToTeam("Somebody", team);
        scoreboard.addPlayerToTeam(player.getScoreboardName(), team);
        helper.assertTrue(base.mayEdit(player), "the owner's team may edit");
        scoreboard.removePlayerTeam(team);
        helper.assertFalse(base.mayEdit(player), "no longer in the team");
        CompoundTag saved = base.saveWithoutMetadata(helper.getLevel().registryAccess());
        base.setLocked(false);
        helper.assertTrue(base.mayEdit(player), "everyone may edit an open tower");
        base.loadWithComponents(saved, helper.getLevel().registryAccess());
        helper.assertTrue(base.isLocked() && base.ownerName().equals("Somebody"), "lock after saving and loading");
        RadioGameTests.remove(player);
        helper.succeed();
    }

    @GameTest(template = EMPTY, timeoutTicks = BOOT, batch = BATCH)
    public static void relaysAndUplinksShareAProgram(GameTestHelper helper) {
        TowerBaseBlockEntity first = FeatureGameTests.tower(helper, 931, TowerModule.UPLINK);
        TowerBaseBlockEntity relay = smallTower(helper, new BlockPos(7, 2, 7), 931, TowerModule.RELAY);
        TowerBaseBlockEntity alone = smallTower(helper, new BlockPos(1, 2, 7), 931, null);
        ServerLevel level = helper.getLevel();
        helper.runAfterDelay(ON_AIR, () -> {
            StationLinks.refresh(level.getServer());
            GlobalPos source = StationLinks.sourceOf(level, relay.getBlockPos());
            helper.assertFalse(source.pos().equals(relay.getBlockPos()), "the relay carries another tower");
            // The relay hears both others, so all three form one group.
            helper.assertValueEqual(StationLinks.sourceOf(level, first.getBlockPos()), source, "source of the first");
            helper.assertValueEqual(StationLinks.sourceOf(level, alone.getBlockPos()), source, "source of the other");
            helper.setBlock(new BlockPos(7, 2, 7), Blocks.AIR);
        });
        helper.runAfterDelay(ON_AIR + 5, () -> {
            StationLinks.refresh(level.getServer());
            helper.assertFalse(StationLinks.sourceOf(level, first.getBlockPos())
                    .equals(StationLinks.sourceOf(level, alone.getBlockPos())), "towers without a link play their own program");
            FeatureGameTests.mount(helper, new BlockPos(1, 2, 7), 1, Direction.WEST, TowerModule.UPLINK);
        });
        helper.runAfterDelay(ON_AIR + 10, () -> {
            StationLinks.refresh(level.getServer());
            helper.assertValueEqual(StationLinks.sourceOf(level, first.getBlockPos()),
                    StationLinks.sourceOf(level, alone.getBlockPos()), "source with uplinks");
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public static void antennaModulesShapeTheRange(GameTestHelper helper) {
        TowerBaseBlockEntity base = FeatureGameTests.tower(helper, 932, TowerModule.AMPLIFIER, TowerModule.AMPLIFIER, TowerModule.BATTERY);
        int plain = Config.radius(Config.FM_RANGE, 6);
        helper.runAfterDelay(5, () -> {
            helper.assertValueEqual(base.range(), plain + plain * 20 / 100, "range with two amplifiers");
            helper.assertValueEqual(base.energy().getMaxEnergyStored(), Config.TOWER_BUFFER.get() + Config.BATTERY_CAPACITY.get(), "buffer with a battery");
            FeatureGameTests.mount(helper, BASE, 5, Direction.EAST, TowerModule.DISH);
        });
        helper.runAfterDelay(10, () -> {
            TowerNetwork.Station station = network(helper).station(base.getBlockPos()).orElseThrow();
            int range = base.range();
            helper.assertValueEqual(range, (plain + plain * 20 / 100) / 2, "range beside the dish");
            BlockPos at = base.getBlockPos();
            helper.assertTrue(station.signal(at.east(range * TowerNetwork.Station.BEAM_FACTOR - 5)) > 0, "heard far ahead");
            helper.assertFalse(station.signal(at.west(range + 5)) > 0, "not heard behind");
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = BOOT, batch = BATCH)
    public static void weatherPowersTheTower(GameTestHelper helper) {
        TowerBaseBlockEntity base = FeatureGameTests.tower(helper, 933, TowerModule.LIGHTNING, TowerModule.WIND, TowerModule.FLOODLIGHT);
        BlockPos light = BASE.above(1).west();
        helper.assertBlockProperty(light, BlockStateProperties.LIT, false);
        helper.runAfterDelay(ON_AIR, () -> {
            helper.assertBlockProperty(light, BlockStateProperties.LIT, true);
            helper.assertTrue(base.windOutput() > 0, "wind gives energy under open sky");
            int before = base.energy().getEnergyStored();
            LightningBolt bolt = helper.spawn(EntityType.LIGHTNING_BOLT, new BlockPos(6, 2, 4));
            helper.assertTrue(base.energy().getEnergyStored() - before >= Math.min(Config.LIGHTNING_ENERGY.get(),
                    base.energy().getMaxEnergyStored() - before), "energy of the strike");
            helper.assertValueEqual(bolt.blockPosition(), base.getBlockPos().above(base.height() + 2), "strikes the antenna");
            helper.setBlock(BASE, Blocks.AIR);
            helper.assertBlockProperty(light, BlockStateProperties.LIT, false);
            helper.succeed();
        });
    }

    /** In a batch of its own, because every radio around switches to it. */
    @GameTest(template = EMPTY, timeoutTicks = BOOT, batch = "emergency")
    public static void emergenciesTakeOverEveryRadio(GameTestHelper helper) {
        TowerBaseBlockEntity base = RadioGameTests.tower(helper, 6, 934);
        helper.setBlock(new BlockPos(3, 2, 4), ModContent.CABLE.get());
        helper.setBlock(new BlockPos(2, 2, 4), ModContent.ALERT_SENSOR.get());
        helper.<CodedBlockEntity>getBlockEntity(new BlockPos(2, 2, 4)).configure("", "Creepers at the gate");
        int elsewhere = 1003;
        helper.runAfterDelay(ON_AIR, () -> {
            helper.assertTrue(network(helper).find(elsewhere, base.getBlockPos()).isEmpty(), "silent before");
            helper.setBlock(new BlockPos(1, 2, 4), Blocks.REDSTONE_BLOCK);
        });
        helper.runAfterDelay(ON_AIR + 15, () -> {
            TowerNetwork.Station station = network(helper).find(elsewhere, base.getBlockPos()).orElseThrow().station();
            helper.assertValueEqual(station.emergency(), "Creepers at the gate", "message");
            helper.assertTrue(MusicLibrary.slot(station).isPresent(), "the warning tone plays");
            helper.setBlock(new BlockPos(1, 2, 4), Blocks.AIR);
        });
        helper.runAfterDelay(ON_AIR + 60, () -> {
            helper.assertTrue(network(helper).find(elsewhere, base.getBlockPos()).isEmpty(), "over when the signal ends");
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = BOOT, batch = BATCH)
    public static void callsForHelpReachPagersAndSirens(GameTestHelper helper) {
        FeatureGameTests.tower(helper, 935, TowerModule.ALERT);
        ServerPlayer lost = RadioGameTests.player(helper, new BlockPos(1, 2, 1));
        ServerPlayer friend = RadioGameTests.player(helper, new BlockPos(2, 2, 1));
        for (ServerPlayer player : List.of(lost, friend)) {
            ItemStack pager = ModContent.PAGER.toStack();
            pager.set(ModContent.CODE.get(), "friends");
            player.getInventory().setItem(20, pager);
        }
        BlockPos siren = new BlockPos(7, 2, 7);
        helper.setBlock(siren, ModContent.SIREN.get());
        helper.<CodedBlockEntity>getBlockEntity(siren).configure("friends", "");
        helper.runAfterDelay(ON_AIR, () -> {
            helper.assertValueEqual(Alerts.sos(lost, "strangers"), 0, "only codes the player carries");
            helper.assertValueEqual(Alerts.sos(lost, "friends"), 1, "friends who got the call");
            helper.assertValueEqual(Alerts.sos(lost, "friends"), 0, "no second call right away");
        });
        helper.runAfterDelay(ON_AIR + 5, () -> {
            helper.assertBlockProperty(siren, BlockStateProperties.LIT, true);
            RadioGameTests.remove(lost);
            RadioGameTests.remove(friend);
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY, batch = BATCH)
    public static void trackersFollowTheirTarget(GameTestHelper helper) {
        MinecraftServer server = helper.getLevel().getServer();
        Trackers trackers = Trackers.get(server);
        ServerPlayer owner = RadioGameTests.player(helper, new BlockPos(1, 2, 1));
        // Test players share one id, so everything here belongs to this test alone.
        ItemStack tracker = ModContent.TRACKER.toStack();
        Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, new BlockPos(3, 2, 3));
        BlockPos chest = new BlockPos(6, 2, 6);
        helper.setBlock(chest, Blocks.CHEST);
        trackers.use(owner, pig, tracker);
        helper.assertTrue(trackers.use(owner, helper.absolutePos(chest), tracker), "a chest can be tracked");
        helper.assertFalse(trackers.use(owner, helper.absolutePos(chest).below(), tracker), "plain blocks can not");
        helper.assertValueEqual(trackers.of(owner.getUUID()).count(), 2L, "tracked things");
        pig.setPos(helper.absolutePos(new BlockPos(7, 2, 1)).getBottomCenter());
        trackers.tick(server);
        helper.assertTrue(trackers.of(owner.getUUID()).anyMatch(t -> t.pos().equals(pig.blockPosition())), "follows the pig");
        pig.remove(Entity.RemovalReason.KILLED);
        helper.assertItemEntityPresent(ModContent.TRACKER.get(), new BlockPos(7, 2, 1), 2);
        helper.setBlock(chest, Blocks.AIR);
        trackers.tick(server);
        helper.assertItemEntityPresent(ModContent.TRACKER.get(), chest, 2);
        helper.assertValueEqual(trackers.of(owner.getUUID()).count(), 0L, "nothing left to track");
        RadioGameTests.remove(owner);
        helper.succeed();
    }

    @GameTest(template = EMPTY, timeoutTicks = BOOT, batch = BATCH)
    public static void redstoneTunesAReceiver(GameTestHelper helper) {
        TowerBaseBlockEntity base = RadioGameTests.tower(helper, 6, 936);
        BlockPos radio = new BlockPos(7, 2, 7);
        helper.setBlock(radio, ModContent.RADIO_RECEIVER.get());
        RadioReceiverBlockEntity receiver = helper.getBlockEntity(radio);
        // Just below the tower, so it is the next station up.
        receiver.configure(935, 100, true);
        helper.runAfterDelay(ON_AIR, () -> helper.setBlock(radio.above(), Blocks.REDSTONE_BLOCK));
        helper.runAfterDelay(ON_AIR + 45, () -> {
            helper.assertValueEqual(receiver.frequency(), 936, "one pulse moves one station");
            helper.assertValueEqual(receiver.reception().map(r -> r.station().pos()), Optional.of(base.getBlockPos()), "station");
            helper.succeed();
        });
    }

    @GameTest(template = EMPTY, timeoutTicks = BOOT, batch = BATCH)
    public static void keysAndRepeatersWorkOnWalkies(GameTestHelper helper) {
        FeatureGameTests.tower(helper, 937, TowerModule.REPEATER);
        ServerPlayer talker = RadioGameTests.player(helper, new BlockPos(1, 2, 1));
        ServerPlayer listener = RadioGameTests.player(helper, new BlockPos(3, 2, 1));
        ItemStack theirs = ModContent.WALKIE_TALKIE.toStack();
        theirs.set(ModContent.CHANNEL.get(), 11);
        ItemStack mine = theirs.copy();
        mine.set(ModContent.TRANSMITTING.get(), true);
        ItemStack key = ModContent.CHANNEL_KEY.toStack();
        key.set(ModContent.CODE.get(), "secret");
        talker.setItemInHand(InteractionHand.MAIN_HAND, mine);
        talker.setItemInHand(InteractionHand.OFF_HAND, key);
        listener.getInventory().setItem(20, theirs);
        mine.use(helper.getLevel(), talker, InteractionHand.MAIN_HAND);
        helper.assertValueEqual(CodeItem.code(mine), "secret", "key of the walkie");
        helper.assertTrue(walkies(helper, talker).isEmpty(), "encrypted");
        theirs.set(ModContent.CODE.get(), "secret");
        helper.assertValueEqual(walkies(helper, talker), Set.of(listener.getUUID()), "same key");
        helper.runAfterDelay(ON_AIR, () -> {
            int range = Config.radius(Config.MODULE_RANGE, 1);
            // A short tower would not reach farther than the walkie-talkies do on their own.
            int normal = Config.WALKIE_RANGE.get();
            Config.WALKIE_RANGE.set(range);
            talker.setPos(helper.absolutePos(BASE).getCenter().add(range - 2, 0, 0));
            listener.setPos(helper.absolutePos(BASE).getCenter().add(2 - range, 0, 0));
            Set<UUID> connected = walkies(helper, talker);
            helper.setBlock(BASE, Blocks.AIR);
            Set<UUID> alone = walkies(helper, talker);
            Config.WALKIE_RANGE.set(normal);
            helper.assertValueEqual(connected, Set.of(listener.getUUID()), "through the repeater");
            helper.assertTrue(alone.isEmpty(), "too far without a tower");
            RadioGameTests.remove(talker);
            RadioGameTests.remove(listener);
            helper.succeed();
        });
    }

    private static Set<UUID> walkies(GameTestHelper helper, ServerPlayer talker) {
        VoiceRoutes.refresh(helper.getLevel().getServer());
        VoiceRoutes.Route route = VoiceRoutes.get(talker.getUUID());
        return route == null ? Set.of() : route.walkies();
    }

    @GameTest(template = EMPTY, timeoutTicks = BOOT, batch = BATCH)
    public static void vehiclesCarryRadios(GameTestHelper helper) {
        TowerBaseBlockEntity base = RadioGameTests.tower(helper, 6, 938);
        ServerPlayer driver = RadioGameTests.player(helper, new BlockPos(1, 2, 1));
        Entity boat = helper.spawn(EntityType.BOAT, new BlockPos(1, 2, 2));
        helper.assertFalse(VehicleRadios.retuneRidden(driver), "nothing to retune on foot");
        VehicleRadios.use(driver, boat, ModContent.VEHICLE_RADIO.toStack());
        boat.getPersistentData().putInt("communicationscraft_radio", 937);
        driver.startRiding(boat, true);
        GlobalPos source = GlobalPos.of(helper.getLevel().dimension(), base.getBlockPos());
        helper.runAfterDelay(ON_AIR, () -> helper.assertTrue(VehicleRadios.retuneRidden(driver), "the ridden radio changes station"));
        helper.runAfterDelay(ON_AIR + 45, () -> {
            helper.assertTrue(VehicleRadios.listeners(source).contains(driver.getUUID()), "the driver hears the tower");
            driver.stopRiding();
            boat.remove(Entity.RemovalReason.KILLED);
            helper.assertItemEntityPresent(ModContent.VEHICLE_RADIO.get(), new BlockPos(1, 2, 2), 2);
            RadioGameTests.remove(driver);
            helper.succeed();
        });
    }
}
