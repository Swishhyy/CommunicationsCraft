package io.github.swishhyy.communicationscraft.client;

import io.github.swishhyy.communicationscraft.block.CoalGeneratorMenu;
import io.github.swishhyy.communicationscraft.CommunicationsCraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

final class CoalGeneratorScreen extends AbstractContainerScreen<CoalGeneratorMenu> {
    private static final ResourceLocation TEXTURE = CommunicationsCraft.id("textures/gui/coal_generator.png");
    private static final int FLAME = 14;
    private static final int BAR = 48;

    CoalGeneratorScreen(CoalGeneratorMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.blit(TEXTURE, leftPos, topPos, 0, 0, imageWidth, imageHeight);
        int flame = Math.ceilDiv(menu.burnPercent() * FLAME, 100);
        graphics.blit(TEXTURE, leftPos + 81, topPos + 26 + FLAME - flame, imageWidth, FLAME - flame, FLAME, flame);
        int bar = menu.energyPercent() * BAR / 100;
        graphics.fill(leftPos + 145, topPos + 18 + BAR - bar, leftPos + 155, topPos + 18 + BAR, 0xFFD9483B);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        if (isHovering(144, 17, 12, BAR + 2, mouseX, mouseY)) {
            graphics.renderTooltip(font, Component.translatable(
                    "communicationscraft.screen.stored", menu.energyPercent()), mouseX, mouseY);
        }
    }
}
