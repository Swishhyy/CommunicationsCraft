package io.github.swishhyy.communicationscraft.radio;

import java.util.Locale;
import net.minecraft.network.chat.Component;

/** What a tower can do besides broadcasting. Each comes from a block mounted on the mast. */
public enum TowerModule {
    REMOTE, ALERT, GPS, RADAR, PHONE, AE2, RELAY, DISH, AMPLIFIER, REPEATER, UPLINK, LIGHTNING, WIND, BATTERY, FLOODLIGHT;

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public Component text() {
        return Component.translatable("block.communicationscraft." + id() + "_module");
    }

    /** Whether it covers an area of its own that grows with its height. */
    public boolean hasRange() {
        return ordinal() <= AE2.ordinal() || this == REPEATER;
    }

    public boolean usesPower() {
        return this != LIGHTNING && this != WIND && this != BATTERY;
    }

    /** Whether more than one on a tower does anything. */
    public boolean isStackable() {
        return this == AMPLIFIER || this == FLOODLIGHT;
    }
}
