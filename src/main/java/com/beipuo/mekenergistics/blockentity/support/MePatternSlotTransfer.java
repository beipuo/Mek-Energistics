package com.beipuo.mekenergistics.blockentity.support;

import com.beipuo.mekenergistics.block.MeMekanismMachineBlock;
import static com.beipuo.mekenergistics.config.MekEnergisticsConfig.PATTERN_SLOTS_PER_PAGE;

import com.beipuo.mekenergistics.blockentity.api.AeOutputMode;
import com.beipuo.mekenergistics.blockentity.api.MeAeMachine;
import com.beipuo.mekenergistics.blockentity.api.MeFactoryAeMachine;
import com.beipuo.mekenergistics.blockentity.api.MeUpgradeableMachine;
import java.util.BitSet;
import java.util.List;
import mekanism.api.DataHandlerUtils;
import mekanism.common.registries.MekanismDataComponents;
import mekanism.common.attachments.containers.item.AttachedItems;
import mekanism.api.inventory.IInventorySlot;
import mekanism.common.inventory.slot.BasicInventorySlot;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.base.TileEntityUpdateable;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.ListTag;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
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

    private static final int MAX_NUMBERED_SLOTS = 128;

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

    /**
     * Stores the ME state of an upgraded third-party machine as ordinary block entity data, which
     * vanilla loads back through the machine's own {@code loadAdditional} when the item is placed.
     */
    public static void saveUpgradeStateToItemStack(BlockEntity tile, HolderLookup.Provider registries, ItemStack stack) {
        if (isNativeMeMachine(tile) || !(tile instanceof MeUpgradeableMachine machine) || !machine.isMeUpgradeTarget()
                || !machine.isMeUpgradeActive() && !machine.getRecipeAeSupport().holdsBufferedItems()) {
            return;
        }
        CustomData existing = stack.get(DataComponents.BLOCK_ENTITY_DATA);
        CompoundTag data = existing == null ? new CompoundTag() : existing.copyTag();
        machine.saveMeState(data, registries);
        BlockItem.setBlockEntityData(stack, tile.getType(), data);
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
        CompoundTag patternSlots = transferData.getCompound(TAG_ITEM_PATTERN_SLOTS);
        CompoundTag meState = transferData.getCompound(TAG_ITEM_ME_STATE);
        AttachedItems stored = stack.getOrDefault(MekanismDataComponents.ATTACHED_ITEMS, AttachedItems.EMPTY);
        int firstPattern = firstPatternSlot(tile);
        for (int i = firstPattern; i < stored.containers().size(); i++) {
            // See AbstractMeAeSupport#loadSlots: an empty tag must not delete a stored pattern.
            if (!stored.containers().get(i).isEmpty()) {
                removeIfEmpty(patternSlots, TAG_PATTERN_SLOT + (i - firstPattern));
                removeIfEmpty(meState, TAG_PATTERN_SLOT + (i - firstPattern));
            }
        }
        load(tile, registries, patternSlots);
        loadMeState(tile, registries, meState);
    }

    private static void removeIfEmpty(CompoundTag tag, String key) {
        if (tag.contains(key) && tag.getCompound(key).isEmpty()) {
            tag.remove(key);
        }
    }

    private static int inventorySize(BlockEntity tile) {
        return tile instanceof TileEntityMekanism machine && machine.hasInventory()
                ? machine.getInventorySlots(null).size() : 0;
    }

    /**
     * Mekanism numbers saved slots with a byte (Evolved Mekanism, when installed, with an int). With
     * many pattern pages slot 256 is written as slot 0 and loads into the machine itself, replacing
     * its contents with a copy of a pattern. Pattern slots have tags of their own, so those that a
     * byte cannot number are left out of the list.
     */
    public static void limitContainerList(TileEntityMekanism tile, CompoundTag tag, HolderLookup.Provider registries) {
        if (!(tile instanceof MeAeMachine) || !tag.contains("items")) {
            return;
        }
        int size = inventorySize(tile);
        int firstPattern = firstPatternSlot(tile);
        int kept = Math.max(MAX_NUMBERED_SLOTS, firstPattern);
        if (size <= kept || !tag.contains(TAG_PATTERN_SLOT + (size - firstPattern - 1))) {
            return;
        }
        ListTag items = DataHandlerUtils.writeContents(registries, tile.getInventorySlots(null).subList(0, kept), "slot");
        if (items.isEmpty()) {
            tag.remove("items");
        } else {
            tag.put("items", items);
        }
    }

    private static int firstPatternSlot(BlockEntity tile) {
        return tile instanceof TileEntityMekanism machine && machine.hasInventory()
                ? machineSlots(tile, machine.getInventorySlots(null)).size() : 0;
    }

    /** Pattern slot numbers for which Mekanism's own container list in {@code tag} holds an item. */
    static BitSet patternsInContainerList(BlockEntity tile, CompoundTag tag) {
        BitSet stored = new BitSet();
        ListTag items = tag.getList("items", Tag.TAG_COMPOUND);
        if (items.isEmpty()) {
            return stored;
        }
        int firstPattern = firstPatternSlot(tile);
        boolean ambiguousBytes = inventorySize(tile) > 256;
        for (int i = 0; i < items.size(); i++) {
            CompoundTag item = items.getCompound(i);
            // Mekanism writes a byte, Evolved Mekanism replaces it with an int.
            if (ambiguousBytes && item.contains("slot", Tag.TAG_BYTE)) {
                continue;
            }
            int index = item.getInt("slot") - firstPattern;
            if (index >= 0) {
                stored.set(index);
            }
        }
        return stored;
    }

    /** The machine's own slots: pattern slots are always appended after them. */
    public static List<IInventorySlot> machineSlots(BlockEntity tile, List<IInventorySlot> slots) {
        List<BasicInventorySlot> patternSlots = getPatternSlots(tile);
        if (patternSlots == null || patternSlots.isEmpty() || slots.size() <= patternSlots.size()
                || slots.get(slots.size() - 1) != patternSlots.get(patternSlots.size() - 1)) {
            return slots;
        }
        return slots.subList(0, slots.size() - patternSlots.size());
    }

    /**
     * Restores an item's stored inventory when the tile has a different number of pattern slots than
     * it had when it was broken: {@code patternPages} was changed, or the item predates this mod.
     */
    public static void restoreResizedInventory(BlockEntity tile, List<IInventorySlot> slots, List<ItemStack> stored) {
        int machineSlots = machineSlots(tile, slots).size();
        if (stored.size() == slots.size() || machineSlots == slots.size() || stored.size() < machineSlots
                || (stored.size() - machineSlots) % PATTERN_SLOTS_PER_PAGE != 0) {
            return;
        }
        for (int i = 0; i < Math.min(stored.size(), slots.size()); i++) {
            ItemStack stack = stored.get(i).copy();
            if (slots.get(i) instanceof BasicInventorySlot basicSlot) {
                basicSlot.setStackUnchecked(stack);
            } else {
                slots.get(i).setStack(stack);
            }
        }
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

    /** Item counterpart of {@link #copyMekanismComponents}, for upgrades made in a crafting grid. */
    public static void copyMachineItemData(ItemStack source, ItemStack target) {
        target.applyComponents(source.getComponentsPatch());
        CustomData data = target.get(DataComponents.BLOCK_ENTITY_DATA);
        if (data != null && target.getItem() instanceof BlockItem item) {
            // Both machines read the same ME tags; only the owner named in the data differs.
            String id = BuiltInRegistries.BLOCK.getKey(item.getBlock()).toString();
            target.set(DataComponents.BLOCK_ENTITY_DATA, data.update(tag -> tag.putString("id", id)));
        }
    }

    @Nullable
    private static List<BasicInventorySlot> getPatternSlots(BlockEntity tile) {
        if (tile instanceof MeAeMachine machine) {
            return machine.getPatternSlots();
        }
        return null;
    }
}
