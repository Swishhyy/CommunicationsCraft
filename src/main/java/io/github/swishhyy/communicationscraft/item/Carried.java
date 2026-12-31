package io.github.swishhyy.communicationscraft.item;

import java.util.stream.IntStream;
import java.util.stream.Stream;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;

/** Finds gear anywhere in a player's inventory. */
public final class Carried {
    private Carried() {}

    public static Stream<ItemStack> stacks(Player player, ItemLike item) {
        Inventory inventory = player.getInventory();
        return IntStream.range(0, inventory.getContainerSize()).mapToObj(inventory::getItem).filter(stack -> stack.is(item.asItem()));
    }
}
