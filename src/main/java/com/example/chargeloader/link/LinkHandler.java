package com.example.chargeloader.link;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import com.example.chargeloader.ChargeLoaderMod;
import com.example.chargeloader.block.ChargeLoaderBlock;
import com.example.chargeloader.block.ChargeLoaderBlockEntity;
import com.simibubi.create.AllItems;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import rbasamoyai.createbigcannons.cannon_control.ControlPitchContraption;

/**
 * Linking: wrench the loader, then wrench a cannon mount.
 * Sneak + wrench on the loader still dismantles it as usual.
 */
@EventBusSubscriber(modid = ChargeLoaderMod.MOD_ID)
public class LinkHandler {
    private record Pending(ResourceKey<Level> dimension, BlockPos pos) {}

    private static final Map<UUID, Pending> PENDING = new HashMap<>();

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        if (!AllItems.WRENCH.isIn(event.getItemStack())) return;

        Player player = event.getEntity();
        Level level = event.getLevel();
        BlockPos pos = event.getPos();

        // 1) Wrench on a loader: remember it.
        if (level.getBlockState(pos).getBlock() instanceof ChargeLoaderBlock) {
            if (player.isShiftKeyDown()) return;
            cancel(event);
            if (!level.isClientSide) {
                PENDING.put(player.getUUID(), new Pending(level.dimension(), pos.immutable()));
                player.displayClientMessage(Component.translatable("message.chargeloader.selected"), true);
            }
            return;
        }

        // 2) Wrench on a cannon mount while a loader is selected: link them.
        if (level.isClientSide) return;
        Pending pending = PENDING.get(player.getUUID());
        if (pending == null) return;
        BlockEntity mount = level.getBlockEntity(pos);
        if (!(mount instanceof ControlPitchContraption)) return; // not a mount: normal wrench behaviour

        cancel(event);
        if (pending.dimension() != level.dimension()
                || !(level.getBlockEntity(pending.pos()) instanceof ChargeLoaderBlockEntity loader)) {
            PENDING.remove(player.getUUID());
            player.displayClientMessage(Component.translatable("message.chargeloader.stale"), true);
            return;
        }
        if (!loader.isWithinRange(pos)) {
            player.displayClientMessage(Component.translatable("message.chargeloader.too_far"), true);
            return;
        }
        loader.setMountPos(pos.immutable());
        PENDING.remove(player.getUUID());
        player.displayClientMessage(
                Component.translatable("message.chargeloader.linked", pos.getX(), pos.getY(), pos.getZ()), true);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        PENDING.remove(event.getEntity().getUUID());
    }

    private static void cancel(PlayerInteractEvent.RightClickBlock event) {
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
    }
}
