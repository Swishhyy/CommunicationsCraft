package io.github.swishhyy.communicationscraft.item;

import java.util.List;
import io.github.swishhyy.communicationscraft.radio.Frequency;
import io.github.swishhyy.communicationscraft.radio.TowerNetwork;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;

/** An item that does one thing on the server when used: signal finder, tracker and vehicle radio. */
public final class GadgetItem extends Item {
    public interface Action {
        /** @param pos the clicked block, or null. @return whether anything happened */
        boolean use(ServerPlayer player, BlockPos pos, ItemStack stack);
    }

    private static final int COOLDOWN = 10;
    private static final int MAX_LINES = 8;
    private static final List<String> DIRECTIONS =
            List.of("south", "south_west", "west", "north_west", "north", "north_east", "east", "south_east");

    private final Action action;

    public GadgetItem(Properties properties, Action action) {
        super(properties);
        this.action = action;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (context.getPlayer() instanceof ServerPlayer player && action.use(player, context.getClickedPos(), context.getItemInHand())) {
            return InteractionResult.SUCCESS;
        }
        return InteractionResult.PASS;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer user) {
            player.getCooldowns().addCooldown(this, COOLDOWN);
            action.use(user, null, stack);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    /** Lists the stations that can be received here, with where they come from. */
    public static boolean findSignals(ServerPlayer player, BlockPos pos, ItemStack stack) {
        if (pos != null) return false;
        List<TowerNetwork.Reception> heard = TowerNetwork.get(player.serverLevel()).heard(player.blockPosition());
        player.sendSystemMessage(Component.translatable("communicationscraft.finder." + (heard.isEmpty() ? "nothing" : "found"), heard.size())
                .withStyle(ChatFormatting.GOLD));
        heard.stream().limit(MAX_LINES).forEach(reception -> player.sendSystemMessage(Component.translatable("communicationscraft.finder.line",
                Frequency.format(reception.station().frequency()), reception.station().name(), Math.round(reception.signal() * 100),
                Component.translatable("communicationscraft.direction." + direction(player.blockPosition(), reception.station().pos())))));
        return true;
    }

    static String direction(BlockPos from, BlockPos to) {
        // Like the game's yaw: 0 is south and 90 is west.
        double yaw = Math.toDegrees(Math.atan2(from.getX() - to.getX(), to.getZ() - from.getZ()));
        return DIRECTIONS.get(Math.floorMod(Math.round((float) yaw / 45), 8));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable(getDescriptionId() + ".help").withStyle(ChatFormatting.DARK_GRAY));
    }
}
