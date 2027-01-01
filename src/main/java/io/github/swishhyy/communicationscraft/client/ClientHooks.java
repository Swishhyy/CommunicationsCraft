package io.github.swishhyy.communicationscraft.client;

import java.util.Optional;
import io.github.swishhyy.communicationscraft.ModContent;
import io.github.swishhyy.communicationscraft.block.CodedBlockEntity;
import io.github.swishhyy.communicationscraft.block.RadioReceiverBlockEntity;
import io.github.swishhyy.communicationscraft.block.TowerBaseBlockEntity;
import io.github.swishhyy.communicationscraft.item.CodeItem;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

/** Called from blocks and items on the client only. Keep client types out of the signatures. */
public final class ClientHooks {
    private ClientHooks() {}

    public static void openTowerScreen(BlockPos pos) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level.getBlockEntity(pos) instanceof TowerBaseBlockEntity base) {
            minecraft.setScreen(new TowerScreen(base));
        }
    }

    public static void openReceiverScreen(BlockPos pos) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level.getBlockEntity(pos) instanceof RadioReceiverBlockEntity receiver) {
            minecraft.setScreen(new ReceiverScreen(receiver));
        }
    }

    public static void openCodeScreen(BlockPos pos) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level.getBlockEntity(pos) instanceof CodedBlockEntity machine) {
            minecraft.setScreen(new CodeScreen(machine.getBlockState().getBlock().getName(), Optional.of(pos), false,
                    machine.code(), machine.hasMessage() ? Optional.of(machine.message()) : Optional.empty(), false));
        }
    }

    public static void openCodeScreen(InteractionHand hand) {
        Minecraft minecraft = Minecraft.getInstance();
        ItemStack stack = minecraft.player.getItemInHand(hand);
        minecraft.setScreen(new CodeScreen(stack.getHoverName(), Optional.empty(), hand == InteractionHand.OFF_HAND,
                CodeItem.code(stack), Optional.empty(), stack.is(ModContent.PAGER)));
    }

    public static void openMap(boolean radar) {
        Minecraft.getInstance().setScreen(new MapScreen(radar));
    }

    public static void openPhone() {
        Minecraft.getInstance().setScreen(new PhoneScreen());
    }
}
