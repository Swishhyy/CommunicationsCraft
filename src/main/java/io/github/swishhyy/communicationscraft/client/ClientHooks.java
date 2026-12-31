package io.github.swishhyy.communicationscraft.client;

import io.github.swishhyy.communicationscraft.block.RadioReceiverBlockEntity;
import io.github.swishhyy.communicationscraft.block.TowerBaseBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

/** Called from blocks on the client only. Keep client types out of the signatures. */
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
}
