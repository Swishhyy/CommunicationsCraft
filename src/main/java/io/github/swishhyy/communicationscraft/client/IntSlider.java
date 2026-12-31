package io.github.swishhyy.communicationscraft.client;

import java.util.function.IntFunction;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

final class IntSlider extends AbstractSliderButton {
    private final int min;
    private final int max;
    private final IntFunction<Component> label;

    IntSlider(int x, int y, int width, int min, int max, int value, IntFunction<Component> label) {
        super(x, y, width, 20, CommonComponents.EMPTY, (double) (value - min) / (max - min));
        this.min = min;
        this.max = max;
        this.label = label;
        updateMessage();
    }

    int get() {
        return min + (int) Math.round(value * (max - min));
    }

    void set(int next) {
        value = (double) (Math.clamp(next, min, max) - min) / (max - min);
        updateMessage();
    }

    @Override
    protected void updateMessage() {
        setMessage(label.apply(get()));
    }

    @Override
    protected void applyValue() {}
}
