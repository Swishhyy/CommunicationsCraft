package io.github.swishhyy.communicationscraft.item;

import java.util.List;
import io.github.swishhyy.communicationscraft.ModContent;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/** An item that only opens a screen: GPS, handheld radar and phone. */
public final class ScreenItem extends Item {
    private final Runnable open;

    /** @param open runs on the client */
    public ScreenItem(Properties properties, Runnable open) {
        super(properties);
        this.open = open;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (level.isClientSide) open.run();
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        String number = stack.get(ModContent.NUMBER.get());
        if (number != null) tooltip.add(Component.translatable("communicationscraft.phone.number", number).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable(getDescriptionId() + ".help").withStyle(ChatFormatting.DARK_GRAY));
    }
}
