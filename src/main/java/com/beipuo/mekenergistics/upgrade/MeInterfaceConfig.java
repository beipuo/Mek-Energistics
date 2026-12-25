package com.beipuo.mekenergistics.upgrade;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.AEKeyType;
import appeng.api.stacks.GenericStack;
import appeng.util.ConfigInventory;
import com.beipuo.mekenergistics.blockentity.support.MeStorageTags;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import org.jetbrains.annotations.Nullable;

/**
 * Virtual nine-slot configuration for the ME supply interface upgrade. Each column holds an item
 * or fluid key and the amount that should be stocked in the matching interface inventory slot.
 */
public final class MeInterfaceConfig {
    public static final int SLOT_COUNT = 9;
    private static final String TAG_CONFIG = "MeInterfaceConfig";

    static final Set<AEKeyType> SUPPORTED_TYPES =
            Set.of(AEKeyType.items(), AEKeyType.fluids());

    private final ConfigInventory inventory;

    public MeInterfaceConfig(Runnable onChange) {
        this.inventory = ConfigInventory.configStacks(SLOT_COUNT)
                .supportedTypes(SUPPORTED_TYPES)
                .allowOverstacking(true)
                .changeListener(Objects.requireNonNull(onChange, "onChange"))
                .build();
    }

    public int size() {
        return this.inventory.size();
    }

    @Nullable
    public GenericStack getStack(int slot) {
        return slot < 0 || slot >= this.inventory.size() ? null : this.inventory.getStack(slot);
    }

    public void setStack(int slot, @Nullable GenericStack stack) {
        if (slot < 0 || slot >= this.inventory.size()) {
            return;
        }
        this.inventory.setStack(slot, normalize(stack));
    }

    /** Clears unsupported keys and non-positive amounts. Overstacked item amounts are kept. */
    @Nullable
    public static GenericStack normalize(@Nullable GenericStack stack) {
        return stack == null ? null : normalize(stack.what(), stack.amount());
    }

    @Nullable
    public static GenericStack normalize(@Nullable AEKey key, long amount) {
        if (!isSupported(key) || amount <= 0) {
            return null;
        }
        return new GenericStack(key, amount);
    }

    private static boolean isSupported(@Nullable AEKey key) {
        return key instanceof AEItemKey || key instanceof AEFluidKey;
    }

    /** Everything that is marked in any slot. */
    public Set<AEKey> keys() {
        return this.inventory.keySet();
    }

    public List<GenericStack> toList() {
        return this.inventory.toList();
    }

    public void readFromList(List<GenericStack> stacks) {
        this.inventory.readFromList(stacks);
    }

    /** True when at least one slot is configured with a positive amount. */
    public boolean hasConfiguredSlots() {
        for (int i = 0; i < this.inventory.size(); i++) {
            GenericStack stack = this.inventory.getStack(i);
            if (normalize(stack) != null) {
                return true;
            }
        }
        return false;
    }

    public void save(CompoundTag tag, HolderLookup.Provider registries) {
        var output = MeStorageTags.output(registries);
        this.inventory.writeToChildTag(output, TAG_CONFIG);
        tag.remove(TAG_CONFIG);
        tag.merge(output.buildResult());
    }

    public void load(CompoundTag tag, HolderLookup.Provider registries) {
        if (tag.contains(TAG_CONFIG)) {
            // ConfigInventory reads only as many entries as it owns. This preserves the first nine
            // columns from the short-lived 36-slot format without needing a separate data fixer.
            this.inventory.readFromChildTag(MeStorageTags.input(registries, tag), TAG_CONFIG);
        }
    }
}
