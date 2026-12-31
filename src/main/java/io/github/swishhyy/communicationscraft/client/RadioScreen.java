package io.github.swishhyy.communicationscraft.client;

import io.github.swishhyy.communicationscraft.radio.Frequency;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/** Panel with a tuning row. Settings are sent once the player stops changing them. */
abstract class RadioScreen extends Screen {
    static final int WIDTH = 220;
    static final int TEXT = 0xFFE8E8E8;
    static final int LABEL = 0xFF9AA4AD;
    static final int GOOD = 0xFF6FE07A;
    static final int BAD = 0xFFFF6B5E;
    static final int WARN = 0xFFFFC14D;
    private static final int SEND_DELAY = 5;

    final BlockPos pos;
    private final int panelHeight;
    int left;
    int top;
    IntSlider frequency;
    private Object sent;
    private Object last;
    private int unchangedTicks;

    RadioScreen(Component title, BlockPos pos, int panelHeight) {
        super(title);
        this.pos = pos;
        this.panelHeight = panelHeight;
    }

    /** The current settings, comparable with equals. */
    abstract Object settings();

    abstract void send();

    abstract boolean stillThere();

    @Override
    protected void init() {
        left = (width - WIDTH) / 2;
        top = (height - panelHeight) / 2;
    }

    void addTuningRow(int y, int current) {
        frequency = addRenderableWidget(new IntSlider(left + 34, y, WIDTH - 68, Frequency.MIN, Frequency.MAX,
                frequency == null ? current : frequency.get(), f -> Component.literal(Frequency.format(f))));
        addRenderableWidget(Button.builder(Component.literal("-"), b -> frequency.set(frequency.get() - 1))
                .bounds(left + 10, y, 20, 20).build());
        addRenderableWidget(Button.builder(Component.literal("+"), b -> frequency.set(frequency.get() + 1))
                .bounds(left + WIDTH - 30, y, 20, 20).build());
    }

    @Override
    public void tick() {
        if (!stillThere()) {
            minecraft.setScreen(null);
            return;
        }
        Object now = settings();
        if (sent == null) sent = now;
        unchangedTicks = now.equals(last) ? unchangedTicks + 1 : 0;
        last = now;
        if (unchangedTicks >= SEND_DELAY) flush();
    }

    private void flush() {
        Object now = settings();
        if (sent == null || now.equals(sent)) return;
        sent = now;
        send();
    }

    @Override
    public void onClose() {
        flush();
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(graphics, mouseX, mouseY, partialTick);
        graphics.fill(left, top, left + WIDTH, top + panelHeight, 0xF01B1F24);
        graphics.fill(left, top, left + WIDTH, top + 18, 0xFF2C343C);
        graphics.renderOutline(left, top, WIDTH, panelHeight, 0xFF56626D);
        graphics.drawString(font, title, left + 8, top + 5, TEXT);
    }

    void row(GuiGraphics graphics, int y, String key, Component value, int color) {
        graphics.drawString(font, Component.translatable("communicationscraft.screen." + key), left + 10, y, LABEL);
        graphics.drawString(font, value, left + 80, y, color);
    }

    void bar(GuiGraphics graphics, int y, float fraction, int color) {
        int x = left + 80;
        int length = WIDTH - 90;
        graphics.fill(x, y, x + length, y + 8, 0xFF0C0E10);
        graphics.fill(x + 1, y + 1, x + 1 + Math.round((length - 2) * Math.clamp(fraction, 0F, 1F)), y + 7, color);
    }
}
