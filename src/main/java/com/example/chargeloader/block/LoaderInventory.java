package com.example.chargeloader.block;

import javax.annotation.Nullable;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.items.ItemStackHandler;
import rbasamoyai.createbigcannons.munitions.big_cannon.ProjectileBlock;
import rbasamoyai.createbigcannons.munitions.big_cannon.propellant.BigCannonPropellantBlock;

/** 4 propellant slots + 3 shell slots, 16 per slot (so at most 64 propellant in total). */
public class LoaderInventory extends ItemStackHandler {
    public static final int PROPELLANT_SLOTS = 4;
    public static final int SHELL_SLOTS = 3;
    public static final int SLOTS = PROPELLANT_SLOTS + SHELL_SLOTS;
    public static final int SLOT_LIMIT = 16;

    @Nullable
    private final ChargeLoaderBlockEntity owner;

    public LoaderInventory(@Nullable ChargeLoaderBlockEntity owner) {
        super(SLOTS);
        this.owner = owner;
    }

    public static boolean isPropellantSlot(int slot) {
        return slot < PROPELLANT_SLOTS;
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        Block block = Block.byItem(stack.getItem());
        return isPropellantSlot(slot)
                ? block instanceof BigCannonPropellantBlock
                : block instanceof ProjectileBlock<?>;
    }

    @Override
    public int getSlotLimit(int slot) {
        return SLOT_LIMIT;
    }

    @Override
    protected void onContentsChanged(int slot) {
        if (owner != null) owner.onInventoryChanged();
    }
}
