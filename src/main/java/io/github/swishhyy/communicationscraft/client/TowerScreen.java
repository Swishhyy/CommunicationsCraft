package io.github.swishhyy.communicationscraft.client;

import java.util.List;
import java.util.stream.Collectors;
import io.github.swishhyy.communicationscraft.block.TowerBaseBlockEntity.Status;
import io.github.swishhyy.communicationscraft.block.TowerBaseBlockEntity;
import io.github.swishhyy.communicationscraft.network.ConfigureTower;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

final class TowerScreen extends RadioScreen {
    private final TowerBaseBlockEntity base;
    private EditBox name;
    private IntSlider adEvery;

    TowerScreen(TowerBaseBlockEntity base) {
        super(base.getBlockState().getBlock().getName(), base.getBlockPos(), 209);
        this.base = base;
    }

    @Override
    protected void init() {
        super.init();
        String current = name == null ? base.name() : name.getValue();
        Component hint = Component.translatable("communicationscraft.screen.name_hint");
        name = new EditBox(font, left + 11, top + 25, WIDTH - 22, 18, hint);
        name.setMaxLength(TowerBaseBlockEntity.MAX_NAME);
        name.setHint(hint);
        name.setValue(current);
        addRenderableWidget(name);
        addTuningRow(top + 48, base.frequency());
        adEvery = addRenderableWidget(new IntSlider(left + 10, top + 71, WIDTH - 20, 0, TowerBaseBlockEntity.MAX_AD_EVERY,
                adEvery == null ? base.adEvery() : adEvery.get(), every -> every == 0
                ? Component.translatable("communicationscraft.screen.ads_off", base.tapes().size())
                : Component.translatable("communicationscraft.screen.ads", base.tapes().size(), every)));
    }

    @Override
    Object settings() {
        return List.of(name.getValue(), frequency.get(), adEvery.get());
    }

    @Override
    void send() {
        PacketDistributor.sendToServer(new ConfigureTower(pos, name.getValue(), frequency.get(), adEvery.get()));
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
        row(graphics, y + 26, "range", Component.translatable("communicationscraft.screen.blocks", base.range()), TEXT);
        row(graphics, y + 39, "antenna", base.hasAntenna()
                ? Component.translatable("block.communicationscraft." + (base.isAm() ? "am" : "fm") + "_antenna")
                : Component.translatable("communicationscraft.screen.none"), TEXT);
        String modules = base.modules().keySet().stream().map(module -> Component.translatable(
                "communicationscraft.module.short." + module.id()).getString()).collect(Collectors.joining(", "));
        row(graphics, y + 52, "modules", modules.isEmpty() ? Component.translatable("communicationscraft.screen.none")
                : Component.literal(fit(modules, WIDTH - 88)), TEXT);
        row(graphics, y + 65, "kept_loaded", base.keptLoaded() ? CommonComponents.GUI_YES : CommonComponents.GUI_NO, TEXT);
        row(graphics, y + 78, "power", CommonComponents.EMPTY, TEXT);
        bar(graphics, y + 78, (float) base.displayEnergy() / Math.max(1, base.capacity()), 0xFFD9483B);
        graphics.drawString(font, base.displayEnergy() + " / " + base.capacity() + " FE", left + 80, y + 90, LABEL);
    }
}
