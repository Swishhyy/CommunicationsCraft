package io.github.swishhyy.communicationscraft.client;

import java.util.List;
import java.util.Optional;
import io.github.swishhyy.communicationscraft.block.RadioReceiverBlockEntity;
import io.github.swishhyy.communicationscraft.network.ConfigureReceiver;
import io.github.swishhyy.communicationscraft.network.ReceiverState;
import io.github.swishhyy.communicationscraft.radio.Frequency;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

final class ReceiverScreen extends RadioScreen {
    private final RadioReceiverBlockEntity receiver;
    private IntSlider volume;
    private boolean on;

    ReceiverScreen(RadioReceiverBlockEntity receiver) {
        super(receiver.getBlockState().getBlock().getName(), receiver.getBlockPos(), 124);
        this.receiver = receiver;
        this.on = receiver.isOn();
    }

    @Override
    protected void init() {
        super.init();
        addTuningRow(top + 25, receiver.frequency());
        volume = addRenderableWidget(new IntSlider(left + 10, top + 49, 98, 0, 100,
                volume == null ? receiver.volume() : volume.get(),
                v -> Component.translatable("communicationscraft.screen.volume", v)));
        addRenderableWidget(Button.builder(Component.literal(Frequency.isAm(frequency.get()) ? "AM" : "FM"), b -> switchBand())
                .bounds(left + 111, top + 49, 30, 20).build());
        addRenderableWidget(CycleButton.onOffBuilder(on).create(left + 144, top + 49, WIDTH - 154, 20,
                Component.translatable("communicationscraft.screen.power"), (button, value) -> on = value));
    }

    @Override
    Object settings() {
        return List.of(frequency.get(), volume.get(), on);
    }

    @Override
    void send() {
        PacketDistributor.sendToServer(new ConfigureReceiver(pos, frequency.get(), volume.get(), on));
    }

    @Override
    boolean stillThere() {
        return !receiver.isRemoved();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        Optional<ReceiverState> state = ClientRadio.state(pos).filter(s -> !s.station().isEmpty());
        Component none = Component.translatable("communicationscraft.screen.no_station");
        row(graphics, top + 78, "station", state.<Component>map(s -> Component.literal(s.station())).orElse(none),
                state.isPresent() ? GOOD : LABEL);
        row(graphics, top + 91, "playing", state.map(this::playing).orElse(CommonComponents.EMPTY), TEXT);
        row(graphics, top + 104, "signal", CommonComponents.EMPTY, TEXT);
        bar(graphics, top + 104, state.map(ReceiverState::signal).orElse(0F), GOOD);
    }

    private Component playing(ReceiverState state) {
        if (state.live()) return Component.translatable("communicationscraft.screen.live");
        return state.slot().<Component>map(s -> Component.literal(fit(s.track().title(), WIDTH - 88)))
                .orElseGet(() -> Component.translatable("communicationscraft.screen.no_music"));
    }
}
