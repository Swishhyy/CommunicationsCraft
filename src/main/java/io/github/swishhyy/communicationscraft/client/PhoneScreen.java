package io.github.swishhyy.communicationscraft.client;

import java.util.List;
import java.util.Locale;
import io.github.swishhyy.communicationscraft.ModContent;
import io.github.swishhyy.communicationscraft.network.PhoneAction.Action;
import io.github.swishhyy.communicationscraft.network.PhoneAction;
import io.github.swishhyy.communicationscraft.network.PhoneState;
import io.github.swishhyy.communicationscraft.radio.Phones;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/** Dial pad and voicemail. */
public final class PhoneScreen extends PanelScreen {
    private static final int WIDTH = 220;
    private static final int ROWS = 5;
    private static final PhoneState UNKNOWN = new PhoneState("", Phones.State.IDLE, "", false, List.of());

    private static PhoneState state = UNKNOWN;

    private EditBox number;

    PhoneScreen() {
        super(ModContent.PHONE.get().getDescription(), WIDTH, 196);
        send(Action.OPEN, "");
    }

    public static void onState(PhoneState next) {
        state = next;
        if (Minecraft.getInstance().screen instanceof PhoneScreen screen) screen.rebuildWidgets();
    }

    static void reset() {
        state = UNKNOWN;
    }

    static PhoneState state() {
        return state;
    }

    private static void send(Action action, String argument) {
        PacketDistributor.sendToServer(new PhoneAction(action, argument));
    }

    @Override
    protected void init() {
        super.init();
        Component hint = Component.translatable("communicationscraft.phone.number_hint");
        String dialed = number == null ? "" : number.getValue();
        number = new EditBox(font, left + 11, top + 50, 118, 18, hint);
        number.setMaxLength(16);
        number.setHint(hint);
        number.setFilter(text -> text.chars().allMatch(Character::isDigit));
        number.setValue(dialed);
        addRenderableWidget(number);
        switch (state.state()) {
            case IDLE -> button("call", left + 136, 74, () -> send(Action.CALL, number.getValue()));
            case RINGING -> {
                button("answer", left + 136, 36, () -> send(Action.ANSWER, ""));
                button("decline", left + 174, 36, () -> send(Action.HANG_UP, ""));
            }
            default -> button("hang_up", left + 136, 74, () -> send(Action.HANG_UP, ""));
        }
        for (int i = 0; i < Math.min(ROWS, state.inbox().size()); i++) {
            Phones.Message message = state.inbox().get(i);
            int y = top + 92 + i * 20;
            addRenderableWidget(Button.builder(Component.translatable("communicationscraft.phone.play"),
                    b -> ClientRadio.playInEar(message.track())).bounds(left + 126, y, 40, 18).build());
            addRenderableWidget(Button.builder(Component.translatable("communicationscraft.phone.delete"),
                    b -> send(Action.DELETE, message.track().hash())).bounds(left + 170, y, 40, 18).build());
        }
    }

    private void button(String key, int x, int width, Runnable action) {
        addRenderableWidget(Button.builder(Component.translatable("communicationscraft.phone." + key), b -> action.run())
                .bounds(x, top + 49, width, 20).build());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawString(font, Component.translatable("communicationscraft.phone.number", state.number()), left + 10, top + 24, TEXT);
        graphics.drawString(font, Component.translatable("communicationscraft.phone.state."
                + (state.signal() ? state.state().name().toLowerCase(Locale.ROOT) : "no_signal"), state.other()),
                left + 10, top + 36, state.signal() ? GOOD : BAD);
        graphics.drawString(font, Component.translatable("communicationscraft.phone.voicemail", state.inbox().size()), left + 10, top + 78, LABEL);
        for (int i = 0; i < Math.min(ROWS, state.inbox().size()); i++) {
            Phones.Message message = state.inbox().get(i);
            graphics.drawString(font, message.from() + " (" + Math.ceilDiv(message.track().durationMs(), 1000L) + " s)",
                    left + 10, top + 97 + i * 20, TEXT);
        }
    }
}
