package com.example.chargeloader.block;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import javax.annotation.Nullable;

import com.example.chargeloader.ChargeLoaderMod;
import com.example.chargeloader.compat.CannonAccess;
import com.example.chargeloader.menu.ChargeLoaderMenu;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.Containers;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;
import net.minecraft.world.phys.Vec3;
import rbasamoyai.createbigcannons.cannon_control.ControlPitchContraption;
import rbasamoyai.createbigcannons.cannon_control.contraption.MountedBigCannonContraption;
import rbasamoyai.createbigcannons.cannon_control.contraption.PitchOrientedContraptionEntity;
import rbasamoyai.createbigcannons.cannons.big_cannons.BigCannonBlock;
import rbasamoyai.createbigcannons.cannons.big_cannons.IBigCannonBlockEntity;
import rbasamoyai.createbigcannons.munitions.big_cannon.BigCannonMunitionBlock;
import rbasamoyai.createbigcannons.munitions.big_cannon.ProjectileBlock;
import rbasamoyai.createbigcannons.munitions.big_cannon.propellant.BigCartridgeBlock;

public class ChargeLoaderBlockEntity extends KineticBlockEntity implements MenuProvider {
    public static final int MAX_CHARGES = LoaderInventory.PROPELLANT_SLOTS * LoaderInventory.SLOT_LIMIT; // 64
    public static final double RANGE = 10.0;
    /** 15 charges = 200 ticks (10 s), 7 charges ~ 93 ticks (~5 s) at the reference speed of 64 RPM. */
    public static final float TICKS_PER_CHARGE = 40.0f / 3.0f;
    private static final float REFERENCE_RPM = 64.0f;

    private final LoaderInventory inventory = new LoaderInventory(this);
    private int targetCharges = 1;
    @Nullable
    private BlockPos mountPos;
    private float progress;

    // runtime-only state
    private LoaderStatus status = LoaderStatus.NO_LINK;
    private int percent;
    private Analysis cached;
    private int cacheTicks;

    private final ContainerData containerData = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> targetCharges;
                case 1 -> status.ordinal();
                case 2 -> percent;
                case 3 -> Math.round(Math.abs(getSpeed()));
                default -> 0;
            };
        }

        @Override
        public void set(int index, int value) {}

        @Override
        public int getCount() {
            return 4;
        }
    };

    public ChargeLoaderBlockEntity(BlockPos pos, BlockState state) {
        super(ChargeLoaderMod.CHARGE_LOADER_BE.get(), pos, state);
    }

    // ------------------------------------------------------------------ accessors

    public LoaderInventory getInventory() {
        return inventory;
    }

    public ContainerData getContainerData() {
        return containerData;
    }

    public int getTargetCharges() {
        return targetCharges;
    }

    public void setTargetCharges(int value) {
        this.targetCharges = Mth.clamp(value, 1, MAX_CHARGES);
        this.cached = null;
        this.progress = 0;
        setChanged();
    }

    @Nullable
    public BlockPos getMountPos() {
        return mountPos;
    }

    public void setMountPos(@Nullable BlockPos pos) {
        this.mountPos = pos;
        this.cached = null;
        this.progress = 0;
        setChanged();
    }

    public boolean isWithinRange(BlockPos other) {
        return Vec3.atCenterOf(worldPosition).distanceToSqr(Vec3.atCenterOf(other)) <= RANGE * RANGE;
    }

    void onInventoryChanged() {
        this.cached = null;
        setChanged();
    }

    public void dropContents() {
        if (level == null) return;
        for (int i = 0; i < inventory.getSlots(); i++) {
            ItemStack stack = inventory.getStackInSlot(i);
            if (!stack.isEmpty()) {
                Containers.dropItemStack(level, worldPosition.getX() + 0.5, worldPosition.getY() + 0.5,
                        worldPosition.getZ() + 0.5, stack.copy());
                inventory.setStackInSlot(i, ItemStack.EMPTY);
            }
        }
    }

    // ------------------------------------------------------------------ ticking

    @Override
    public void tick() {
        super.tick();
        if (level == null || level.isClientSide) return;

        if (cached == null || --cacheTicks <= 0) {
            cached = analyse(level);
            cacheTicks = 4;
        }
        Analysis a = cached;
        LoaderStatus newStatus = a.status;
        int newPercent = 0;

        if (a.status == LoaderStatus.READY && a.plan != null) {
            float speed = Math.abs(getSpeed());
            if (speed < 1.0f) {
                newStatus = LoaderStatus.NO_POWER; // progress is kept while stalled
            } else {
                newStatus = LoaderStatus.LOADING;
                progress += Mth.clamp(speed / REFERENCE_RPM, 0.25f, 4.0f);
                float required = a.plan.charges() * TICKS_PER_CHARGE;
                if (progress >= required) {
                    progress = 0;
                    cached = null;
                    if (!perform(level)) newStatus = LoaderStatus.CANNON_NOT_EMPTY;
                } else {
                    newPercent = Mth.clamp((int) (100f * progress / required), 0, 100);
                }
            }
            if (newStatus == LoaderStatus.NO_POWER) {
                float required = a.plan.charges() * TICKS_PER_CHARGE;
                newPercent = Mth.clamp((int) (100f * progress / required), 0, 100);
            }
        } else {
            progress = 0;
        }
        this.status = newStatus;
        this.percent = newPercent;
    }

    // ------------------------------------------------------------------ analysis

    private record Plan(PitchOrientedContraptionEntity entity, MountedBigCannonContraption cannon, Direction dir,
                        List<BlockPos> chain, List<Integer> propellantSlots, int shellSlot) {
        int charges() {
            return propellantSlots.size();
        }
    }

    private record Analysis(LoaderStatus status, @Nullable Plan plan) {
        static Analysis of(LoaderStatus status) {
            return new Analysis(status, null);
        }
    }

    private static boolean isCartridge(ItemStack stack) {
        return Block.byItem(stack.getItem()) instanceof BigCartridgeBlock;
    }

    private Analysis analyse(Level level) {
        if (mountPos == null) return Analysis.of(LoaderStatus.NO_LINK);
        if (!level.isLoaded(mountPos)) return Analysis.of(LoaderStatus.MOUNT_MISSING);
        if (!isWithinRange(mountPos)) return Analysis.of(LoaderStatus.OUT_OF_RANGE);

        BlockEntity mountBe = level.getBlockEntity(mountPos);
        if (!(mountBe instanceof ControlPitchContraption)) return Analysis.of(LoaderStatus.MOUNT_MISSING);

        PitchOrientedContraptionEntity entity = CannonAccess.findContraption(level, mountBe);
        if (entity == null || !entity.isAlive()) return Analysis.of(LoaderStatus.NOT_ASSEMBLED);
        if (!(entity.getContraption() instanceof MountedBigCannonContraption cannon) || cannon.isDropMortar())
            return Analysis.of(LoaderStatus.NOT_BIG_CANNON);

        Direction dir = cannon.initialOrientation();
        BlockPos start = CannonAccess.startPos(cannon);
        if (start == null) return Analysis.of(LoaderStatus.NOT_BIG_CANNON);

        // Walk the barrel exactly the way Create Big Cannons does when it fires.
        List<BlockPos> chain = new ArrayList<>();
        BlockPos p = start;
        while (cannon.presentBlockEntities.get(p) instanceof IBigCannonBlockEntity cbe) {
            if (!cbe.cannonBehavior().block().state().isAir()) return Analysis.of(LoaderStatus.CANNON_NOT_EMPTY);
            chain.add(p);
            p = p.relative(dir);
        }
        if (chain.isEmpty()) return Analysis.of(LoaderStatus.NOT_BIG_CANNON);

        int wanted = targetCharges;
        if (chain.size() < wanted + 1) return Analysis.of(LoaderStatus.BARREL_TOO_SHORT); // +1 for the shell

        // Choose propellant in slot order, then put a big cartridge (if any) first, as CBC requires.
        List<Integer> slots = new ArrayList<>();
        for (int s = 0; s < LoaderInventory.PROPELLANT_SLOTS && slots.size() < wanted; s++) {
            ItemStack st = inventory.getStackInSlot(s);
            for (int k = 0; k < st.getCount() && slots.size() < wanted; k++) slots.add(s);
        }
        if (slots.size() < wanted) return Analysis.of(LoaderStatus.NO_PROPELLANT);
        long cartridges = slots.stream().filter(s -> isCartridge(inventory.getStackInSlot(s))).count();
        if (cartridges > 1) return Analysis.of(LoaderStatus.BAD_PROPELLANT);
        slots.sort((a, b) -> Boolean.compare(!isCartridge(inventory.getStackInSlot(a)),
                !isCartridge(inventory.getStackInSlot(b))));

        int shellSlot = -1;
        for (int s = LoaderInventory.PROPELLANT_SLOTS; s < LoaderInventory.SLOTS; s++) {
            if (!inventory.getStackInSlot(s).isEmpty()) {
                shellSlot = s;
                break;
            }
        }
        if (shellSlot < 0) return Analysis.of(LoaderStatus.NO_SHELL);
        Block shellBlock = Block.byItem(inventory.getStackInSlot(shellSlot).getItem());
        if (shellBlock instanceof ProjectileBlock<?> pb && pb.getExpectedSize() != 1)
            return Analysis.of(LoaderStatus.BAD_SHELL);

        return new Analysis(LoaderStatus.READY, new Plan(entity, cannon, dir, chain, slots, shellSlot));
    }

    // ------------------------------------------------------------------ loading

    /** Re-checks everything, then writes the charges and the shell into the cannon and consumes the items. */
    private boolean perform(Level level) {
        Analysis fresh = analyse(level);
        if (fresh.status != LoaderStatus.READY || fresh.plan == null) return false;
        Plan plan = fresh.plan;
        int n = plan.charges();

        List<StructureBlockInfo> infos = new ArrayList<>(n + 1);
        try {
            for (int i = 0; i < n; i++) {
                ItemStack st = inventory.getStackInSlot(plan.propellantSlots().get(i)).copyWithCount(1);
                BigCannonMunitionBlock m = (BigCannonMunitionBlock) Block.byItem(st.getItem());
                infos.add(m.getHandloadingInfo(st, plan.chain().get(i), plan.dir()));
            }
            ItemStack shell = inventory.getStackInSlot(plan.shellSlot()).copyWithCount(1);
            BigCannonMunitionBlock sm = (BigCannonMunitionBlock) Block.byItem(shell.getItem());
            infos.add(sm.getHandloadingInfo(shell, plan.chain().get(n), plan.dir()));
        } catch (RuntimeException e) {
            ChargeLoaderMod.LOGGER.warn("Could not turn stored items into cannon munitions", e);
            return false;
        }

        // Validate everything first so we never half-load a cannon.
        for (int i = 0; i <= n; i++) {
            IBigCannonBlockEntity cbe = (IBigCannonBlockEntity) plan.cannon().presentBlockEntities.get(plan.chain().get(i));
            if (cbe == null || !cbe.cannonBehavior().canLoadBlock(infos.get(i))) return false;
        }

        Set<BlockPos> changed = new HashSet<>();
        for (int i = 0; i <= n; i++) {
            BlockPos pos = plan.chain().get(i);
            IBigCannonBlockEntity cbe = (IBigCannonBlockEntity) plan.cannon().presentBlockEntities.get(pos);
            cbe.cannonBehavior().loadBlock(infos.get(i));
            changed.add(pos);
        }
        for (int slot : plan.propellantSlots()) inventory.extractItem(slot, 1, false);
        inventory.extractItem(plan.shellSlot(), 1, false);

        BigCannonBlock.writeAndSyncMultipleBlockData(changed, plan.entity(), plan.cannon());

        var sound = infos.get(n).state().getSoundType();
        level.playSound(null, worldPosition, sound.getPlaceSound(), SoundSource.BLOCKS, 1.0f, 0.7f);
        setChanged();
        return true;
    }

    // ------------------------------------------------------------------ saving

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        tag.putInt("TargetCharges", targetCharges);
        tag.putFloat("Progress", progress);
        if (mountPos != null) tag.putLong("MountPos", mountPos.asLong());
        if (!clientPacket) tag.put("Inventory", inventory.serializeNBT(registries));
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        targetCharges = tag.contains("TargetCharges") ? Mth.clamp(tag.getInt("TargetCharges"), 1, MAX_CHARGES) : 1;
        progress = tag.getFloat("Progress");
        mountPos = tag.contains("MountPos") ? BlockPos.of(tag.getLong("MountPos")) : null;
        if (tag.contains("Inventory")) inventory.deserializeNBT(registries, tag.getCompound("Inventory"));
        cached = null;
    }

    // ------------------------------------------------------------------ menu

    @Override
    public Component getDisplayName() {
        return Component.translatable("container.chargeloader.charge_loader");
    }

    @Nullable
    @Override
    public AbstractContainerMenu createMenu(int id, Inventory playerInventory, Player player) {
        return new ChargeLoaderMenu(id, playerInventory, this);
    }
}
