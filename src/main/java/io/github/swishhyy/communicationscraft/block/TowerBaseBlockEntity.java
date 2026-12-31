package io.github.swishhyy.communicationscraft.block;

import java.util.Locale;
import java.util.UUID;
import io.github.swishhyy.communicationscraft.ChunkLoading;
import io.github.swishhyy.communicationscraft.Config;
import io.github.swishhyy.communicationscraft.ModContent;
import io.github.swishhyy.communicationscraft.radio.BootSequence;
import io.github.swishhyy.communicationscraft.radio.BootSequence.Phase;
import io.github.swishhyy.communicationscraft.radio.Frequency;
import io.github.swishhyy.communicationscraft.radio.TowerNetwork;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.energy.IEnergyStorage;

public final class TowerBaseBlockEntity extends SyncedBlockEntity {
    public static final int MAX_NAME = 32;

    public enum Status {
        LOW_POWER, MAST_BROKEN, NO_MAST, NO_ANTENNA, BOOTING, ON_AIR;

        public Component text(int brokenY) {
            return Component.translatable("communicationscraft.status." + name().toLowerCase(Locale.ROOT), brokenY);
        }
    }

    private final EnergyBuffer energy =
            new EnergyBuffer(Config.TOWER_BUFFER.get(), Integer.MAX_VALUE, 0, () -> {
                energyChanged = true;
                setChanged();
            });
    private String name = "";
    private int frequency = Frequency.DEFAULT;
    private UUID owner = Util.NIL_UUID;
    private int height;
    private boolean antenna;
    private int range;
    private int capacity = Config.TOWER_BUFFER.get();
    /** Tallest intact mast since the antenna last sat on it, used to tell a broken mast from a short one. */
    private int builtHeight;
    private Phase phase = Phase.OFF;
    private long phaseStart = Long.MIN_VALUE / 2;
    private boolean keptLoaded;

    private int displayEnergy;
    private boolean energyChanged;
    private boolean structureChanged = true;

    public TowerBaseBlockEntity(BlockPos pos, BlockState state) {
        super(ModContent.TOWER_BASE_ENTITY.get(), pos, state);
    }

    void serverTick() {
        boolean changed = false;
        if (structureChanged) {
            structureChanged = false;
            scanMast();
            changed = true;
        }
        changed |= tickPower();
        if (changed) {
            updateChunkLoading();
            publish();
        }
        if (changed || energyChanged && level.getGameTime() % 20 == 0) {
            energyChanged = false;
            sync();
        }
    }

    private void scanMast() {
        BlockPos.MutableBlockPos pos = worldPosition.mutable().move(0, 1, 0);
        height = 0;
        while (level.getBlockState(pos).is(ModContent.MAST)) {
            height++;
            pos.move(0, 1, 0);
        }
        antenna = height > 0 && level.getBlockState(pos).is(ModContent.FM_ANTENNA);
        if (antenna || height > builtHeight) builtHeight = height;
        range = antenna ? Config.fmRange().radius(height) : 0;
    }

    /** @return whether the phase changed */
    private boolean tickPower() {
        int usage = Config.TOWER_USAGE.get();
        int stored = energy.getEnergyStored();
        if (phase == Phase.OFF) {
            // Wait for ten seconds of energy, or a weak supply would restart the lights over and over.
            if (stored < Math.min(usage * 200L, energy.getMaxEnergyStored() / 2)) return false;
            setPhase(Phase.BOOTING, SoundEvents.BEACON_POWER_SELECT);
            return true;
        }
        if (stored < usage) {
            setPhase(Phase.OFF, SoundEvents.BEACON_DEACTIVATE);
            return true;
        }
        energy.set(stored - usage);
        if (phase == Phase.BOOTING && phaseTicks() >= BootSequence.duration(height)) {
            setPhase(Phase.ON, SoundEvents.BEACON_ACTIVATE);
            return true;
        }
        return false;
    }

    private void setPhase(Phase next, SoundEvent sound) {
        phase = next;
        phaseStart = level.getGameTime();
        level.playSound(null, worldPosition, sound, SoundSource.BLOCKS, 1.0F, 1.0F);
        level.setBlockAndUpdate(worldPosition, getBlockState()
                .setValue(BlockStateProperties.LIT, BootSequence.screenLit(phase)));
    }

    /**
     * An on-air tower claims a chunk ticket and keeps it through power cuts, so a tower on solar
     * power comes back in the morning. It gives the ticket up when the tower is broken.
     */
    private void updateChunkLoading() {
        int limit = Config.LOADED_TOWERS_PER_PLAYER.get();
        boolean intact = height > 0 && antenna;
        boolean want = intact && limit > 0
                && (keptLoaded || onAir() && TowerNetwork.countKeptLoaded((ServerLevel) level, owner) < limit);
        if (want != keptLoaded) {
            keptLoaded = want;
            forceChunk(want);
        }
    }

    private void forceChunk(boolean add) {
        ChunkPos chunk = new ChunkPos(worldPosition);
        ChunkLoading.TOWERS.forceChunk((ServerLevel) level, worldPosition, chunk.x, chunk.z, add, true);
    }

    private void publish() {
        TowerNetwork.get((ServerLevel) level).put(
                new TowerNetwork.Station(worldPosition, displayName(), frequency, range(), onAir(), owner, keptLoaded));
    }

    void structureChanged() {
        structureChanged = true;
    }

    void removedFromWorld() {
        if (!(level instanceof ServerLevel server)) return;
        if (keptLoaded) forceChunk(false);
        TowerNetwork.get(server).remove(worldPosition);
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        if (level instanceof ServerLevel server) TowerNetwork.get(server).setOffAir(worldPosition);
    }

    /** Whose chunk loading limit this tower counts towards. */
    public void setOwner(UUID owner) {
        this.owner = owner;
        setChanged();
    }

    /** Applies the settings from the status screen. */
    public void configure(String name, int frequency) {
        this.name = name.strip();
        this.frequency = Frequency.clamp(frequency);
        publish();
        sync();
    }

    private long phaseTicks() {
        return level.getGameTime() - phaseStart;
    }

    public IEnergyStorage energy() {
        return energy;
    }

    public String name() {
        return name;
    }

    public String displayName() {
        return name.isEmpty() ? "FM " + Frequency.format(frequency) : name;
    }

    public int frequency() {
        return frequency;
    }

    public int height() {
        return height;
    }

    public boolean hasAntenna() {
        return antenna;
    }

    public Phase phase() {
        return phase;
    }

    public long phaseStart() {
        return phaseStart;
    }

    public boolean keptLoaded() {
        return keptLoaded;
    }

    public boolean onAir() {
        return status() == Status.ON_AIR;
    }

    public int range() {
        return range;
    }

    public int displayEnergy() {
        return displayEnergy;
    }

    /** The server's buffer size, also on clients with another config. */
    public int capacity() {
        return capacity;
    }

    public int brokenY() {
        return worldPosition.getY() + height + 1;
    }

    public Status status() {
        if (phase == Phase.OFF) return Status.LOW_POWER;
        if (height < builtHeight) return Status.MAST_BROKEN;
        if (height == 0) return Status.NO_MAST;
        if (!antenna) return Status.NO_ANTENNA;
        return phase == Phase.BOOTING ? Status.BOOTING : Status.ON_AIR;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("energy", energy.getEnergyStored());
        tag.putString("name", name);
        tag.putInt("frequency", frequency);
        tag.putUUID("owner", owner);
        tag.putInt("height", height);
        tag.putBoolean("antenna", antenna);
        tag.putInt("built_height", builtHeight);
        tag.putInt("range", range);
        tag.putInt("capacity", energy.getMaxEnergyStored());
        tag.putString("phase", phase.name());
        tag.putLong("phase_start", phaseStart);
        tag.putBoolean("kept_loaded", keptLoaded);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        // The client's own buffer size may be smaller than the server's, so it only displays this value.
        displayEnergy = tag.getInt("energy");
        energy.set(displayEnergy);
        capacity = tag.getInt("capacity");
        range = tag.getInt("range");
        name = tag.getString("name");
        frequency = Frequency.clamp(tag.getInt("frequency"));
        owner = tag.hasUUID("owner") ? tag.getUUID("owner") : Util.NIL_UUID;
        height = tag.getInt("height");
        antenna = tag.getBoolean("antenna");
        builtHeight = tag.getInt("built_height");
        phase = switch (tag.getString("phase")) {
            case "ON" -> Phase.ON;
            case "BOOTING" -> Phase.BOOTING;
            default -> Phase.OFF;
        };
        phaseStart = tag.getLong("phase_start");
        keptLoaded = tag.getBoolean("kept_loaded");
    }
}
