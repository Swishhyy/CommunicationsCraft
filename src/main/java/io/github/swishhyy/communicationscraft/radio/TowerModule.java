package io.github.swishhyy.communicationscraft.radio;

import java.util.Locale;
import net.minecraft.network.chat.Component;

/** What a tower can do besides broadcasting. Each comes from a block mounted on the mast. */
public enum TowerModule {
    REMOTE, ALERT, GPS, RADAR, PHONE, AE2;

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public Component text() {
        return Component.translatable("block.communicationscraft." + id() + "_module");
    }
}
