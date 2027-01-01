package io.github.swishhyy.communicationscraft.block;

import io.github.swishhyy.communicationscraft.ModContent;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Mast or antenna. Never ticks; it only tells the base below when it is placed or removed. */
public final class TowerPartBlock extends Block {
    public static final VoxelShape MAST_SHAPE = Block.box(3, 0, 3, 13, 16, 13);
    public static final VoxelShape ANTENNA_SHAPE = Block.box(3, 0, 3, 13, 16, 13);

    private final VoxelShape shape;

    public TowerPartBlock(Properties properties, VoxelShape shape) {
        super(properties);
        this.shape = shape;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shape;
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moved) {
        super.onPlace(state, level, pos, oldState, moved);
        if (!oldState.is(this)) notifyBase(level, pos);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        super.onRemove(state, level, pos, newState, moved);
        if (newState.is(this) || level.isClientSide) return;
        notifyBase(level, pos);
        // Nothing above a gap gets power.
        ModuleBlock.setLights(level, pos.above(), false);
    }

    static void notifyBase(Level level, BlockPos pos) {
        if (level.isClientSide) return;
        BlockPos.MutableBlockPos below = pos.mutable().move(0, -1, 0);
        while (level.getBlockState(below).is(ModContent.MAST)) below.move(0, -1, 0);
        if (level.getBlockEntity(below) instanceof TowerBaseBlockEntity base) base.structureChanged();
    }
}
