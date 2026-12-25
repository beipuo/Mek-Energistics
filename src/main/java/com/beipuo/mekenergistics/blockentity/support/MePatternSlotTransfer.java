package com.beipuo.mekenergistics.blockentity.support;

import static com.beipuo.mekenergistics.config.MekEnergisticsConfig.PATTERN_SLOTS_PER_PAGE;

import com.beipuo.mekenergistics.blockentity.api.MeAeMachine;
import com.beipuo.mekenergistics.blockentity.api.MeUpgradeableMachine;
import java.util.BitSet;
import java.util.List;
import mekanism.api.resource.LargeResourceStack;
import mekanism.api.inventory.IInventorySlot;
import mekanism.common.inventory.slot.BasicInventorySlot;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import com.beipuo.mekenergistics.upgrade.MeUpgradePersistence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.TypedEntityData;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

public final class MePatternSlotTransfer {
    private static final String TAG_PATTERN_SLOT = "MePatternSlot";

    private MePatternSlotTransfer() {
    }

    public static CompoundTag save(BlockEntity tile, HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        List<BasicInventorySlot> patternSlots = getPatternSlots(tile);
        if (patternSlots == null) {
            return tag;
        }
        for (int i = 0; i < patternSlots.size(); i++) {
            tag.put(TAG_PATTERN_SLOT + i, MeStorageTags.writePattern(registries, patternSlots.get(i)));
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
                    MeStorageTags.readPattern(registries, tag.getCompoundOrEmpty(key), patternSlots.get(i));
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
        var existing = stack.get(DataComponents.BLOCK_ENTITY_DATA);
        CompoundTag data = existing == null ? new CompoundTag() : existing.copyTagWithoutId();
        data.put(MeUpgradePersistence.STATE_KEY, saveMeState(tile, registries));
        stack.set(DataComponents.BLOCK_ENTITY_DATA, TypedEntityData.of(tile.getType(), data));
    }

    private static int inventorySize(BlockEntity tile) {
        return tile instanceof TileEntityMekanism machine && machine.hasInventory()
                ? machine.getInventorySlots().size() : 0;
    }

    private static int firstPatternSlot(BlockEntity tile) {
        return tile instanceof TileEntityMekanism machine && machine.hasInventory()
                ? machineSlots(tile, machine.getInventorySlots()).size() : 0;
    }

    /** Pattern slot numbers for which Mekanism's own container list in {@code tag} holds an item. */
    static BitSet patternsInContainerList(BlockEntity tile, CompoundTag tag) {
        BitSet stored = new BitSet();
        ListTag items = tag.getListOrEmpty("items");
        if (items.isEmpty()) {
            return stored;
        }
        int firstPattern = firstPatternSlot(tile);
        boolean ambiguousBytes = inventorySize(tile) > 256;
        for (int i = 0; i < items.size(); i++) {
            CompoundTag item = items.getCompoundOrEmpty(i);
            // Mekanism writes a byte, Evolved Mekanism replaces it with an int.
            if (ambiguousBytes && item.get("slot") instanceof ByteTag) {
                continue;
            }
            int index = item.getIntOr("slot", -1) - firstPattern;
            if (index >= 0 && index < inventorySize(tile) - firstPattern) {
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
    public static void restoreResizedInventory(BlockEntity tile, List<IInventorySlot> slots, List<LargeResourceStack<ItemResource>> stored) {
        int machineSlots = machineSlots(tile, slots).size();
        if (stored.size() == slots.size() || machineSlots == slots.size() || stored.size() < machineSlots
                || (stored.size() - machineSlots) % PATTERN_SLOTS_PER_PAGE != 0) {
            return;
        }
        for (int i = 0; i < Math.min(stored.size(), slots.size()); i++) {
            slots.get(i).setContents(stored.get(i), null);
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
