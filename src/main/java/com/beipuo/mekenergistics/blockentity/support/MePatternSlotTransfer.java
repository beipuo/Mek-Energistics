package com.beipuo.mekenergistics.blockentity.support;

import com.beipuo.mekenergistics.block.MeMekanismMachineBlock;
import com.beipuo.mekenergistics.blockentity.api.AeOutputMode;
import com.beipuo.mekenergistics.blockentity.api.MeAeMachine;
import com.beipuo.mekenergistics.blockentity.api.MeFactoryAeMachine;
import com.beipuo.mekenergistics.blockentity.api.MeUpgradeableMachine;
import java.util.List;
import mekanism.common.inventory.slot.BasicInventorySlot;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.base.TileEntityUpdateable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

public final class MePatternSlotTransfer {
    private static final String TAG_PATTERN_SLOT = "MePatternSlot";
    private static final String TAG_ITEM_DATA = "MekEnergistics";
    private static final String TAG_ITEM_PATTERN_SLOTS = "PatternSlots";
    private static final String TAG_ITEM_ME_STATE = "MeState";
    private static final String TAG_AE_OUTPUT_MODE = "AeOutputMode";

    private MePatternSlotTransfer() {
    }

    public static CompoundTag save(BlockEntity tile, HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        List<BasicInventorySlot> patternSlots = getPatternSlots(tile);
        if (patternSlots == null) {
            return tag;
        }
        for (int i = 0; i < patternSlots.size(); i++) {
            tag.put(TAG_PATTERN_SLOT + i, patternSlots.get(i).serializeNBT(registries));
        }
        return tag;
    }

    public static void load(BlockEntity tile, HolderLookup.Provider registries, CompoundTag tag) {
        List<BasicInventorySlot> patternSlots = getPatternSlots(tile);
        if (patternSlots == null || tag.isEmpty()) {
            return;
        }
        Runnable restore = () -> {
            for (int i = 0; i < patternSlots.size(); i++) {
                String key = TAG_PATTERN_SLOT + i;
                if (tag.contains(key)) {
                    patternSlots.get(i).deserializeNBT(registries, tag.getCompound(key));
                }
            }
        };
        AbstractMeAeSupport<?> support = tile instanceof MeAeMachine machine ? machine.getRecipeAeSupport() : null;
        if (support == null) {
            restore.run();
        } else {
            support.updatePatternSlots(restore);
        }
    }

    public static CompoundTag saveMeState(BlockEntity tile, HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        if (tile instanceof MeFactoryAeMachine machine) {
            machine.getAeSupport().saveAll(tag, registries);
        } else if (isNativeMeMachine(tile) && tile instanceof MeAeMachine machine) {
            // Standalone ME machines own queued smart-multiplication inputs, stocked interface
            // items and recovery buffers that are not part of Mekanism's item components. Without
            // this branch breaking or tier-upgrading the block would silently delete them.
            AbstractMeAeSupport<?> support = machine.getRecipeAeSupport();
            if (support != null) {
                tag.putInt(TAG_AE_OUTPUT_MODE, machine.getAeOutputMode().ordinal());
                support.save(tag, registries);
                support.saveSlots(tag, registries);
            }
        } else if (tile instanceof MeUpgradeableMachine machine) {
            machine.saveMeState(tag, registries);
        }
        return tag;
    }

    public static void loadMeState(BlockEntity tile, HolderLookup.Provider registries, CompoundTag tag) {
        if (tag.isEmpty()) {
            return;
        }
        if (tile instanceof MeFactoryAeMachine machine) {
            machine.getAeSupport().loadAll(tag, registries);
        } else if (isNativeMeMachine(tile) && tile instanceof MeAeMachine machine) {
            AbstractMeAeSupport<?> support = machine.getRecipeAeSupport();
            if (support != null) {
                support.load(tag, registries);
                support.loadSlots(tag, registries);
                if (tag.contains(TAG_AE_OUTPUT_MODE)) {
                    machine.setAeOutputMode(AeOutputMode.byId(tag.getInt(TAG_AE_OUTPUT_MODE)));
                }
            }
        } else if (tile instanceof MeUpgradeableMachine machine) {
            machine.loadMeState(tag, registries);
        }
    }

    /** Native ME blocks, as opposed to plain Mekanism machines carrying an ME upgrade. */
    private static boolean isNativeMeMachine(BlockEntity tile) {
        return tile.getBlockState().getBlock() instanceof MeMekanismMachineBlock;
    }

    public static void saveToItemStack(BlockEntity tile, HolderLookup.Provider registries, ItemStack stack) {
        CompoundTag blockEntityData = stack.get(DataComponents.BLOCK_ENTITY_DATA) == null
                ? new CompoundTag()
                : stack.get(DataComponents.BLOCK_ENTITY_DATA).copyTag();
        CompoundTag transferData = new CompoundTag();
        transferData.put(TAG_ITEM_PATTERN_SLOTS, save(tile, registries));
        transferData.put(TAG_ITEM_ME_STATE, saveMeState(tile, registries));
        blockEntityData.put(TAG_ITEM_DATA, transferData);
        BlockItem.setBlockEntityData(stack, tile.getType(), blockEntityData);
    }

    public static void loadFromItemStack(BlockEntity tile, HolderLookup.Provider registries, ItemStack stack) {
        CustomData customData = stack.get(DataComponents.BLOCK_ENTITY_DATA);
        if (customData == null) {
            return;
        }
        CompoundTag blockEntityData = customData.copyTag();
        CompoundTag transferData = blockEntityData.getCompound(TAG_ITEM_DATA);
        if (transferData.isEmpty()) {
            return;
        }
        if (!blockEntityData.contains("id") && isNativeMeMachine(tile)
                && stack.is(tile.getBlockState().getBlock().asItem())) {
            BlockItem.setBlockEntityData(stack, tile.getType(), blockEntityData);
        }
        load(tile, registries, transferData.getCompound(TAG_ITEM_PATTERN_SLOTS));
        loadMeState(tile, registries, transferData.getCompound(TAG_ITEM_ME_STATE));
    }

    public static void dropAndClear(Level level, BlockPos pos, BlockEntity tile) {
        if (level.isClientSide) {
            return;
        }
        List<BasicInventorySlot> patternSlots = getPatternSlots(tile);
        if (patternSlots == null) {
            return;
        }
        for (BasicInventorySlot patternSlot : patternSlots) {
            ItemStack stack = patternSlot.getStack();
            if (!stack.isEmpty()) {
                Block.popResource(level, pos, stack.copy());
                patternSlot.setStack(ItemStack.EMPTY);
            }
        }
    }

    public static void copyMekanismComponents(BlockEntity source, TileEntityMekanism target, Block targetBlock) {
        if (!(source instanceof TileEntityUpdateable updateable)) {
            return;
        }
        ItemStack stack = new ItemStack(targetBlock);
        stack.applyComponents(updateable.collectComponents());
        target.applyComponentsFromItemStack(stack);
    }

    @Nullable
    private static List<BasicInventorySlot> getPatternSlots(BlockEntity tile) {
        if (tile instanceof MeAeMachine machine) {
            return machine.getPatternSlots();
        }
        if (tile instanceof MeFactoryAeMachine machine) {
            return machine.getPatternSlots();
        }
        return null;
    }
}
