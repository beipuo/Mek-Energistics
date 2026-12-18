package com.beipuo.mekenergistics.blockentity.support;

import static com.beipuo.mekenergistics.config.MekEnergisticsConfig.PATTERN_SLOTS_PER_PAGE;

import com.beipuo.mekenergistics.blockentity.api.MeAeMachine;
import com.beipuo.mekenergistics.blockentity.api.MeUpgradeableMachine;
import java.util.BitSet;
import java.util.List;
import mekanism.api.DataHandlerUtils;
import mekanism.api.inventory.IInventorySlot;
import mekanism.common.inventory.slot.BasicInventorySlot;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.ListTag;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

public final class MePatternSlotTransfer {
    private static final String TAG_PATTERN_SLOT = "MePatternSlot";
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
        if (tile instanceof MeUpgradeableMachine machine && machine.isMeUpgradeTarget()) {
            machine.saveMeState(tag, registries);
        }
        return tag;
    }

    public static void loadMeState(BlockEntity tile, HolderLookup.Provider registries, CompoundTag tag) {
        if (!tag.isEmpty() && tile instanceof MeUpgradeableMachine machine && machine.isMeUpgradeTarget()) {
            machine.loadMeState(tag, registries);
        }
    }

    /**
     * Stores the ME state of an upgraded third-party machine as ordinary block entity data, which
     * vanilla loads back through the machine's own {@code loadAdditional} when the item is placed.
     */
    public static void saveUpgradeStateToItemStack(BlockEntity tile, HolderLookup.Provider registries, ItemStack stack) {
        if (!(tile instanceof MeUpgradeableMachine machine) || !machine.isMeUpgradeTarget()
                || !machine.isMeUpgradeActive() && !machine.getRecipeAeSupport().holdsBufferedItems()) {
            return;
        }
        CustomData existing = stack.get(DataComponents.BLOCK_ENTITY_DATA);
        CompoundTag data = existing == null ? new CompoundTag() : existing.copyTag();
        machine.saveMeState(data, registries);
        BlockItem.setBlockEntityData(stack, tile.getType(), data);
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
        if (patternSlots == null || patternSlots.isEmpty() || slots.size() < patternSlots.size()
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

    @Nullable
    private static List<BasicInventorySlot> getPatternSlots(BlockEntity tile) {
        if (tile instanceof MeUpgradeableMachine upgradeable && !upgradeable.isMeUpgradeTarget()) {
            return null;
        }
        if (tile instanceof MeAeMachine machine) {
            return machine.getPatternSlots();
        }
        return null;
    }
}
