package io.github.swishhyy.communicationscraft.block;

import java.util.List;
import java.util.Optional;
import io.github.swishhyy.communicationscraft.ModContent;
import io.github.swishhyy.communicationscraft.radio.TowerModule;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** Mounted on the side of a mast. Never ticks; the base looks for it. */
public final class ModuleBlock extends Block {
    /** Away from the mast. */
    private static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    private static final VoxelShape NORTH = Block.box(3, 2, 5, 13, 14, 16);

    private final TowerModule module;

    public ModuleBlock(Properties properties, TowerModule module) {
        super(properties);
        this.module = module;
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(BlockStateProperties.LIT, false));
    }

    /** The module on one side of a mast block. */
    static Optional<TowerModule> mounted(Level level, BlockPos mast, Direction side) {
        BlockState state = level.getBlockState(mast.relative(side));
        return state.getBlock() instanceof ModuleBlock block && state.getValue(FACING) == side
                ? Optional.of(block.module) : Optional.empty();
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, BlockStateProperties.LIT);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        for (Direction toMast : context.getNearestLookingDirections()) {
            if (toMast.getAxis().isHorizontal()
                    && context.getLevel().getBlockState(context.getClickedPos().relative(toMast)).is(ModContent.MAST)) {
                return defaultBlockState().setValue(FACING, toMast.getOpposite());
            }
        }
        return null;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return DeviceBlock.rotate(NORTH, state.getValue(FACING));
    }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moved) {
        super.onPlace(state, level, pos, oldState, moved);
        if (!oldState.is(this)) notifyBase(state, level, pos);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moved) {
        super.onRemove(state, level, pos, newState, moved);
        if (!newState.is(this)) notifyBase(state, level, pos);
    }

    /** Switches every floodlight on the mast that starts at a place. */
    static void setLights(Level level, BlockPos mast, boolean lit) {
        BlockPos.MutableBlockPos pos = mast.mutable();
        for (; level.getBlockState(pos).is(ModContent.MAST); pos.move(0, 1, 0)) {
            for (Direction side : Direction.Plane.HORIZONTAL) {
                BlockState state = level.getBlockState(pos.relative(side));
                if (mounted(level, pos, side).filter(TowerModule.FLOODLIGHT::equals).isPresent()
                        && state.getValue(BlockStateProperties.LIT) != lit) {
                    level.setBlockAndUpdate(pos.relative(side), state.setValue(BlockStateProperties.LIT, lit));
                }
            }
        }
    }

    private static void notifyBase(BlockState state, Level level, BlockPos pos) {
        BlockPos mast = pos.relative(state.getValue(FACING).getOpposite());
        if (level.getBlockState(mast).is(ModContent.MAST)) TowerPartBlock.notifyBase(level, mast);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("communicationscraft.module." + module.id()).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("communicationscraft.module.help").withStyle(ChatFormatting.DARK_GRAY));
    }
}
