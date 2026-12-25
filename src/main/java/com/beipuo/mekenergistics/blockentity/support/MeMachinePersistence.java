package com.beipuo.mekenergistics.blockentity.support;

import com.beipuo.mekenergistics.upgrade.MePassiveCraftingSettings;
import java.util.List;
import java.util.Set;
import mekanism.common.inventory.slot.BasicInventorySlot;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.level.Level;
import com.beipuo.mekenergistics.MekEnergistics;
import java.util.BitSet;

final class MeMachinePersistence {
    static final String TAG_PATTERN_SCHEMA = "AePatternSchema";
    static final String TAG_PATTERN_TERMINAL_NAME = "PatternTerminalName";
    static final String TAG_TERMINAL_VISIBLE = "PatternTerminalVisible";
    static final String TAG_PATTERN_SLOT_PREFIX = "MePatternSlot";
    static final int AE_PATTERN_SCHEMA = 2;

    static void loadLegacyInventory(List<BasicInventorySlot> slots, CompoundTag tag, HolderLookup.Provider registries, int offset) {
        ListTag inventory = tag.getListOrEmpty("Inventory");
        for (int i = 0; i < slots.size() && i + offset < inventory.size(); i++) {
            MeStorageTags.readPattern(registries, inventory.getCompoundOrEmpty(i + offset), slots.get(i));
        }
    }

    static void savePatternSlots(List<BasicInventorySlot> slots, CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt(TAG_PATTERN_SCHEMA, AE_PATTERN_SCHEMA);
        for (int i = 0; i < slots.size(); i++) {
            tag.put(TAG_PATTERN_SLOT_PREFIX + i, MeStorageTags.writePattern(registries, slots.get(i)));
        }
    }

    interface Context {
        int getPatternPriority();
        MePassiveCraftingSettings settings();
        MeInterfaceStock stock();
        boolean visible();
        void saveNode(CompoundTag tag, HolderLookup.Provider registries);
        List<BasicInventorySlot> slots();
        MeAeNodeLifecycle<?> lifecycle();
        MeInputBuffer buffer();
        LegacyPatternRefunds refunds();
        MeOutputRecovery recovery();
        BlockPos position();
        void setPriority(int value);
        void forgetSuppliedKeys();
        void setVisible(boolean value);
        void setName(String name);
        TileEntityMekanism tile();
        void loadNode(CompoundTag tag, HolderLookup.Provider registries);
        boolean updating();
        void setUpdating(boolean value);
        int legacyOffset();
        void clearPatterns();
        void setRebuild(boolean value);
        Level level();
        void rebuildPatternCache(boolean saveChanges);
        void deferUpdate();
    }

    private final Context host;

    MeMachinePersistence(Context host) {
        this.host = host;
    }

    final CompoundTag hiddenPatternSlotTags = new CompoundTag();

    void save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("PatternPriority", host.getPatternPriority());
        host.settings().save(tag, registries);
        host.stock().save(tag, registries);
        tag.putBoolean(TAG_TERMINAL_VISIBLE, host.visible());
        tag.remove(TAG_PATTERN_TERMINAL_NAME);
        host.saveNode(tag, registries);
    }

    void saveSlots(CompoundTag tag, HolderLookup.Provider registries) {
        savePatternSlots(host.slots(), tag, registries);
        // Slots beyond the current page count are hidden, not deleted: write them back verbatim
        // so lowering the patternPages config never destroys encoded patterns.
        for (String key : hiddenPatternSlotTags.keySet()) {
            if (!tag.contains(key)) {
                tag.put(key, hiddenPatternSlotTags.get(key).copy());
            }
        }
        host.lifecycle().saveProvider(tag, registries);
        host.buffer().save(tag, registries);
        host.refunds().save(tag, registries);
        host.recovery().save(tag, registries);
    }

    void retainHiddenPatternSlots(CompoundTag tag) {
        for (String key : java.util.Set.copyOf(hiddenPatternSlotTags.keySet())) {
            hiddenPatternSlotTags.remove(key);
        }
        for (String key : tag.keySet()) {
            if (!key.startsWith(TAG_PATTERN_SLOT_PREFIX)) {
                continue;
            }
            int index;
            try {
                index = Integer.parseInt(key.substring(TAG_PATTERN_SLOT_PREFIX.length()));
            } catch (NumberFormatException ignored) {
                continue;
            }
            if (index >= host.slots().size() && tag.get(key) instanceof CompoundTag slotTag && !slotTag.isEmpty()) {
                hiddenPatternSlotTags.put(key, slotTag.copy());
            }
        }
        if (!hiddenPatternSlotTags.isEmpty()) {
            MekEnergistics.LOGGER.debug("{} keeps {} encoded pattern slot(s) hidden by the current patternPages setting",
                    host.position(), hiddenPatternSlotTags.size());
        }
    }

    void load(CompoundTag tag, HolderLookup.Provider registries) {
        host.setPriority(tag.getIntOr("PatternPriority", 0));
        host.settings().load(tag, registries);
        host.stock().load(tag, registries);
        host.forgetSuppliedKeys();
        host.setVisible(tag.getBooleanOr(TAG_TERMINAL_VISIBLE, true));
        host.setName(MePatternTerminalNames.migrateLegacy(host.tile(), tag.getStringOr(TAG_PATTERN_TERMINAL_NAME, "")));
        host.loadNode(tag, registries);
    }

    void loadSlots(CompoundTag tag, HolderLookup.Provider registries) {
        boolean migrated = tag.getIntOr(TAG_PATTERN_SCHEMA, 0) < AE_PATTERN_SCHEMA;
        BitSet storedByMekanism = MePatternSlotTransfer.patternsInContainerList(host.tile(), tag);
        retainHiddenPatternSlots(tag);
        // The cache is rebuilt once below instead of after every restored slot.
        boolean nested = host.updating();
        host.setUpdating(true);
        try {
            for (int i = 0; i < host.slots().size(); i++) {
                if (tag.contains(TAG_PATTERN_SLOT_PREFIX + i)) {
                    CompoundTag slotTag = tag.getCompoundOrEmpty(TAG_PATTERN_SLOT_PREFIX + i);
                    // Up to 3.1.0 some Evolved Mekanism based machines saved these tags from slots
                    // the player never saw; the real patterns are only in Mekanism's own list.
                    if (!slotTag.isEmpty() || !storedByMekanism.get(i)) {
                        MeStorageTags.readPattern(registries, slotTag, host.slots().get(i));
                    }
                }
            }
            if (migrated && !hasPatternSlotTags(tag)) {
                loadLegacyInventory(host.slots(), tag, registries,
                        Math.max(0, host.legacyOffset()));
            }
        } finally {
            host.setUpdating(nested);
        }
        host.lifecycle().loadProvider(tag, registries);
        host.buffer().load(tag, registries);
        host.refunds().load(tag, registries);
        host.recovery().load(tag, registries);
        // Block entities can be deserialized before they have a level. Decode the
        // restored patterns after the managed node is created on the first tick.
        host.clearPatterns();
        host.setRebuild(true);
        if (host.level() != null && !host.level().isClientSide()) {
            host.rebuildPatternCache(false);
        } else {
            host.deferUpdate();
        }
    }

    boolean hasPatternSlotTags(CompoundTag tag) {
        for (int i = 0; i < host.slots().size(); i++) {
            if (tag.contains(TAG_PATTERN_SLOT_PREFIX + i)) {
                return true;
            }
        }
        return false;
    }
}
