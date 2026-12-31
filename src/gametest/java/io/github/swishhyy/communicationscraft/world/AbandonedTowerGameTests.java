package io.github.swishhyy.communicationscraft.world;

import java.util.Optional;
import io.github.swishhyy.communicationscraft.CommunicationsCraft;
import io.github.swishhyy.communicationscraft.Config;
import io.github.swishhyy.communicationscraft.ModContent;
import io.github.swishhyy.communicationscraft.block.TowerBaseBlockEntity;
import io.github.swishhyy.communicationscraft.radio.MusicLibrary;
import io.github.swishhyy.communicationscraft.radio.TowerNetwork;
import io.github.swishhyy.communicationscraft.radio.Track;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CommunicationsCraft.ID)
@PrefixGameTestTemplate(false)
public final class AbandonedTowerGameTests {
    private AbandonedTowerGameTests() {}

    @GameTest(template = "empty", timeoutTicks = 200, batch = "abandoned")
    public static void abandonedTowerCallsUntilItIsBroken(GameTestHelper helper) {
        Config.ABANDONED_TOWERS.set(true);
        ServerLevel level = helper.getLevel();
        AbandonedTowers.Site site = AbandonedTowers.sites(level, helper.absolutePos(BlockPos.ZERO)).findFirst().orElseThrow();
        helper.assertValueEqual(AbandonedTowers.in(level, new ChunkPos(site.pos())), Optional.of(site), "site of its own chunk");
        TowerNetwork network = TowerNetwork.get(level);
        // Before anyone loads the chunk. Old chunks lose their signal, which is what loading this one would look like.
        Optional<TowerNetwork.Reception> reception = network.find(site.frequency(), site.pos().east(10));
        helper.assertTrue(reception.isPresent(), "the signal is on the air");
        Track track = MusicLibrary.slot(reception.get().station()).orElseThrow().track();
        helper.assertValueEqual(track.title(), site.message(), "message");
        helper.assertTrue(AbandonedTowers.signal(track.hash()).isPresent(), "clients can download the message");

        level.getChunk(site.pos());
        AbandonedTowerFeature.build(level, level.random, site);
        BlockPos base = level.getHeightmapPos(Heightmap.Types.WORLD_SURFACE, site.pos());
        while (!level.getBlockState(base).is(ModContent.TOWER_BASE) && base.getY() > level.getMinBuildHeight()) base = base.below();
        helper.assertTrue(level.getBlockEntity(base) instanceof TowerBaseBlockEntity, "the ruin has a tower base");
        helper.assertTrue(level.getBlockEntity(base.north(2)) instanceof RandomizableContainerBlockEntity, "the ruin has a chest");
        RandomizableContainerBlockEntity chest = (RandomizableContainerBlockEntity) level.getBlockEntity(base.north(2));
        chest.unpackLootTable(null);
        helper.assertFalse(chest.isEmpty(), "loot in the chest");
        level.setBlockAndUpdate(base, Blocks.AIR.defaultBlockState());
        helper.assertTrue(network.find(site.frequency(), site.pos().east(10))
                .filter(r -> r.station().pos().equals(site.pos())).isEmpty(), "silent once the base is broken");
        Config.ABANDONED_TOWERS.set(false);
        helper.succeed();
    }
}
