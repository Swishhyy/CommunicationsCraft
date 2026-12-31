package io.github.swishhyy.communicationscraft.client;

import java.util.Optional;
import io.github.swishhyy.communicationscraft.ModContent;
import io.github.swishhyy.communicationscraft.network.MapRequest;
import io.github.swishhyy.communicationscraft.network.MapView.Blip;
import io.github.swishhyy.communicationscraft.network.MapView;
import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.neoforge.network.PacketDistributor;

/** The screen of a GPS or handheld radar. It asks the server for a new picture as long as it is open. */
final class MapScreen extends PanelScreen {
    private static final int VIEW = 192;
    private static final int RADAR_TICKS = 5;
    private static final int GPS_TICKS = 20;
    private static final int MAX_ZOOM = 16;

    private final boolean radar;
    private int zoom = 1;
    private int ticks;

    MapScreen(boolean radar) {
        super((radar ? ModContent.HANDHELD_RADAR : ModContent.GPS).get().getDescription(), VIEW + 12, VIEW + 42);
        this.radar = radar;
        ClientMaps.forgetHandheld();
    }

    @Override
    public void tick() {
        if (ticks++ % (radar ? RADAR_TICKS : GPS_TICKS) == 0) PacketDistributor.sendToServer(new MapRequest(radar, zoom));
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (radar || scrollY == 0) return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        zoom = Math.clamp(scrollY < 0 ? zoom * 2 : zoom / 2, 1, MAX_ZOOM);
        ticks = 0;
        return true;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        int x = left + 6;
        int y = top + 22;
        graphics.fill(x, y, x + VIEW, y + VIEW, 0xFF0C0E10);
        MapView view = ClientMaps.find(Optional.empty()).map(picture -> picture.view).orElse(null);
        if (view == null) return;
        if (view.colors().length > 0) {
            graphics.blit(ClientMaps.find(Optional.empty()).orElseThrow().id, x, y, VIEW, VIEW, 0, 0, MapView.SIZE, MapView.SIZE,
                    MapView.SIZE, MapView.SIZE);
            for (Blip blip : view.blips()) {
                int bx = ClientMaps.x(view, blip) * VIEW / MapView.SIZE;
                int by = ClientMaps.y(view, blip) * VIEW / MapView.SIZE;
                if (blip.label().isEmpty() || bx < 0 || by < 0 || bx >= VIEW || by >= VIEW) continue;
                int space = Math.max(0, VIEW - bx - 7);
                graphics.drawString(font, fit(blip.label(), space), x + bx + 6, y + Math.min(by - 4, VIEW - 9), ClientMaps.color(blip.kind()));
            }
        }
        for (int i = 0; i < view.lines().size(); i++) {
            graphics.drawString(font, view.lines().get(i), x + 1, y + VIEW + 5 + i * 10, TEXT);
        }
    }

    @Override
    public void removed() {
        ClientMaps.forgetHandheld();
    }
}
