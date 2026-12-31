package io.github.swishhyy.communicationscraft.world;

import java.util.Optional;
import io.github.swishhyy.communicationscraft.CommunicationsCraft;
import io.github.swishhyy.communicationscraft.ModContent;
import io.github.swishhyy.communicationscraft.block.TowerBaseBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.storage.loot.LootTable;

/** Builds the ruin of an abandoned tower in the one chunk where the seed wants it. */
public final class AbandonedTowerFeature extends Feature<NoneFeatureConfiguration> {
    private static final ResourceKey<LootTable> LOOT =
            ResourceKey.create(Registries.LOOT_TABLE, CommunicationsCraft.id("chests/abandoned_tower"));

    public AbandonedTowerFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        Optional<AbandonedTowers.Site> site = AbandonedTowers.in(level.getLevel(), new ChunkPos(context.origin()));
        site.ifPresent(s -> build(level, context.random(), s));
        return site.isPresent();
    }

    static void build(WorldGenLevel level, RandomSource random, AbandonedTowers.Site site) {
        // On water it stands on a platform, so the signal always leads somewhere.
        int ground = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, site.pos().getX(), site.pos().getZ());
        BlockPos base = site.pos().atY(Math.min(ground, level.getMaxBuildHeight() - 16));
        for (int x = -3; x <= 3; x++) {
            for (int z = -3; z <= 3; z++) {
                BlockPos floor = base.offset(x, -1, z);
                boolean corner = Math.abs(x) == 3 && Math.abs(z) == 3;
                if (!corner) set(level, floor, stone(random));
                for (int down = 1; down <= 4 && !corner && !level.getBlockState(floor.below(down)).isSolid(); down++) {
                    set(level, floor.below(down), stone(random));
                }
                for (int up = 1; up <= 8; up++) set(level, floor.above(up), Blocks.AIR.defaultBlockState());
            }
        }
        for (int side : new int[] {-3, 3}) {
            for (int along = -2; along <= 2; along++) {
                if (random.nextInt(3) > 0) set(level, base.offset(side, 0, along), ruinedFrame(random));
                if (random.nextInt(3) > 0 && along != 0) set(level, base.offset(along, 0, side), ruinedFrame(random));
            }
        }
        set(level, base, ModContent.TOWER_BASE.get().defaultBlockState());
        if (level.getBlockEntity(base) instanceof TowerBaseBlockEntity tower) tower.setAbandoned(site.id());
        // The mast broke off, which is why the tower itself shows as dead.
        int mast = 3 + random.nextInt(4);
        for (int i = 1; i <= mast; i++) set(level, base.above(i), ModContent.MAST.get().defaultBlockState());
        set(level, base.offset(2, 0, 1), ModContent.MAST.get().defaultBlockState());
        set(level, base.offset(2, 0, 2), ModContent.FM_ANTENNA.get().defaultBlockState());
        set(level, base.west(), ModContent.CABLE.get().defaultBlockState()
                .setValue(PipeBlock.EAST, true).setValue(PipeBlock.WEST, true));
        set(level, base.west(2), ModContent.COAL_GENERATOR.get().defaultBlockState());
        BlockPos chest = base.north(2);
        set(level, chest, Blocks.CHEST.defaultBlockState());
        RandomizableContainer.setBlockEntityLootTable(level, random, chest, LOOT);
    }

    private static void set(WorldGenLevel level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state, Block.UPDATE_CLIENTS);
    }

    private static BlockState stone(RandomSource random) {
        return switch (random.nextInt(4)) {
            case 0 -> Blocks.CRACKED_STONE_BRICKS.defaultBlockState();
            case 1 -> Blocks.MOSSY_STONE_BRICKS.defaultBlockState();
            case 2 -> Blocks.COBBLESTONE.defaultBlockState();
            default -> Blocks.STONE_BRICKS.defaultBlockState();
        };
    }

    private static BlockState ruinedFrame(RandomSource random) {
        DyeColor color = random.nextInt(3) == 0 ? DyeColor.BROWN : DyeColor.LIGHT_GRAY;
        return ModContent.FRAMING.get(color).get().defaultBlockState();
    }
}
