package com.example.chargeloader.menu;

import javax.annotation.Nullable;

import com.example.chargeloader.ChargeLoaderMod;
import com.example.chargeloader.block.ChargeLoaderBlockEntity;
import com.example.chargeloader.block.LoaderInventory;
import com.example.chargeloader.block.LoaderStatus;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.SlotItemHandler;

public class ChargeLoaderMenu extends AbstractContainerMenu {
    public static final int BTN_MINUS_8 = 0;
    public static final int BTN_MINUS_1 = 1;
    public static final int BTN_PLUS_1 = 2;
    public static final int BTN_PLUS_8 = 3;

    private final ContainerLevelAccess access;
    private final ContainerData data;
    @Nullable
    private final ChargeLoaderBlockEntity blockEntity;

    /** Client side. */
    public ChargeLoaderMenu(int id, Inventory playerInv, RegistryFriendlyByteBuf buf) {
        this(id, playerInv, new LoaderInventory(null), new SimpleContainerData(4), ContainerLevelAccess.NULL, null);
        buf.readBlockPos();
    }

    /** Server side. */
    public ChargeLoaderMenu(int id, Inventory playerInv, ChargeLoaderBlockEntity be) {
        this(id, playerInv, be.getInventory(), be.getContainerData(),
                ContainerLevelAccess.create(be.getLevel(), be.getBlockPos()), be);
    }

    private ChargeLoaderMenu(int id, Inventory playerInv, IItemHandler handler, ContainerData data,
                             ContainerLevelAccess access, @Nullable ChargeLoaderBlockEntity be) {
        super(ChargeLoaderMod.CHARGE_LOADER_MENU.get(), id);
        this.access = access;
        this.data = data;
        this.blockEntity = be;

        for (int i = 0; i < LoaderInventory.PROPELLANT_SLOTS; i++)
            addSlot(new SlotItemHandler(handler, i, 8 + 18 * i, 29));
        for (int i = 0; i < LoaderInventory.SHELL_SLOTS; i++)
            addSlot(new SlotItemHandler(handler, LoaderInventory.PROPELLANT_SLOTS + i, 8 + 18 * i, 65));

        for (int r = 0; r < 3; r++)
            for (int c = 0; c < 9; c++)
                addSlot(new Slot(playerInv, 9 + r * 9 + c, 8 + 18 * c, 96 + 18 * r));
        for (int c = 0; c < 9; c++)
            addSlot(new Slot(playerInv, c, 8 + 18 * c, 154));

        addDataSlots(data);
    }

    public int getTarget() {
        return data.get(0);
    }

    public LoaderStatus getStatus() {
        return LoaderStatus.byOrdinal(data.get(1));
    }

    public int getPercent() {
        return data.get(2);
    }

    public int getRpm() {
        return data.get(3);
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (blockEntity == null) return false;
        int delta = switch (id) {
            case BTN_MINUS_8 -> -8;
            case BTN_MINUS_1 -> -1;
            case BTN_PLUS_1 -> 1;
            case BTN_PLUS_8 -> 8;
            default -> 0;
        };
        if (delta == 0) return false;
        blockEntity.setTargetCharges(blockEntity.getTargetCharges() + delta);
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.slots.get(index);
        if (slot == null || !slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        if (index < LoaderInventory.SLOTS) {
            if (!moveItemStackTo(stack, LoaderInventory.SLOTS, this.slots.size(), true)) return ItemStack.EMPTY;
        } else if (!moveItemStackTo(stack, 0, LoaderInventory.SLOTS, false)) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        return copy;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, ChargeLoaderMod.CHARGE_LOADER.get());
    }
}
