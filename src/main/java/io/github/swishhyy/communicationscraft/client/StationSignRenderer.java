package io.github.swishhyy.communicationscraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import io.github.swishhyy.communicationscraft.block.StationSignBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Writes the station name on a sign. */
final class StationSignRenderer implements BlockEntityRenderer<StationSignBlockEntity> {
    private static final float WIDTH = 0.84F;
    private static final float MAX_SCALE = 0.025F;
    private static final int OFF = 0xFF6B7078;

    @Override
    public void render(StationSignBlockEntity sign, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (sign.text().isEmpty()) return;
        Font font = Minecraft.getInstance().font;
        boolean lit = sign.getBlockState().getValue(BlockStateProperties.LIT);
        float scale = Math.min(MAX_SCALE, WIDTH / font.width(sign.text()));
        pose.pushPose();
        pose.translate(0.5F, 0.5F, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(-sign.getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING).toYRot()));
        // The front of the sign is a quarter block behind the middle.
        pose.translate(0, 0, -0.245F);
        pose.scale(scale, -scale, scale);
        font.drawInBatch(sign.text(), -font.width(sign.text()) / 2F, -font.lineHeight / 2F, lit ? PanelScreen.WARN : OFF, false,
                pose.last().pose(), buffers, Font.DisplayMode.NORMAL, 0, lit ? LightTexture.FULL_BRIGHT : light);
        pose.popPose();
    }
}
