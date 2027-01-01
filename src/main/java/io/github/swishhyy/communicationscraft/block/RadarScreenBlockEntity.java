package io.github.swishhyy.communicationscraft.block;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import io.github.swishhyy.communicationscraft.ModContent;
import io.github.swishhyy.communicationscraft.map.MapViews;
import io.github.swishhyy.communicationscraft.network.MapView;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * One panel of a screen. Panels side by side that form a full rectangle work as one screen, run by
 * the panel at the bottom left. It needs a wired tower with a radar module, or for the other modes any tower.
 */
public final class RadarScreenBlockEntity extends DeviceBlockEntity {
    public enum Mode { RADAR, COVERAGE, STATUS }

    private static final int MAX_SIDE = 8;
    private static final int GROUP_TICKS = 10;
    private static final double VIEW_DISTANCE = 32;

    private BlockPos controller = worldPosition;
    private int width = 1;
    private int height = 1;
    private Mode mode = Mode.RADAR;

    public RadarScreenBlockEntity(BlockPos pos, BlockState state) {
        super(ModContent.RADAR_SCREEN_ENTITY.get(), pos, state);
    }

    @Override
    void serverTick() {
        if (!every(GROUP_TICKS)) return;
        regroup();
        if (!isController()) return;
        Optional<TowerBaseBlockEntity> base = panels().stream()
                .flatMap(panel -> CableNetwork.findBase(level, panel).stream()).filter(tower -> tower.onAir() || mode == Mode.STATUS).findFirst();
        for (BlockPos panel : panels()) {
            if (level.getBlockEntity(panel) instanceof RadarScreenBlockEntity screen) screen.setLit(base.isPresent());
        }
        // The map of a whole coverage area changes slowly and costs more to draw.
        if (base.isEmpty() || mode != Mode.RADAR && !every(GROUP_TICKS * 4)) return;
        List<ServerPlayer> viewers = ((ServerLevel) level).players().stream().filter(this::isWatching).toList();
        if (viewers.isEmpty()) return;
        MapView view = MapViews.screen((ServerLevel) level, worldPosition, base.get(), mode);
        viewers.forEach(player -> PacketDistributor.sendToPlayer(player, view));
    }

    /** Near the screen and in front of it. */
    private boolean isWatching(ServerPlayer player) {
        Vec3 offset = player.position().subtract(worldPosition.getCenter());
        return offset.lengthSqr() < VIEW_DISTANCE * VIEW_DISTANCE
                && offset.dot(Vec3.atLowerCornerOf(facing().getNormal())) > 0
                && player.connection.hasChannel(MapView.TYPE);
    }

    /** Works out which panels belong together. Every panel comes to the same answer on its own. */
    private void regroup() {
        Set<BlockPos> found = new HashSet<>(Set.of(worldPosition));
        ArrayDeque<BlockPos> queue = new ArrayDeque<>(found);
        while (!queue.isEmpty() && found.size() <= MAX_SIDE * MAX_SIDE) {
            BlockPos panel = queue.poll();
            for (Direction side : List.of(Direction.UP, Direction.DOWN, right(), right().getOpposite())) {
                BlockPos next = panel.relative(side);
                if (level.getBlockState(next).is(ModContent.RADAR_SCREEN)
                        && level.getBlockState(next).getValue(BlockStateProperties.HORIZONTAL_FACING) == facing()
                        && found.add(next)) queue.add(next);
            }
        }
        int minX = found.stream().mapToInt(this::along).min().orElseThrow();
        int maxX = found.stream().mapToInt(this::along).max().orElseThrow();
        int minY = found.stream().mapToInt(BlockPos::getY).min().orElseThrow();
        int maxY = found.stream().mapToInt(BlockPos::getY).max().orElseThrow();
        int w = maxX - minX + 1;
        int h = maxY - minY + 1;
        boolean rectangle = w <= MAX_SIDE && h <= MAX_SIDE && found.size() == w * h;
        BlockPos corner = rectangle
                ? worldPosition.relative(right(), minX - along(worldPosition)).atY(minY) : worldPosition;
        if (!rectangle) w = h = 1;
        if (corner.equals(controller) && w == width && h == height) return;
        controller = corner;
        width = w;
        height = h;
        sync();
    }

    private int along(BlockPos pos) {
        return pos.getX() * right().getStepX() + pos.getZ() * right().getStepZ();
    }

    /** To the right for someone looking at the screen. */
    public Direction right() {
        return facing().getCounterClockWise();
    }

    public Direction facing() {
        return getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING);
    }

    private List<BlockPos> panels() {
        List<BlockPos> panels = new ArrayList<>();
        for (int x = 0; x < width; x++) {
            for (int y = 0; y < height; y++) panels.add(controller.relative(right(), x).above(y));
        }
        return panels;
    }

    @Override
    void use(Player player) {
        if (level.isClientSide || !(level.getBlockEntity(controller) instanceof RadarScreenBlockEntity screen)) return;
        screen.setMode(Mode.values()[(screen.mode.ordinal() + 1) % Mode.values().length]);
        String key = isLit() ? "radar." + screen.mode.name().toLowerCase(Locale.ROOT) : "radar.not_connected";
        player.displayClientMessage(Component.translatable("communicationscraft." + key), true);
    }

    public void setMode(Mode mode) {
        this.mode = mode;
        sync();
    }

    public boolean isController() {
        return controller.equals(worldPosition);
    }

    public boolean isOn() {
        return isLit();
    }

    public int width() {
        return width;
    }

    public int height() {
        return height;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putLong("controller", controller.asLong());
        tag.putInt("width", width);
        tag.putInt("height", height);
        tag.putInt("mode", mode.ordinal());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        controller = BlockPos.of(tag.getLong("controller"));
        width = Math.clamp(tag.getInt("width"), 1, MAX_SIDE);
        height = Math.clamp(tag.getInt("height"), 1, MAX_SIDE);
        mode = Mode.values()[Math.floorMod(tag.getInt("mode"), Mode.values().length)];
    }
}
