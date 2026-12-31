package io.github.swishhyy.communicationscraft.compat;

import io.github.swishhyy.communicationscraft.CommunicationsCraft;
import io.github.swishhyy.communicationscraft.Config;
import io.github.swishhyy.communicationscraft.ModContent;
import io.github.swishhyy.communicationscraft.RadioGameTests;
import io.github.swishhyy.communicationscraft.block.TowerBaseBlockEntity;
import io.github.swishhyy.communicationscraft.compat.computercraft.ComputerCraftCompat;
import io.github.swishhyy.communicationscraft.radio.TowerModule;
import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.peripheral.PeripheralCapability;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Passes without doing anything when the other mods are not installed. */
@GameTestHolder(CommunicationsCraft.ID)
@PrefixGameTestTemplate(false)
public final class ModCompatGameTests {
    private static final BlockPos BASE = new BlockPos(4, 2, 4);

    private ModCompatGameTests() {}

    private static TowerBaseBlockEntity tower(GameTestHelper helper, int frequency) {
        TowerBaseBlockEntity base = RadioGameTests.tower(helper, 6, frequency);
        helper.setBlock(BASE.above(6).east(), ModContent.MODULES.get(TowerModule.AE2).get().defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
        return base;
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void accessPointReachesAsFarAsTheTower(GameTestHelper helper) throws ReflectiveOperationException {
        if (!ModList.get().isLoaded("ae2")) {
            helper.succeed();
            return;
        }
        // Loading the class applies the mixin, which fails loudly if AE2 changed.
        Class.forName("appeng.helpers.WirelessTerminalMenuHost");
        tower(helper, 922);
        Block accessPoint = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("ae2:wireless_access_point"));
        helper.setBlock(BASE.west(), accessPoint);
        helper.setBlock(new BlockPos(1, 2, 8), accessPoint);
        double normal = range(helper, new BlockPos(1, 2, 8));
        helper.assertValueEqual(range(helper, BASE.west()), normal, "range while the tower is off");
        helper.runAfterDelay(230, () -> {
            int expected = Config.radius(Config.AE2_RANGE, 6);
            helper.assertTrue(expected > normal, "the module helps");
            helper.assertValueEqual(range(helper, BASE.west()), (double) expected, "range next to the tower");
            helper.assertValueEqual(range(helper, new BlockPos(1, 2, 8)), normal, "range of a loose access point");
            helper.succeed();
        });
    }

    private static double range(GameTestHelper helper, BlockPos pos) {
        BlockEntity accessPoint = helper.getBlockEntity(pos);
        try {
            return (double) accessPoint.getClass().getMethod("getRange").invoke(accessPoint);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    @GameTest(template = "empty", timeoutTicks = 400)
    public static void computersSeeTowersAndReceivers(GameTestHelper helper) {
        if (ModList.get().isLoaded("computercraft")) Computers.test(helper);
        else helper.succeed();
    }

    /** Kept apart, so the test class loads without CC: Tweaked. */
    private static final class Computers {
        static void test(GameTestHelper helper) {
            TowerBaseBlockEntity base = tower(helper, 924);
            BlockPos radioPos = new BlockPos(1, 2, 1);
            helper.setBlock(radioPos, ModContent.RADIO_RECEIVER.get());
            var tower = (ComputerCraftCompat.Tower) helper.getLevel().getCapability(PeripheralCapability.get(), base.getBlockPos(), Direction.UP);
            var radio = (ComputerCraftCompat.Receiver) helper.getLevel().getCapability(
                    PeripheralCapability.get(), helper.absolutePos(radioPos), Direction.UP);
            helper.runAfterDelay(230, () -> {
                try {
                    helper.assertValueEqual(tower.getStatus(), "on_air", "status");
                    helper.assertValueEqual(tower.getFrequency(), 92.4, "frequency");
                    tower.setName("Computer FM");
                    tower.setFrequency(92.6);
                    helper.assertTrue(tower.getModules().containsKey("ae2"), "modules " + tower.getModules());
                    radio.setFrequency(92.6);
                } catch (LuaException e) {
                    throw new GameTestAssertException(e.getMessage());
                }
                boolean refused = false;
                try {
                    tower.setFrequency(1200);
                } catch (LuaException e) {
                    refused = true;
                }
                helper.assertTrue(refused, "an FM tower refuses an AM frequency");
            });
            helper.runAfterDelay(240, () -> {
                helper.assertValueEqual(radio.getStation(), "Computer FM", "station on the receiver");
                helper.succeed();
            });
        }
    }
}
