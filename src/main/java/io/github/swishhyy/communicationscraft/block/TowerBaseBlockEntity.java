package io.github.swishhyy.communicationscraft.block;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import io.github.swishhyy.communicationscraft.ChunkLoading;
import io.github.swishhyy.communicationscraft.Config;
import io.github.swishhyy.communicationscraft.ModContent;
import io.github.swishhyy.communicationscraft.radio.BootSequence.Phase;
import io.github.swishhyy.communicationscraft.radio.BootSequence;
import io.github.swishhyy.communicationscraft.radio.Frequency;
import io.github.swishhyy.communicationscraft.radio.RadioServer;
import io.github.swishhyy.communicationscraft.radio.TowerModule;
import io.github.swishhyy.communicationscraft.radio.TowerNetwork;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.scores.PlayerTeam;
import net.neoforged.neoforge.energy.IEnergyStorage;

public final class TowerBaseBlockEntity extends SyncedBlockEntity {
    public static final int MAX_NAME = 32;
    public static final int MAX_AD_EVERY = 10;
    private static final int MAX_TAPES = 8;
    private static final int MAX_AMPLIFIERS = 5;
    private static final int AMPLIFIER_PERCENT = 10;
    private static final int NO_WIND = Integer.MIN_VALUE;
    private static final int LISTENER_TICKS = 40;
    private static final int CHUNK_LIMIT_TICKS = 200;
    private static final int EMERGENCY_TICKS = 25;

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
    private String ownerName = "";
    /** Only the owner, their team and operators may change the tower. */
    private boolean locked = true;
    private int height;
    private boolean antenna;
    /** The antenna is an AM antenna. */
    private boolean am;
    private int range;
    private final Map<TowerModule, Integer> modules = new EnumMap<>(TowerModule.class);
    /** Where a directional dish points, or null without one. */
    private Direction beam;
    /** Height of a wind turbine in the open, or NO_WIND. */
    private int windY = NO_WIND;
    private int usage;
    private int listeners;
    private String emergency = "";
    private long emergencyUntil;
    private final List<ItemStack> tapes = new ArrayList<>();
    private int adEvery = 3;
    /** Set on the base of an abandoned tower until someone starts or breaks it. */
    private long abandonedId;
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
        long time = level.getGameTime();
        if (!emergency.isEmpty() && time > emergencyUntil) {
            emergency = "";
            changed = true;
        }
        // Another tower of the owner may have given up its place in the chunk loading limit.
        if (!keptLoaded && onAir() && time % CHUNK_LIMIT_TICKS == 0) changed = true;
        if (time % LISTENER_TICKS == 0) {
            int count = onAir() ? RadioServer.listeners(level, worldPosition) : 0;
            changed |= count != listeners;
            listeners = count;
        }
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
        modules.clear();
        beam = null;
        windY = NO_WIND;
        while (level.getBlockState(pos).is(ModContent.MAST)) {
            height++;
            for (Direction side : Direction.Plane.HORIZONTAL) {
                // Going up, so the highest module of each type counts.
                ModuleBlock.mounted(level, pos, side).ifPresent(module -> addModule(module, pos.relative(side), side));
            }
            pos.move(0, 1, 0);
        }
        boolean hasAm = level.getBlockState(pos).is(ModContent.AM_ANTENNA);
        antenna = height > 0 && (hasAm || level.getBlockState(pos).is(ModContent.FM_ANTENNA));
        if (antenna) {
            am = hasAm;
            frequency = Frequency.inBand(frequency, am);
        }
        if (antenna || height > builtHeight) builtHeight = height;
        range = antenna ? Config.radius(am ? Config.AM_RANGE : Config.FM_RANGE, height) : 0;
        int amplifiers = Math.min(MAX_AMPLIFIERS, modules.getOrDefault(TowerModule.AMPLIFIER, 0));
        range += range * amplifiers * AMPLIFIER_PERCENT / 100;
        // A dish sends most of the power one way, see Station.signal.
        if (beam != null) range /= 2;
        usage = Config.TOWER_USAGE.get();
        modules.forEach((module, value) -> {
            if (module.usesPower()) usage += Config.MODULE_USAGE.get() * (module.isStackable() ? value : 1);
        });
        updateCapacity();
        ModuleBlock.setLights(level, worldPosition.above(), phase == Phase.ON);
    }

    private void addModule(TowerModule module, BlockPos pos, Direction side) {
        if (module.hasRange()) {
            modules.put(module, Config.radius(module == TowerModule.AE2 ? Config.AE2_RANGE : Config.MODULE_RANGE, height));
        } else {
            modules.merge(module, 1, Integer::sum);
        }
        if (module == TowerModule.DISH) beam = side;
        if (module == TowerModule.WIND && level.canSeeSky(pos)) windY = pos.getY();
    }

    private void updateCapacity() {
        energy.setCapacity((int) Math.min(Integer.MAX_VALUE, (long) Config.TOWER_BUFFER.get()
                + (modules.containsKey(TowerModule.BATTERY) ? Config.BATTERY_CAPACITY.get() : 0)));
    }

    /** FE per tick from a wind turbine. It likes height and bad weather. */
    public int windOutput() {
        if (windY == NO_WIND) return 0;
        double height = Math.clamp((windY - level.getSeaLevel()) / 100.0, 0.1, 1);
        double weather = level.isThundering() ? 2 : level.isRaining() ? 1.5 : 1;
        return (int) Math.round(Config.WIND_OUTPUT.get() * height * weather);
    }

    /** A tower lightning rod caught a strike. */
    public void struck() {
        energy.receiveEnergy(Config.LIGHTNING_ENERGY.get(), false);
    }

    /** Takes over every radio in range for as long as this is called at least once a second. */
    void broadcastEmergency(String message) {
        if (!Config.EMERGENCY_BROADCASTS.get()) return;
        emergencyUntil = level.getGameTime() + EMERGENCY_TICKS;
        if (message.equals(emergency)) return;
        emergency = message;
        publish();
    }

    /** @return whether the phase changed */
    private boolean tickPower() {
        energy.receiveEnergy(windOutput(), false);
        int stored = energy.getEnergyStored();
        if (phase == Phase.OFF) {
            // Wait for ten seconds of energy, or a weak supply would restart the lights over and over.
            if (stored < Math.min(usage * 200L, energy.getMaxEnergyStored() / 2)) return false;
            setPhase(Phase.BOOTING, SoundEvents.BEACON_POWER_SELECT);
            silenceAbandoned();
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
        structureChanged = true;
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
                new TowerNetwork.Station(worldPosition, displayName(), frequency, range(), onAir(), owner, keptLoaded,
                Map.copyOf(modules), tapes.stream().map(tape -> tape.get(ModContent.TRACK.get())).toList(), adEvery,
                Optional.ofNullable(beam), emergency));
    }

    void structureChanged() {
        structureChanged = true;
    }

    void removedFromWorld() {
        if (!(level instanceof ServerLevel server)) return;
        if (keptLoaded) forceChunk(false);
        TowerNetwork.get(server).remove(worldPosition);
        silenceAbandoned();
        ModuleBlock.setLights(level, worldPosition.above(), false);
        for (ItemStack tape : tapes) {
            Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), tape);
        }
    }

    public void setAbandoned(long id) {
        abandonedId = id;
        setChanged();
    }

    /** The old broadcast ends when someone takes the tower over or breaks it. */
    private void silenceAbandoned() {
        if (abandonedId == 0) return;
        TowerNetwork.get((ServerLevel) level).silence(abandonedId);
        abandonedId = 0;
    }

    /** @return false if there is no room */
    public boolean insertTape(ItemStack tape) {
        if (tapes.size() >= MAX_TAPES) return false;
        tapes.add(tape.copyWithCount(1));
        publish();
        sync();
        return true;
    }

    ItemStack removeTape() {
        ItemStack tape = tapes.removeLast();
        publish();
        sync();
        return tape;
    }

    public List<ItemStack> tapes() {
        return tapes;
    }

    /** Songs between two ads, 0 for no ads. */
    public int adEvery() {
        return adEvery;
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        if (level instanceof ServerLevel server) TowerNetwork.get(server).setOffAir(worldPosition);
    }

    /** A tower that nobody placed, such as an abandoned one, belongs to whoever sets it up. */
    public void claim(Player player) {
        if (owner.equals(Util.NIL_UUID)) setOwner(player.getUUID(), player.getGameProfile().getName());
    }

    /** Whose chunk loading limit this tower counts towards. */
    public void setOwner(UUID owner, String name) {
        this.owner = owner;
        ownerName = name;
        setChanged();
    }

    /** Works on both sides. */
    public boolean mayEdit(Player player) {
        if (!locked || owner.equals(Util.NIL_UUID) || owner.equals(player.getUUID()) || player.hasPermissions(2)) return true;
        PlayerTeam team = level.getScoreboard().getPlayersTeam(ownerName);
        return team != null && team == player.getTeam();
    }

    public boolean isLocked() {
        return locked;
    }

    public void setLocked(boolean locked) {
        this.locked = locked;
        sync();
    }

    public String ownerName() {
        return ownerName;
    }

    /** Applies the settings from the status screen. */
    public void configure(String name, int frequency, int adEvery) {
        this.name = name.strip();
        this.frequency = Frequency.inBand(frequency, am);
        this.adEvery = Math.clamp(adEvery, 0, MAX_AD_EVERY);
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
        return name.isEmpty() ? (am ? "AM " : "FM ") + Frequency.format(frequency) : name;
    }

    public int frequency() {
        return frequency;
    }

    public int height() {
        return height;
    }

    public boolean isAm() {
        return am;
    }

    public Map<TowerModule, Integer> modules() {
        return modules;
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

    public Optional<Direction> beam() {
        return Optional.ofNullable(beam);
    }

    /** Players who hear this station right now. */
    public int listeners() {
        return listeners;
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
        tag.putString("owner_name", ownerName);
        tag.putBoolean("locked", locked);
        if (beam != null) tag.putString("beam", beam.getSerializedName());
        tag.putInt("listeners", listeners);
        tag.putInt("height", height);
        tag.putBoolean("antenna", antenna);
        tag.putInt("built_height", builtHeight);
        tag.putInt("range", range);
        tag.putInt("capacity", energy.getMaxEnergyStored());
        tag.putString("phase", phase.name());
        tag.putLong("phase_start", phaseStart);
        tag.putBoolean("kept_loaded", keptLoaded);
        tag.putBoolean("am", am);
        tag.putInt("ad_every", adEvery);
        tag.putLong("abandoned", abandonedId);
        CompoundTag moduleTag = new CompoundTag();
        modules.forEach((module, radius) -> moduleTag.putInt(module.name(), radius));
        tag.put("modules", moduleTag);
        ListTag tapeTag = new ListTag();
        for (ItemStack tape : tapes) tapeTag.add(tape.save(registries));
        tag.put("tapes", tapeTag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        // The client's own buffer size may be smaller than the server's, so it only displays this value.
        displayEnergy = tag.getInt("energy");
        capacity = tag.getInt("capacity");
        range = tag.getInt("range");
        name = tag.getString("name");
        frequency = Frequency.clamp(tag.getInt("frequency"));
        owner = tag.hasUUID("owner") ? tag.getUUID("owner") : Util.NIL_UUID;
        ownerName = tag.getString("owner_name");
        // Towers from before the lock existed have no entry.
        locked = !tag.contains("locked") || tag.getBoolean("locked");
        beam = Direction.byName(tag.getString("beam"));
        listeners = tag.getInt("listeners");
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
        am = tag.getBoolean("am");
        // Towers from before tapes existed have no entry.
        if (tag.contains("ad_every")) adEvery = tag.getInt("ad_every");
        abandonedId = tag.getLong("abandoned");
        modules.clear();
        for (TowerModule module : TowerModule.values()) {
            if (tag.getCompound("modules").contains(module.name())) modules.put(module, tag.getCompound("modules").getInt(module.name()));
        }
        updateCapacity();
        energy.set(displayEnergy);
        tapes.clear();
        for (Tag tape : tag.getList("tapes", Tag.TAG_COMPOUND)) {
            ItemStack.parse(registries, tape).filter(stack -> stack.has(ModContent.TRACK.get())).ifPresent(tapes::add);
        }
    }
}
