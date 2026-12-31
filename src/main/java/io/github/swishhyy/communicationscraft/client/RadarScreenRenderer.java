package io.github.swishhyy.communicationscraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.List;
import java.util.Optional;
import io.github.swishhyy.communicationscraft.block.RadarScreenBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.AABB;

/** Draws the picture of a whole screen from its bottom left panel. */
final class RadarScreenRenderer implements BlockEntityRenderer<RadarScreenBlockEntity> {
    private static final float MARGIN = 0.0625F;
    private static final int MIN_LINES = 8;
    private static final int LINE = 11;

    @Override
    public void render(RadarScreenBlockEntity screen, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (!screen.isController() || !screen.isOn()) return;
        ClientMaps.Picture picture = ClientMaps.find(Optional.of(screen.getBlockPos())).orElse(null);
        if (picture == null) return;
        pose.pushPose();
        // From here on, x goes right and y up for someone who looks at the screen, and z towards them.
        pose.translate(0.5F, 0.5F, 0.5F);
        pose.mulPose(Axis.YP.rotationDegrees(-screen.facing().toYRot()));
        pose.translate(-0.5F, -0.5F, 0.502F);
        float size = Math.min(screen.width(), screen.height()) - 2 * MARGIN;
        float x = (screen.width() - size) / 2;
        float y = (screen.height() - size) / 2;
        if (picture.view.colors().length > 0) {
            VertexConsumer buffer = buffers.getBuffer(RenderType.text(picture.id));
            vertex(buffer, pose, x, y, 0, 1);
            vertex(buffer, pose, x + size, y, 1, 1);
            vertex(buffer, pose, x + size, y + size, 1, 0);
            vertex(buffer, pose, x, y + size, 0, 0);
        }
        drawLines(picture.view.lines(), pose, buffers, screen.width() - 2 * MARGIN, screen.height() - 2 * MARGIN);
        pose.popPose();
    }

    private static void drawLines(List<Component> lines, PoseStack pose, MultiBufferSource buffers, float width, float height) {
        if (lines.isEmpty()) return;
        Font font = Minecraft.getInstance().font;
        // Long names make all of the text smaller instead of running off the screen.
        int widest = lines.stream().mapToInt(font::width).max().orElse(0);
        float scale = Math.min(width / (widest + 6), height / (Math.max(MIN_LINES, lines.size()) * LINE + 6));
        pose.translate(MARGIN + 3 * scale, MARGIN + height - 3 * scale, 0.002F);
        pose.scale(scale, -scale, scale);
        for (int i = 0; i < lines.size(); i++) {
            font.drawInBatch(lines.get(i), 0, i * LINE, i == 0 ? PanelScreen.WARN : PanelScreen.GOOD, false,
                    pose.last().pose(), buffers, Font.DisplayMode.NORMAL, 0, LightTexture.FULL_BRIGHT);
        }
    }

    private static void vertex(VertexConsumer buffer, PoseStack pose, float x, float y, float u, float v) {
        buffer.addVertex(pose.last(), x, y, 0).setColor(-1).setUv(u, v).setLight(LightTexture.FULL_BRIGHT);
    }

    @Override
    public AABB getRenderBoundingBox(RadarScreenBlockEntity screen) {
        BlockPos far = screen.getBlockPos().relative(screen.right(), screen.width() - 1).above(screen.height() - 1);
        return new AABB(screen.getBlockPos()).minmax(new AABB(far));
    }
}
