package com.beipuo.mekenergistics.blockentity.support;

import appeng.api.stacks.GenericStack;
import mekanism.api.inventory.IInventorySlot;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.neoforged.neoforge.transfer.item.ItemResource;
import org.jetbrains.annotations.Nullable;

/** Adapts registry-aware value IO to the machine's transferable ME state. */
public final class MeStorageTags {
    private MeStorageTags() {
    }

    public static ValueInput input(HolderLookup.Provider registries, CompoundTag tag) {
        return TagValueInput.create(ProblemReporter.DISCARDING, registries, tag);
    }

    public static TagValueOutput output(HolderLookup.Provider registries) {
        return TagValueOutput.createWithContext(ProblemReporter.DISCARDING, registries);
    }

    public static CompoundTag writeStack(HolderLookup.Provider registries, GenericStack stack) {
        var output = output(registries);
        GenericStack.writeTag(output, stack);
        return output.buildResult();
    }

    @Nullable
    public static GenericStack readStack(HolderLookup.Provider registries, CompoundTag tag) {
        return GenericStack.readTag(input(registries, tag));
    }

    // A pattern slot holds one item. Keep its existing "item" key independent of the
    // large-resource format used by Mekanism's machine inventories since 10.8.
    static CompoundTag writePattern(HolderLookup.Provider registries, IInventorySlot slot) {
        if (slot.isEmpty()) return new CompoundTag();
        var output = output(registries);
        output.store("item", ItemStack.CODEC, slot.asItemStack());
        return output.buildResult();
    }

    static void readPattern(HolderLookup.Provider registries, CompoundTag tag, IInventorySlot slot) {
        var stack = input(registries, tag).read("item", ItemStack.CODEC).orElse(ItemStack.EMPTY);
        slot.setContents(ItemResource.of(stack), stack.getCount(), null);
    }
}
