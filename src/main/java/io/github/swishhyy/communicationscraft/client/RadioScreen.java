package io.github.swishhyy.communicationscraft.client;

import io.github.swishhyy.communicationscraft.radio.Frequency;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/** Panel with a tuning row. Settings are sent once the player stops changing them. */
abstract class RadioScreen extends PanelScreen {
    static final int WIDTH = 220;
    private static final int SEND_DELAY = 5;

    final BlockPos pos;
    IntSlider frequency;
    private int tuned = -1;
    private Object sent;
    private Object last;
    private int unchangedTicks;

    RadioScreen(Component title, BlockPos pos, int panelHeight) {
        super(title, WIDTH, panelHeight);
        this.pos = pos;
    }

    /** The current settings, comparable with equals. */
    abstract Object settings();

    abstract void send();

    abstract boolean stillThere();

    void addTuningRow(int y, int current) {
        int value = frequency != null ? frequency.get() : tuned >= 0 ? tuned : current;
        boolean am = Frequency.isAm(value);
        frequency = addRenderableWidget(new IntSlider(left + 34, y, WIDTH - 68, Frequency.min(am), Frequency.max(am), value, f -> Component.literal(Frequency.format(f))));
        addRenderableWidget(Button.builder(Component.literal("-"), b -> frequency.set(frequency.get() - 1))
                .bounds(left + 10, y, 20, 20).build());
        addRenderableWidget(Button.builder(Component.literal("+"), b -> frequency.set(frequency.get() + 1))
                .bounds(left + WIDTH - 30, y, 20, 20).build());
    }

    void switchBand() {
        tuned = Frequency.inBand(frequency.get(), !Frequency.isAm(frequency.get()));
        frequency = null;
        rebuildWidgets();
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
