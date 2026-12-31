package io.github.swishhyy.communicationscraft.block;

import io.github.swishhyy.communicationscraft.Config;
import io.github.swishhyy.communicationscraft.ModContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.energy.IEnergyStorage;

/** Blocks all radio around it. LIT means it is running. A redstone signal switches it off. */
public final class JammerBlockEntity extends DeviceBlockEntity {
    private final EnergyBuffer energy = new EnergyBuffer(
            (int) Math.clamp(Config.JAMMER_USAGE.get() * 200L, 1, Integer.MAX_VALUE), Integer.MAX_VALUE, 0, this::setChanged);

    public JammerBlockEntity(BlockPos pos, BlockState state) {
        super(ModContent.JAMMER_ENTITY.get(), pos, state);
    }

    @Override
    void serverTick() {
        int usage = Config.JAMMER_USAGE.get();
        boolean run = Config.JAMMER_ENABLED.get() && energy.getEnergyStored() >= usage && !level.hasNeighborSignal(worldPosition);
        if (run) energy.set(energy.getEnergyStored() - usage);
        setLit(run);
    }

    @Override
    void use(Player player) {
        if (level.isClientSide) return;
        String key = !Config.JAMMER_ENABLED.get() ? "disabled" : isLit() ? "running" : "off";
        player.displayClientMessage(Component.translatable("communicationscraft.jammer." + key, Config.JAMMER_RADIUS.get()), true);
    }

    public boolean isRunning() {
        return isLit();
    }

    public IEnergyStorage energy() {
        return energy;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("energy", energy.getEnergyStored());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        energy.set(tag.getInt("energy"));
    }
}
