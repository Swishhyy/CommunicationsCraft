package io.github.swishhyy.communicationscraft.client;

import java.util.List;
import io.github.swishhyy.communicationscraft.block.TowerBaseBlockEntity;
import io.github.swishhyy.communicationscraft.block.TowerBaseBlockEntity.Status;
import io.github.swishhyy.communicationscraft.network.ConfigureTower;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

final class TowerScreen extends RadioScreen {
    private final TowerBaseBlockEntity base;
    private EditBox name;

    TowerScreen(TowerBaseBlockEntity base) {
        super(base.getBlockState().getBlock().getName(), base.getBlockPos(), 172);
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
    }

    @Override
    Object settings() {
        return List.of(name.getValue(), frequency.get());
    }

    @Override
    void send() {
        PacketDistributor.sendToServer(new ConfigureTower(pos, name.getValue(), frequency.get()));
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
        int y = top + 76;
        row(graphics, y, "status", status.text(base.brokenY()), color);
        row(graphics, y + 13, "height", Component.translatable("communicationscraft.screen.blocks", base.height()), TEXT);
        row(graphics, y + 26, "range", Component.translatable("communicationscraft.screen.blocks", base.range()), TEXT);
        row(graphics, y + 39, "modules", base.hasAntenna()
                ? Component.translatable("block.communicationscraft.fm_antenna")
                : Component.translatable("communicationscraft.screen.none"), TEXT);
        row(graphics, y + 52, "kept_loaded", base.keptLoaded() ? CommonComponents.GUI_YES : CommonComponents.GUI_NO, TEXT);
        row(graphics, y + 65, "power", CommonComponents.EMPTY, TEXT);
        bar(graphics, y + 65, (float) base.displayEnergy() / Math.max(1, base.capacity()), 0xFFD9483B);
        graphics.drawString(font, base.displayEnergy() + " / " + base.capacity() + " FE", left + 80, y + 77, LABEL);
    }
}
