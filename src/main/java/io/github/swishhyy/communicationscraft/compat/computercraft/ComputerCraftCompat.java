package io.github.swishhyy.communicationscraft.compat.computercraft;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import io.github.swishhyy.communicationscraft.ModContent;
import io.github.swishhyy.communicationscraft.block.RadioReceiverBlockEntity;
import io.github.swishhyy.communicationscraft.block.TowerBaseBlockEntity;
import io.github.swishhyy.communicationscraft.radio.Frequency;
import io.github.swishhyy.communicationscraft.radio.MusicLibrary;
import io.github.swishhyy.communicationscraft.radio.RadioServer;
import io.github.swishhyy.communicationscraft.radio.StationLinks;
import io.github.swishhyy.communicationscraft.radio.TowerNetwork;
import dan200.computercraft.api.lua.LuaException;
import dan200.computercraft.api.lua.LuaFunction;
import dan200.computercraft.api.peripheral.IPeripheral;
import dan200.computercraft.api.peripheral.PeripheralCapability;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.StringUtil;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

/** Only loaded when CC: Tweaked is installed. */
public final class ComputerCraftCompat {
    private ComputerCraftCompat() {}

    public static void register(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(PeripheralCapability.get(), ModContent.TOWER_BASE_ENTITY.get(), (base, side) -> new Tower(base));
        event.registerBlockEntity(PeripheralCapability.get(), ModContent.RADIO_RECEIVER_ENTITY.get(), (radio, side) -> new Receiver(radio));
    }

    /** MHz for FM and kHz for AM, as people write them. */
    private static double shown(int frequency) {
        return Double.parseDouble(Frequency.format(frequency).split(" ")[0]);
    }

    private static int parse(double shown) throws LuaException {
        int frequency = Frequency.parse(shown);
        if (frequency != Frequency.clamp(frequency)) throw new LuaException("Expected 87.5 to 108 (MHz) or 530 to 1700 (kHz)");
        return frequency;
    }

    public record Tower(TowerBaseBlockEntity base) implements IPeripheral {
        @Override
        public String getType() {
            return "radio_tower";
        }

        @Override
        public boolean equals(IPeripheral other) {
            return other instanceof Tower tower && tower.base == base;
        }

        @LuaFunction(mainThread = true)
        public final String getName() {
            return base.displayName();
        }

        @LuaFunction(mainThread = true)
        public final void setName(String name) {
            String clean = StringUtil.filterText(name);
            base.configure(clean.substring(0, Math.min(clean.length(), TowerBaseBlockEntity.MAX_NAME)), base.frequency(), base.adEvery());
        }

        @LuaFunction(mainThread = true)
        public final double getFrequency() {
            return shown(base.frequency());
        }

        @LuaFunction(mainThread = true)
        public final void setFrequency(double frequency) throws LuaException {
            int parsed = parse(frequency);
            if (Frequency.isAm(parsed) != base.isAm()) throw new LuaException("The antenna is for the other band");
            base.configure(base.name(), parsed, base.adEvery());
        }

        @LuaFunction(mainThread = true)
        public final String getStatus() {
            return base.status().name().toLowerCase(Locale.ROOT);
        }

        @LuaFunction(mainThread = true)
        public final boolean isOnAir() {
            return base.onAir();
        }

        @LuaFunction(mainThread = true)
        public final int getRange() {
            return base.range();
        }

        @LuaFunction(mainThread = true)
        public final int getHeight() {
            return base.height();
        }

        @LuaFunction(mainThread = true)
        public final int getEnergy() {
            return base.energy().getEnergyStored();
        }

        @LuaFunction(mainThread = true)
        public final int getEnergyCapacity() {
            return base.energy().getMaxEnergyStored();
        }

        /** Players who hear this station right now. */
        @LuaFunction(mainThread = true)
        public final int getListeners() {
            return base.listeners();
        }

        /** Module names with their range, or how many there are of those without one. */
        @LuaFunction(mainThread = true)
        public final Map<String, Integer> getModules() {
            Map<String, Integer> modules = new HashMap<>();
            base.modules().forEach((module, range) -> modules.put(module.id(), range));
            return modules;
        }

        /** The title of the current track, or nil. */
        @LuaFunction(mainThread = true)
        public final String getNowPlaying() {
            if (RadioServer.isLive(base.getLevel(), base.getBlockPos())) return null;
            return TowerNetwork.get((ServerLevel) base.getLevel()).station(base.getBlockPos()).filter(TowerNetwork.Station::onAir)
                    .map(station -> StationLinks.source((ServerLevel) base.getLevel(), station)).flatMap(MusicLibrary::slot).map(slot -> slot.track().title()).orElse(null);
        }

        @LuaFunction(mainThread = true)
        public final boolean isLive() {
            return RadioServer.isLive(base.getLevel(), base.getBlockPos());
        }
    }

    public record Receiver(RadioReceiverBlockEntity radio) implements IPeripheral {
        @Override
        public String getType() {
            return "radio_receiver";
        }

        @Override
        public boolean equals(IPeripheral other) {
            return other instanceof Receiver receiver && receiver.radio == radio;
        }

        @LuaFunction(mainThread = true)
        public final double getFrequency() {
            return shown(radio.frequency());
        }

        @LuaFunction(mainThread = true)
        public final void setFrequency(double frequency) throws LuaException {
            radio.configure(parse(frequency), radio.volume(), radio.isOn());
        }

        @LuaFunction(mainThread = true)
        public final int getVolume() {
            return radio.volume();
        }

        @LuaFunction(mainThread = true)
        public final void setVolume(int volume) {
            radio.configure(radio.frequency(), volume, radio.isOn());
        }

        @LuaFunction(mainThread = true)
        public final boolean isOn() {
            return radio.isOn();
        }

        @LuaFunction(mainThread = true)
        public final void setOn(boolean on) {
            radio.configure(radio.frequency(), radio.volume(), on);
        }

        /** The name of the station, or nil. */
        @LuaFunction(mainThread = true)
        public final String getStation() {
            return radio.reception().map(reception -> reception.station().name()).orElse(null);
        }

        /** 0 to 1. */
        @LuaFunction(mainThread = true)
        public final double getSignal() {
            return radio.reception().map(reception -> (double) reception.signal()).orElse(0.0);
        }
    }
}
