package com.beipuo.mekenergistics.blockentity.support;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import mekanism.api.inventory.IInventorySlot;
import mekanism.common.capabilities.holder.container.IContainerHolder;
import net.minecraft.core.Direction;

/** Appends the AE pattern slots to a machine's own Mekanism inventory. */
final class PatternSlotHolder implements MePatternSlotInventoryHolder {
    private final IContainerHolder<IInventorySlot> original;
    private final List<? extends IInventorySlot> patternSlots;

    PatternSlotHolder(IContainerHolder<IInventorySlot> original,
            List<? extends IInventorySlot> patternSlots) {
        this.original = original;
        this.patternSlots = patternSlots;
    }

    @Override
    public boolean canInsert(Direction side) {
        return this.original.canInsert(side);
    }

    @Override
    public boolean canExtract(Direction side) {
        return this.original.canExtract(side);
    }

    /*
     * Mekanism's item handlers call this for every getSlots/getStackInSlot/insert, so building
     * a fresh "machine slots + all pattern slots" list each time made a pipe or bus scanning N
     * slots do O(N^2) copying. The original holder returns stable per-side lists, so the
     * combined list is cached per side and rebuilt only when that source list changes.
     */
    private final EnumMap<Direction, CombinedSlots> bySide =
            new EnumMap<>(Direction.class);
    private CombinedSlots unsided;

    @Override
    public List<IInventorySlot> getContainers(Direction side) {
        List<? extends IInventorySlot> source = this.original.getContainers(side);
        CombinedSlots cached = side == null ? this.unsided : this.bySide.get(side);
        if (cached != null && cached.matches(source)) {
            return cached.combined();
        }
        List<IInventorySlot> slots = new ArrayList<>(source.size() + this.patternSlots.size());
        slots.addAll(source);
        slots.addAll(this.patternSlots);
        CombinedSlots rebuilt = new CombinedSlots(source, source.size(), Collections.unmodifiableList(slots));
        if (side == null) {
            this.unsided = rebuilt;
        } else {
            this.bySide.put(side, rebuilt);
        }
        return rebuilt.combined();
    }

    private record CombinedSlots(List<? extends IInventorySlot> source, int sourceSize,
            List<IInventorySlot> combined) {
        boolean matches(List<? extends IInventorySlot> current) {
            return current == this.source && current.size() == this.sourceSize;
        }
    }
}
