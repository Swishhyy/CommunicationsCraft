package io.github.swishhyy.communicationscraft.item;

import java.util.List;
import io.github.swishhyy.communicationscraft.ModContent;
import io.github.swishhyy.communicationscraft.radio.Track;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** Blank until it was in a tape recorder. A recorded one goes into a tower base and plays between songs. */
public final class TapeItem extends Item {
    public TapeItem(Properties properties) {
        super(properties);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        Track track = stack.get(ModContent.TRACK.get());
        tooltip.add((track == null ? Component.translatable("communicationscraft.tape.blank")
                : Component.literal(track.title() + " (" + Math.ceilDiv(track.durationMs(), 1000L) + " s)")).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("communicationscraft.tape.help").withStyle(ChatFormatting.DARK_GRAY));
    }
}
