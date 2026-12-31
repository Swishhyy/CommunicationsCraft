package io.github.swishhyy.communicationscraft.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** A dark panel in the middle of the screen that does not pause the game. */
abstract class PanelScreen extends Screen {
    static final int TEXT = 0xFFE8E8E8;
    static final int LABEL = 0xFF9AA4AD;
    static final int GOOD = 0xFF6FE07A;
    static final int BAD = 0xFFFF6B5E;
    static final int WARN = 0xFFFFC14D;

    final int panelWidth;
    final int panelHeight;
    int left;
    int top;

    PanelScreen(Component title, int panelWidth, int panelHeight) {
        super(title);
        this.panelWidth = panelWidth;
        this.panelHeight = panelHeight;
    }

    @Override
    protected void init() {
        left = (width - panelWidth) / 2;
        top = (height - panelHeight) / 2;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(graphics, mouseX, mouseY, partialTick);
        graphics.fill(left, top, left + panelWidth, top + panelHeight, 0xF01B1F24);
        graphics.fill(left, top, left + panelWidth, top + 18, 0xFF2C343C);
        graphics.renderOutline(left, top, panelWidth, panelHeight, 0xFF56626D);
        graphics.drawString(font, title, left + 8, top + 5, TEXT);
    }

    /** Text cut off with dots where the space ends. */
    String fit(String text, int space) {
        return font.width(text) <= space ? text : font.plainSubstrByWidth(text, space - font.width("…")) + "…";
    }
}
