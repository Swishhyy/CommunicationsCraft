package io.github.swishhyy.communicationscraft.block;

import io.github.swishhyy.communicationscraft.ModContent;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.tags.ItemTags;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;

public final class CoalGeneratorMenu extends AbstractContainerMenu {
    private static final int PLAYER_SLOTS = 36;

    private final ContainerData data;
    private final ContainerLevelAccess access;

    /** Client side. */
    public CoalGeneratorMenu(int id, Inventory inventory) {
        this(id, inventory, new ItemStackHandler(1), new SimpleContainerData(2), ContainerLevelAccess.NULL);
    }

    CoalGeneratorMenu(int id, Inventory inventory, IItemHandler fuel, ContainerData data, ContainerLevelAccess access) {
        super(ModContent.COAL_GENERATOR_MENU.get(), id);
        this.data = data;
        this.access = access;
        addSlot(new SlotItemHandler(fuel, 0, 80, 44) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.is(ItemTags.COALS);
            }
        });
        for (int row = 0; row < 3; row++) {
            for (int column = 0; column < 9; column++) {
                addSlot(new Slot(inventory, 9 + row * 9 + column, 8 + column * 18, 84 + row * 18));
            }
        }
        for (int column = 0; column < 9; column++) addSlot(new Slot(inventory, column, 8 + column * 18, 142));
        addDataSlots(data);
    }

    public int burnPercent() {
        return data.get(0);
    }

    public int energyPercent() {
        return data.get(1);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack before = stack.copy();
        boolean moved = index == 0 ? moveItemStackTo(stack, 1, 1 + PLAYER_SLOTS, true) : moveItemStackTo(stack, 0, 1, false);
        if (!moved) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        return before;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, ModContent.COAL_GENERATOR.get());
    }
}
