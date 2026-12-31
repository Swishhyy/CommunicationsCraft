package io.github.swishhyy.communicationscraft.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import io.github.swishhyy.communicationscraft.block.TowerBaseBlockEntity;
import io.github.swishhyy.communicationscraft.radio.BootSequence;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.world.phys.AABB;

/** Draws every lamp of a tower from its base, so masts stay plain blocks. */
final class TowerRenderer implements BlockEntityRenderer<TowerBaseBlockEntity> {
    private static final int LAMP = 0xFFFFC14D;
    private static final int ANTENNA = 0xFF6FE07A;
    private static final int BEACON = 0xFFFF3B30;
    private static final int BEACON_DIM = 0xFF6E1712;
    private static final int BLINK_TICKS = 20;

    @Override
    public void render(TowerBaseBlockEntity base, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (base.getLevel() == null) return;
        long time = base.getLevel().getGameTime();
        long elapsed = Math.max(0, time - base.phaseStart());
        int height = base.height();
        int lit = BootSequence.litMasts(base.phase(), elapsed, height);
        boolean antennaLit = base.hasAntenna() && BootSequence.antennaLit(base.phase(), elapsed, height);
        if (lit == 0 && !antennaLit) return;

        VertexConsumer buffer = buffers.getBuffer(RenderType.debugQuads());
        for (int i = 1; i <= lit; i++) box(buffer, pose.last(), 0.42F, i + 0.35F, 0.58F, i + 0.65F, LAMP);
        if (antennaLit) box(buffer, pose.last(), 0.40F, height + 1.02F, 0.60F, height + 1.14F, ANTENNA);
        if (base.hasAntenna() && BootSequence.beaconLit(base.phase(), elapsed, height)) {
            int color = time % (2 * BLINK_TICKS) < BLINK_TICKS ? BEACON : BEACON_DIM;
            box(buffer, pose.last(), 0.42F, height + 1.94F, 0.58F, height + 2.10F, color);
        }
    }

    /** A box centred on the mast, from min to max in both x and z. */
    private static void box(VertexConsumer buffer, PoseStack.Pose pose, float min, float y0, float max, float y1, int color) {
        quad(buffer, pose, color, min, y0, min, min, y1, min, max, y1, min, max, y0, min);
        quad(buffer, pose, color, max, y0, max, max, y1, max, min, y1, max, min, y0, max);
        quad(buffer, pose, color, min, y0, max, min, y1, max, min, y1, min, min, y0, min);
        quad(buffer, pose, color, max, y0, min, max, y1, min, max, y1, max, max, y0, max);
        quad(buffer, pose, color, min, y1, min, min, y1, max, max, y1, max, max, y1, min);
        quad(buffer, pose, color, min, y0, max, min, y0, min, max, y0, min, max, y0, max);
    }

    private static void quad(VertexConsumer buffer, PoseStack.Pose pose, int color, float... p) {
        for (int i = 0; i < p.length; i += 3) buffer.addVertex(pose, p[i], p[i + 1], p[i + 2]).setColor(color);
    }

    @Override
    public boolean shouldRenderOffScreen(TowerBaseBlockEntity base) {
        return true;
    }

    @Override
    public int getViewDistance() {
        return 256;
    }

    @Override
    public AABB getRenderBoundingBox(TowerBaseBlockEntity base) {
        return new AABB(base.getBlockPos()).expandTowards(0, base.height() + 2, 0);
    }
}
