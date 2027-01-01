package io.github.swishhyy.communicationscraft.client;

import java.util.Optional;
import io.github.swishhyy.communicationscraft.block.CodedBlockEntity;
import io.github.swishhyy.communicationscraft.network.ConfigureCode;
import io.github.swishhyy.communicationscraft.network.Sos;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/** Edits the code of a machine or handheld, and the message of an alert sensor. */
final class CodeScreen extends PanelScreen {
    private final Optional<BlockPos> pos;
    private final boolean offHand;
    private final Optional<String> message;
    private final String code;
    private final boolean sos;
    private EditBox codeBox;
    private EditBox messageBox;

    /** @param message empty if there is no message to edit
     *  @param sos whether to offer a button that calls for help */
    CodeScreen(Component title, Optional<BlockPos> pos, boolean offHand, String code, Optional<String> message, boolean sos) {
        super(title, 200, message.isPresent() ? 116 : sos ? 104 : 78);
        this.sos = sos;
        this.pos = pos;
        this.offHand = offHand;
        this.code = code;
        this.message = message;
    }

    @Override
    protected void init() {
        super.init();
        codeBox = box(codeBox, top + 36, "code", CodedBlockEntity.MAX_CODE, code);
        message.ifPresent(text -> messageBox = box(messageBox, top + 74, "message", CodedBlockEntity.MAX_MESSAGE, text));
        setInitialFocus(codeBox);
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
                .bounds(left + 140, top + 35, 50, 20).build());
        if (!sos) return;
        addRenderableWidget(Button.builder(Component.translatable("communicationscraft.screen.sos"), b -> {
            onClose();
            PacketDistributor.sendToServer(new Sos(offHand));
        }).bounds(left + 10, top + 76, 180, 20).build());
    }

    private EditBox box(EditBox old, int y, String key, int max, String value) {
        EditBox box = new EditBox(font, left + 11, y, key.equals("code") ? 122 : 178, 18,
                Component.translatable("communicationscraft.screen." + key));
        box.setMaxLength(max);
        box.setValue(old == null ? value : old.getValue());
        return addRenderableWidget(box);
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    @Override
    public void onClose() {
        String newMessage = messageBox == null ? "" : messageBox.getValue();
        if (!codeBox.getValue().equals(code) || !newMessage.equals(message.orElse(""))) {
            PacketDistributor.sendToServer(new ConfigureCode(pos, offHand, codeBox.getValue(), newMessage));
        }
        super.onClose();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawString(font, Component.translatable("communicationscraft.screen.code"), left + 10, top + 24, LABEL);
        if (messageBox != null) {
            graphics.drawString(font, Component.translatable("communicationscraft.screen.message"), left + 10, top + 62, LABEL);
        } else {
            graphics.drawString(font, Component.translatable("communicationscraft.screen.code_help"), left + 10, top + 62, LABEL);
        }
    }
}
