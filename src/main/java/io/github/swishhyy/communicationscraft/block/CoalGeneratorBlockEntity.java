package io.github.swishhyy.communicationscraft.block;

import io.github.swishhyy.communicationscraft.Config;
import io.github.swishhyy.communicationscraft.ModContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.items.ItemStackHandler;

public final class CoalGeneratorBlockEntity extends BlockEntity implements MenuProvider {
    /** One coal burns as long as in a furnace. */
    static final int BURN_TICKS = 1600;
    private static final int BUFFER_TICKS = 250;

    private final ItemStackHandler fuel = new ItemStackHandler(1) {
        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return stack.is(ItemTags.COALS);
        }

        @Override
        protected void onContentsChanged(int slot) {
            setChanged();
        }
    };
    private final EnergyBuffer energy = new EnergyBuffer(
            (int) Math.min(Integer.MAX_VALUE, (long) Config.GENERATOR_OUTPUT.get() * BUFFER_TICKS),
            0, Integer.MAX_VALUE, this::setChanged);
    private int burning;

    /** Percentages, because menu data is sent as 16 bit numbers. */
    private final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            return index == 0 ? Math.ceilDiv(burning * 100, BURN_TICKS)
                    : (int) (energy.getEnergyStored() * 100L / energy.getMaxEnergyStored());
        }

        @Override
        public void set(int index, int value) {}

        @Override
        public int getCount() {
            return 2;
        }
    };

    public CoalGeneratorBlockEntity(BlockPos pos, BlockState state) {
        super(ModContent.COAL_GENERATOR_ENTITY.get(), pos, state);
    }

    void serverTick() {
        int output = Config.GENERATOR_OUTPUT.get();
        if (burning == 0 && energy.getEnergyStored() + output <= energy.getMaxEnergyStored()
                && !fuel.extractItem(0, 1, false).isEmpty()) {
            burning = BURN_TICKS;
        }
        if (burning > 0) {
            burning--;
            energy.set((int) Math.min(energy.getMaxEnergyStored(), (long) energy.getEnergyStored() + output));
            setChanged();
        }
        if (getBlockState().getValue(BlockStateProperties.LIT) != burning > 0) {
            level.setBlockAndUpdate(worldPosition, getBlockState().setValue(BlockStateProperties.LIT, burning > 0));
        }
        if (energy.getEnergyStored() > 0) pushEnergy();
    }

    private void pushEnergy() {
        for (Direction side : Direction.values()) {
            IEnergyStorage target =
                    level.getCapability(Capabilities.EnergyStorage.BLOCK, worldPosition.relative(side), side.getOpposite());
            if (target != null && target.canReceive()) {
                energy.extractEnergy(target.receiveEnergy(energy.getEnergyStored(), false), false);
            }
        }
    }

    public IEnergyStorage energy() {
        return energy;
    }

    public ItemStackHandler fuel() {
        return fuel;
    }

    @Override
    public Component getDisplayName() {
        return getBlockState().getBlock().getName();
    }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new CoalGeneratorMenu(id, inventory, fuel, data, ContainerLevelAccess.create(level, worldPosition));
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("fuel", fuel.serializeNBT(registries));
        tag.putInt("energy", energy.getEnergyStored());
        tag.putInt("burning", burning);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        fuel.deserializeNBT(registries, tag.getCompound("fuel"));
        energy.set(tag.getInt("energy"));
        burning = tag.getInt("burning");
    }
}
