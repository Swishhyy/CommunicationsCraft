package io.github.swishhyy.communicationscraft.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import io.github.swishhyy.communicationscraft.network.MapView.Blip;
import io.github.swishhyy.communicationscraft.network.MapView.Kind;
import io.github.swishhyy.communicationscraft.network.TowerList;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/** Towers and radar contacts for map mods. The compat classes listen here, so nothing else knows about them. */
public final class MapMarkers {
    private static final long CONTACT_MS = 3000;
    private static final long UPDATE_MS = 1000;

    private static final List<Consumer<List<Blip>>> LISTENERS = new ArrayList<>();
    private static List<Blip> towers = List.of();
    private static List<Blip> contacts = List.of();
    private static long contactsAt;
    private static long updatedAt;
    private static List<Blip> shown = List.of();
    private static ResourceKey<Level> shownIn;

    private MapMarkers() {}

    /** The listener gets all markers of the current dimension whenever they change. */
    public static void listen(Consumer<List<Blip>> listener) {
        LISTENERS.add(listener);
    }

    public static void onTowers(TowerList list) {
        towers = list.towers();
    }

    static void onContacts(List<Blip> blips) {
        List<Blip> living = blips.stream().filter(b -> b.kind() != Kind.TOWER && b.kind() != Kind.SELF).toList();
        if (living.isEmpty()) return;
        contacts = living;
        contactsAt = System.currentTimeMillis();
    }

    static void tick() {
        long now = System.currentTimeMillis();
        Level level = Minecraft.getInstance().level;
        if (LISTENERS.isEmpty() || level == null || now - updatedAt < UPDATE_MS) return;
        updatedAt = now;
        if (now - contactsAt > CONTACT_MS) contacts = List.of();
        List<Blip> next = new ArrayList<>(towers);
        next.addAll(contacts);
        if (next.equals(shown) && level.dimension() == shownIn) return;
        shown = next;
        shownIn = level.dimension();
        LISTENERS.forEach(listener -> listener.accept(shown));
    }

    static List<Blip> shown() {
        return shown;
    }

    static boolean hasListeners() {
        return !LISTENERS.isEmpty();
    }

    static void reset() {
        towers = contacts = shown = List.of();
        shownIn = null;
    }

    public static String label(Blip blip) {
        return blip.label().isEmpty() ? Component.translatable(
                "communicationscraft.marker." + blip.kind().name().toLowerCase(Locale.ROOT)).getString() : blip.label();
    }

    public static int color(Blip blip) {
        return ClientMaps.color(blip.kind()) & 0xFFFFFF;
    }
}
