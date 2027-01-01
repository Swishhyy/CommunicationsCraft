package io.github.swishhyy.communicationscraft.client;

import java.util.List;
import java.util.stream.Collectors;
import io.github.swishhyy.communicationscraft.block.TowerBaseBlockEntity.Status;
import io.github.swishhyy.communicationscraft.block.TowerBaseBlockEntity;
import io.github.swishhyy.communicationscraft.network.ConfigureTower;
import io.github.swishhyy.communicationscraft.radio.TowerNetwork;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

final class TowerScreen extends RadioScreen {
    private final TowerBaseBlockEntity base;
    private EditBox name;
    private IntSlider adEvery;
    private boolean locked;

    TowerScreen(TowerBaseBlockEntity base) {
        super(base.getBlockState().getBlock().getName(), base.getBlockPos(), 222);
        this.base = base;
        locked = base.isLocked();
    }

    @Override
    protected void init() {
        super.init();
        String current = name == null ? base.name() : name.getValue();
        Component hint = Component.translatable("communicationscraft.screen.name_hint");
        name = new EditBox(font, left + 11, top + 25, WIDTH - 76, 18, hint);
        name.setMaxLength(TowerBaseBlockEntity.MAX_NAME);
        name.setHint(hint);
        name.setValue(current);
        addRenderableWidget(name);
        Button lock = addRenderableWidget(Button.builder(lockText(), b -> {
            locked = !locked;
            b.setMessage(lockText());
        }).bounds(left + WIDTH - 60, top + 24, 50, 20).build());
        lock.setTooltip(Tooltip.create(Component.translatable("communicationscraft.screen.lock_help")));
        addTuningRow(top + 48, base.frequency());
        adEvery = addRenderableWidget(new IntSlider(left + 10, top + 71, WIDTH - 20, 0, TowerBaseBlockEntity.MAX_AD_EVERY,
                adEvery == null ? base.adEvery() : adEvery.get(), every -> every == 0
                ? Component.translatable("communicationscraft.screen.ads_off", base.tapes().size())
                : Component.translatable("communicationscraft.screen.ads", base.tapes().size(), every)));
        if (base.mayEdit(minecraft.player)) return;
        name.setEditable(false);
        children().forEach(child -> ((AbstractWidget) child).active = false);
    }

    private Component lockText() {
        return Component.translatable("communicationscraft.screen." + (locked ? "locked" : "open"));
    }

    @Override
    Object settings() {
        return List.of(name.getValue(), frequency.get(), adEvery.get(), locked);
    }

    @Override
    void send() {
        PacketDistributor.sendToServer(new ConfigureTower(pos, name.getValue(), frequency.get(), adEvery.get(), locked));
    }

    @Override
    boolean stillThere() {
        return !base.isRemoved();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        Status status = base.status();
        int color = status == Status.ON_AIR ? GOOD : status == Status.BOOTING ? WARN : BAD;
        int y = top + 99;
        row(graphics, y, "status", status.text(base.brokenY()), color);
        row(graphics, y + 13, "height", Component.translatable("communicationscraft.screen.blocks", base.height()), TEXT);
        Component range = Component.translatable("communicationscraft.screen.blocks", base.range());
        row(graphics, y + 26, "range", base.beam().<Component>map(beam -> Component.translatable("communicationscraft.screen.beam", base.range(),
                base.range() * TowerNetwork.Station.BEAM_FACTOR,
                Component.translatable("communicationscraft.direction." + beam.getSerializedName()))).orElse(range), TEXT);
        row(graphics, y + 39, "antenna", base.hasAntenna()
                ? Component.translatable("block.communicationscraft." + (base.isAm() ? "am" : "fm") + "_antenna")
                : Component.translatable("communicationscraft.screen.none"), TEXT);
        String modules = base.modules().keySet().stream().map(module -> Component.translatable(
                "communicationscraft.module.short." + module.id()).getString()).collect(Collectors.joining(", "));
        row(graphics, y + 52, "modules", modules.isEmpty() ? Component.translatable("communicationscraft.screen.none")
                : Component.literal(fit(modules, WIDTH - 88)), TEXT);
        row(graphics, y + 65, "kept_loaded", base.keptLoaded() ? CommonComponents.GUI_YES : CommonComponents.GUI_NO, TEXT);
        row(graphics, y + 78, "listeners", Component.literal(String.valueOf(base.listeners())), TEXT);
        row(graphics, y + 91, "power", CommonComponents.EMPTY, TEXT);
        bar(graphics, y + 91, (float) base.displayEnergy() / Math.max(1, base.capacity()), 0xFFD9483B);
        graphics.drawString(font, base.displayEnergy() + " / " + base.capacity() + " FE", left + 80, y + 103, LABEL);
        // Last, so nothing draws over it. The row cuts off a long list.
        if (!modules.isEmpty() && mouseX >= left && mouseX < left + WIDTH && mouseY >= y + 51 && mouseY < y + 64) {
            graphics.renderTooltip(font, font.split(Component.literal(modules), WIDTH), mouseX, mouseY);
        }
    }
}
