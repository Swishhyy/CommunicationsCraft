package io.github.swishhyy.communicationscraft.item;

import java.util.List;
import io.github.swishhyy.communicationscraft.ModContent;
import io.github.swishhyy.communicationscraft.client.ClientHooks;
import io.github.swishhyy.communicationscraft.radio.TowerModule;
import io.github.swishhyy.communicationscraft.radio.TowerNetwork;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/** A handheld remote or a pager. Both work with every block that has the same code. */
public final class CodeItem extends Item {
    public CodeItem(Properties properties) {
        super(properties);
    }

    public static String code(ItemStack stack) {
        return stack.getOrDefault(ModContent.CODE.get(), "");
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (player.isSecondaryUseActive() || code(stack).isEmpty() || !stack.is(ModContent.REMOTE)) {
            if (level.isClientSide) ClientHooks.openCodeScreen(hand);
        } else if (player instanceof ServerPlayer user) {
            user.displayClientMessage(press(user.serverLevel(), user.blockPosition(), code(stack)), true);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    public static Component press(ServerLevel level, BlockPos at, String code) {
        TowerNetwork network = TowerNetwork.get(level);
        if (network.covering(TowerModule.REMOTE, at).isEmpty()) return Component.translatable("communicationscraft.remote.no_signal");
        return network.toggleRemote(code)
                .map(on -> Component.translatable("communicationscraft.remote." + (on ? "on" : "off"), code))
                .orElseGet(() -> Component.translatable("communicationscraft.remote.full"));
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        String code = code(stack);
        tooltip.add((code.isEmpty() ? Component.translatable("communicationscraft.code.none")
                : Component.translatable("communicationscraft.code.set", code)).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable(getDescriptionId() + ".help").withStyle(ChatFormatting.DARK_GRAY));
    }
}
