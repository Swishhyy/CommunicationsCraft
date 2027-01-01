package io.github.swishhyy.communicationscraft.block;

import net.neoforged.neoforge.energy.EnergyStorage;

/** Energy storage whose owner can add and use energy regardless of what neighbours may do. */
final class EnergyBuffer extends EnergyStorage {
    private final Runnable onChange;

    EnergyBuffer(int capacity, int maxReceive, int maxExtract, Runnable onChange) {
        super(capacity, maxReceive, maxExtract);
        this.onChange = onChange;
    }

    @Override
    public int receiveEnergy(int amount, boolean simulate) {
        int moved = super.receiveEnergy(amount, simulate);
        if (moved > 0 && !simulate) onChange.run();
        return moved;
    }

    @Override
    public int extractEnergy(int amount, boolean simulate) {
        int moved = super.extractEnergy(amount, simulate);
        if (moved > 0 && !simulate) onChange.run();
        return moved;
    }

    void setCapacity(int capacity) {
        this.capacity = capacity;
        set(energy);
    }

    void set(int amount) {
        int clamped = Math.clamp(amount, 0, capacity);
        if (clamped == energy) return;
        energy = clamped;
        onChange.run();
    }
}
