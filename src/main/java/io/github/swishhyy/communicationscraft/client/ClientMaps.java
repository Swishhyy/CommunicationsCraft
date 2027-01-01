package io.github.swishhyy.communicationscraft.client;

import com.mojang.blaze3d.platform.NativeImage;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import io.github.swishhyy.communicationscraft.network.MapView.Blip;
import io.github.swishhyy.communicationscraft.network.MapView.Kind;
import io.github.swishhyy.communicationscraft.network.MapView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.material.MapColor;

/** Pictures of radar screens and of the player's own GPS or radar. */
public final class ClientMaps {
    private static final long TIMEOUT_MS = 10_000;
    private static final int BACKGROUND = 0xFF10161A;
    private static final int RING = 0xFF6FE07A;

    static final class Picture {
        final DynamicTexture texture = new DynamicTexture(MapView.SIZE, MapView.SIZE, false);
        final ResourceLocation id = Minecraft.getInstance().getTextureManager().register("communicationscraft_map", texture);
        MapView view;
        long updated;
    }

    /** The empty key is the picture in the player's hands. */
    private static final Map<Optional<BlockPos>, Picture> PICTURES = new HashMap<>();

    private ClientMaps() {}

    public static void onView(MapView view) {
        Picture picture = PICTURES.computeIfAbsent(view.screen(), key -> new Picture());
        picture.view = view;
        picture.updated = System.currentTimeMillis();
        if (view.colors().length > 0) {
            draw(view, picture.texture.getPixels());
            picture.texture.upload();
        }
        MapMarkers.onContacts(view.blips());
    }

    static Optional<Picture> find(Optional<BlockPos> screen) {
        return Optional.ofNullable(PICTURES.get(screen));
    }

    static void tick() {
        long now = System.currentTimeMillis();
        PICTURES.values().removeIf(picture -> now - picture.updated > TIMEOUT_MS && release(picture));
    }

    static void reset() {
        PICTURES.values().forEach(ClientMaps::release);
        PICTURES.clear();
    }

    /** The next picture on a handheld must not start with the last one of the other device. */
    static void forgetHandheld() {
        Picture picture = PICTURES.remove(Optional.<BlockPos>empty());
        if (picture != null) release(picture);
    }

    private static boolean release(Picture picture) {
        Minecraft.getInstance().getTextureManager().release(picture.id);
        return true;
    }

    static int color(Kind kind) {
        return switch (kind) {
            case SELF -> 0xFFFFFFFF;
            case PLAYER -> 0xFF4DA3FF;
            case MONSTER -> 0xFFFF4B3E;
            case ANIMAL -> 0xFFB7E36A;
            case TOWER -> 0xFFFFC14D;
            case TRACKED -> 0xFFE07BFF;
        };
    }

    private static void draw(MapView view, NativeImage image) {
        for (int i = 0; i < view.colors().length; i++) {
            int color = MapColor.getColorFromPackedId(view.colors()[i]);
            image.setPixelRGBA(i % MapView.SIZE, i / MapView.SIZE, color == 0 ? abgr(BACKGROUND) : color);
        }
        for (Blip blip : view.blips()) {
            int r = blip.radius() / view.scale();
            int steps = Math.min(4 * r, 4096);
            for (int i = 0; i < steps; i++) {
                double angle = 2 * Math.PI * i / steps;
                pixel(image, x(view, blip) + (int) Math.round(r * Math.cos(angle)), y(view, blip) + (int) Math.round(r * Math.sin(angle)), RING);
            }
        }
        for (Blip blip : view.blips()) {
            for (int dx = -2; dx <= 2; dx++) {
                for (int dy = -2; dy <= 2; dy++) {
                    int distance = Math.max(Math.abs(dx), Math.abs(dy));
                    if (Math.abs(dx) + Math.abs(dy) > 3) continue;
                    pixel(image, x(view, blip) + dx, y(view, blip) + dy, distance == 2 ? 0xFF000000 : color(blip.kind()));
                }
            }
        }
    }

    static int x(MapView view, Blip blip) {
        return Math.floorDiv(blip.x() - view.centerX(), view.scale()) + MapView.SIZE / 2;
    }

    static int y(MapView view, Blip blip) {
        return Math.floorDiv(blip.z() - view.centerZ(), view.scale()) + MapView.SIZE / 2;
    }

    private static void pixel(NativeImage image, int x, int y, int argb) {
        if (x >= 0 && y >= 0 && x < MapView.SIZE && y < MapView.SIZE) image.setPixelRGBA(x, y, abgr(argb));
    }

    private static int abgr(int argb) {
        return argb & 0xFF00FF00 | (argb & 0xFF) << 16 | argb >> 16 & 0xFF;
    }
}
