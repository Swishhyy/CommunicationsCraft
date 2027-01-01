package io.github.swishhyy.communicationscraft.item;

import java.util.List;
import io.github.swishhyy.communicationscraft.ModContent;
import io.github.swishhyy.communicationscraft.radio.RadioServer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/** Hears its channel anywhere in the inventory. Sends while it is held and switched to talk. */
public final class WalkieTalkieItem extends Item {
    public static final int CHANNELS = 16;

    public WalkieTalkieItem(Properties properties) {
        super(properties);
    }

    public static int channel(ItemStack stack) {
        return stack.getOrDefault(ModContent.CHANNEL.get(), 1);
    }

    /** Walkie-talkies hear each other if this is the same: the channel, and the channel key if one was set. */
    public static String line(ItemStack stack) {
        return channel(stack) + "/" + CodeItem.code(stack);
    }

    public static boolean isTransmitting(ItemStack stack) {
        return stack.getOrDefault(ModContent.TRANSMITTING.get(), false);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!level.isClientSide) {
            ItemStack key = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
            if (key.is(ModContent.CHANNEL_KEY)) {
                boolean encrypt = !CodeItem.code(stack).equals(CodeItem.code(key));
                stack.set(ModContent.CODE.get(), encrypt ? CodeItem.code(key) : "");
                player.displayClientMessage(Component.translatable("communicationscraft.walkie." + (encrypt ? "encrypted" : "open")), true);
            } else if (player.isSecondaryUseActive()) {
                stack.set(ModContent.CHANNEL.get(), channel(stack) % CHANNELS + 1);
                player.displayClientMessage(Component.translatable("communicationscraft.walkie.channel", channel(stack)), true);
            } else if (!RadioServer.hasVoice()) {
                player.displayClientMessage(Component.translatable("communicationscraft.needs_voicechat"), true);
            } else {
                boolean talk = !isTransmitting(stack);
                stack.set(ModContent.TRANSMITTING.get(), talk);
                player.displayClientMessage(Component.translatable(
                        "communicationscraft.walkie." + (talk ? "talk" : "listen"), channel(stack)), true);
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("communicationscraft.walkie.channel", channel(stack)).withStyle(ChatFormatting.GRAY));
        if (!CodeItem.code(stack).isEmpty()) {
            tooltip.add(Component.translatable("communicationscraft.walkie.encrypted").withStyle(ChatFormatting.GREEN));
        }
        tooltip.add(Component.translatable("communicationscraft.walkie.help").withStyle(ChatFormatting.DARK_GRAY));
    }
}
