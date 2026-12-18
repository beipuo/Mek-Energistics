package com.beipuo.mekenergistics.blockentity.support;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import com.beipuo.mekenergistics.blockentity.support.io.MeInputLayout;
import com.beipuo.mekenergistics.blockentity.support.io.MePatternInputRouter;
import java.util.Arrays;
import java.util.Set;
import me.ramidzkh.mekae2.ae2.MekanismKey;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/** Owns only paid, complete crafts. Never draws additional stock from the network. */
final class MeInputBuffer {
    private static final long CAPACITY = Integer.MAX_VALUE;
    private static final String TAG = "MeBufferedCrafts";
    private AEKey definition;
    private GenericStack[] unit;
    private KeyCounter[] ordered;
    private long copies;
    private CompoundTag unreadable;

    boolean refundable() { return copies > 0; }

    boolean occupied() { return copies > 0 || unreadable != null; }

    boolean contains(Set<AEKey> keys) {
        return copies > 0 && Arrays.stream(unit).anyMatch(stack -> keys.contains(stack.what()));
    }

    // One shared limit per resource type. Divide first so oversized batches cannot overflow.
    private static boolean fits(GenericStack[] stacks, long count) {
        if (count <= 0 || count > CAPACITY || stacks.length == 0) return false;
        long items = CAPACITY / count, fluids = items, chemicals = items;
        for (var stack : stacks) {
            if (stack == null || stack.amount() <= 0) return false;
            if (stack.what() instanceof AEItemKey) items -= stack.amount();
            else if (stack.what() instanceof AEFluidKey) fluids -= stack.amount();
            else if (stack.what() instanceof MekanismKey) chemicals -= stack.amount();
            else return false;
            if (items < 0 || fluids < 0 || chemicals < 0) return false;
        }
        return true;
    }

    long space(AEKey key) {
        if (unreadable != null) return 0;
        if (!(key instanceof AEItemKey || key instanceof AEFluidKey || key instanceof MekanismKey)) return 0;
        long free = CAPACITY;
        if (copies > 0) {
            if (!contains(Set.of(key))) return 0;
            for (var stack : unit) if (stack.what().getClass() == key.getClass()) free -= stack.amount() * copies;
        }
        return Math.max(0, free);
    }

    boolean offer(IPatternDetails pattern, KeyCounter[] original, MeInputLayout layout) {
        if (unreadable != null || pattern.getDefinition() == null) return false;
        try {
            long count = MeConfirmedDispatchCache.countCopies(pattern, original);
            if (count <= 0 || count > CAPACITY - copies) return false;
            var candidate = new GenericStack[original.length];
            for (int i = 0; i < original.length; i++) {
                var entry = original[i].getFirstEntry();
                candidate[i] = new GenericStack(entry.getKey(), entry.getLongValue() / count);
            }
            long total = copies + count;
            if (!fits(candidate, total)) return false;
            if (copies > 0) {
                if (!definition.equals(pattern.getDefinition()) || !Arrays.equals(candidate, unit)) return false;
            } else {
                var one = AbstractMeAeSupport.externalInputs(pattern, counters(candidate, 1));
                if (one == null || !layout.acceptsTypes(one)) return false;
                // Refuse a batch even the empty machine cannot start.
                if (layout.holdsOnlySupplied() && layout.plan(one) == null) return false;
                definition = pattern.getDefinition();
                unit = candidate;
                ordered = one;
            }
            copies = total;
            return true;
        } catch (RuntimeException invalid) {
            return false;
        }
    }

    private static KeyCounter[] counters(GenericStack[] stacks, long count) {
        var result = new KeyCounter[stacks.length];
        for (int i = 0; i < stacks.length; i++) {
            result[i] = new KeyCounter();
            result[i].add(stacks[i].what(), stacks[i].amount() * count);
        }
        return result;
    }

    boolean refill(AbstractMeAeSupport<?> support, MeInputLayout layout, MeConfirmedDispatchCache cache) {
        if (copies == 0) return false;
        var pattern = cache.registered(definition);
        if (pattern == null) return false;
        if (ordered == null) ordered = AbstractMeAeSupport.externalInputs(pattern, counters(unit, 1));
        if (ordered == null) return false;
        long count = Math.min(copies, layout.maxAcceptedCopies(ordered));
        while (count > 0) {
            if (support.routePatternInputs(pattern, MePatternInputRouter.scale(ordered, count), counters(unit, count))) {
                copies -= count;
                if (copies == 0) reset();
                return true;
            }
            count /= 2;
        }
        return false;
    }

    void refund(LegacyPatternRefunds refunds) {
        if (copies == 0) return;
        for (var stack : unit) refunds.enqueue(stack.what(), stack.amount() * copies);
        reset();
    }

    private void reset() {
        definition = null;
        ordered = null;
        unit = null;
        copies = 0;
        unreadable = null;
    }

    void save(CompoundTag tag, HolderLookup.Provider registries) {
        if (unreadable != null) { tag.put(TAG, unreadable.copy()); return; }
        if (copies == 0) { tag.remove(TAG); return; }
        var data = new CompoundTag();
        data.put("Pattern", GenericStack.writeTag(registries, new GenericStack(definition, 1)));
        data.putLong("Copies", copies);
        var inputs = new ListTag();
        for (var stack : unit) inputs.add(GenericStack.writeTag(registries, stack));
        data.put("Inputs", inputs);
        tag.put(TAG, data);
    }

    void load(CompoundTag tag, HolderLookup.Provider registries) {
        reset();
        if (!tag.contains(TAG)) return;
        var data = tag.getCompound(TAG);
        try {
            var inputs = data.getList("Inputs", Tag.TAG_COMPOUND);
            long count = data.getLong("Copies");
            definition = GenericStack.readTag(registries, data.getCompound("Pattern")).what();
            unit = new GenericStack[inputs.size()];
            for (int i = 0; i < unit.length; i++) {
                unit[i] = GenericStack.readTag(registries, inputs.getCompound(i));
            }
            if (!fits(unit, count)) throw new IllegalArgumentException();
            copies = count;
        } catch (RuntimeException invalid) {
            reset();
            unreadable = data.copy();
        }
    }
}
