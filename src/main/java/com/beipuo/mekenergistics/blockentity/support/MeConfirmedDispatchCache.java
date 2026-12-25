package com.beipuo.mekenergistics.blockentity.support;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import com.beipuo.mekenergistics.blockentity.support.io.MeInputLayout;
import com.beipuo.mekenergistics.blockentity.support.io.MePatternInputRouter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import mekanism.common.inventory.slot.BasicInventorySlot;
import org.jetbrains.annotations.Nullable;

/** Remembers only assignments whose complete declared output was actually returned. */
final class MeConfirmedDispatchCache {
    private static final class Slot {
        final AEKey definition;
        MePatternInputRouter.Plan confirmed;
        MePatternInputRouter.Plan pending;
        Map<AEKey, Long> remaining = Map.of();
        List<AEKey> order;
        Set<AEKey> outputs = Set.of();

        Slot(AEKey definition) { this.definition = definition; }

        void cancel() {
            pending = null;
            outputs = Set.of();
            remaining = Map.of();
        }
    }

    private Slot[] slots = new Slot[0];
    private final Map<AEKey, IPatternDetails> registered = new HashMap<>();
    private final Map<AEKey, List<IPatternDetails>> byInput = new HashMap<>();
    private final Map<AEKey, Slot> byDefinition = new HashMap<>();
    private final Map<IPatternDetails, Slot> byInstance = new IdentityHashMap<>();
    private final Set<Slot> waiting = new HashSet<>();

    void rebuild(List<BasicInventorySlot> inventory,
            List<IPatternDetails> patterns) {
        slots = Arrays.copyOf(slots, inventory.size());
        registered.clear();
        byInput.clear();
        byDefinition.clear();
        byInstance.clear();
        waiting.clear();
        var available = new HashMap<AEKey, ArrayDeque<Slot>>();
        for (int i = 0; i < slots.length; i++) {
            var stack = inventory.get(i).asItemStack();
            var key = stack.isEmpty() ? null : AEItemKey.of(stack);
            if (key == null) { slots[i] = null; continue; }
            if (slots[i] == null || !key.equals(slots[i].definition)) slots[i] = new Slot(key);
            Slot slot = slots[i];
            if (slot.pending != null) waiting.add(slot);
            byDefinition.putIfAbsent(key, slot);
            available.computeIfAbsent(key, ignored -> new ArrayDeque<>()).add(slot);
        }
        for (var pattern : patterns) {
            if (registered.putIfAbsent(pattern.getDefinition(), pattern) == null) {
                var seen = new HashSet<AEKey>();
                for (var input : pattern.getInputs()) {
                    for (var stack : input.getPossibleInputs()) {
                        if (seen.add(stack.what())) byInput.computeIfAbsent(stack.what(),
                                ignored -> new ArrayList<>()).add(pattern);
                    }
                }
            }
            var matches = available.get(pattern.getDefinition());
            if (matches != null && !matches.isEmpty()) byInstance.put(pattern, matches.removeFirst());
        }
    }

    IPatternDetails registered(AEKey definition) {
        return registered.get(definition);
    }

    List<IPatternDetails> candidates(AEKey key) {
        return byInput.getOrDefault(key, List.of());
    }

    byte[] confirmedSlots() {
        var bits = new java.util.BitSet();
        for (int i = 0; i < slots.length; i++) {
            if (slots[i] != null && slots[i].confirmed != null) bits.set(i);
        }
        return bits.toByteArray();
    }

    boolean route(MeInputLayout layout, @Nullable IPatternDetails pattern, KeyCounter[] inputs,
            KeyCounter[] original, boolean outputEmpty) {
        Slot slot = byInstance.get(pattern);
        if (slot == null && pattern != null) slot = byDefinition.get(pattern.getDefinition());
        if (slot == null || !layout.supportsReusablePlan()) {
            if (!layout.route(inputs)) return false;
            cancelPending();
            return true;
        }
        var order = new ArrayList<AEKey>(inputs.length);
        for (var input : inputs) {
            if (input == null || input.size() != 1) {
                if (!layout.route(inputs)) return false;
                cancelPending();
                return true;
            }
            order.add(input.getFirstKey());
        }
        boolean isolated = slot.confirmed == null && slot.pending == null && outputEmpty
                && (!waiting.isEmpty() || layout.holdsOnlySupplied());
        var plan = slot.confirmed != null && order.equals(slot.order) ? slot.confirmed.forInputs(inputs) : null;
        boolean cached = plan != null && plan.execute();
        if (!cached) {
            plan = layout.plan(inputs);
            if (plan == null || !plan.execute()) return false;
        }
        if (cached && waiting.isEmpty()) return true;
        if (waiting.size() == 1 && slot.pending != null && order.equals(slot.order)) return true;
        var expected = expectedOutputs(pattern, original);
        if (expected.isEmpty()) { cancelPending(); return true; }
        boolean ambiguous = false;
        if (slot.pending != null && !order.equals(slot.order)) {
            waiting.remove(slot);
            slot.cancel();
            ambiguous = true;
        }
        for (var it = waiting.iterator(); it.hasNext();) {
            Slot other = it.next();
            if (other == slot) continue;
            if (!Collections.disjoint(other.outputs, expected.keySet())) {
                other.cancel();
                it.remove();
                ambiguous = true;
            }
        }
        if (!cached && !ambiguous && isolated) {
            slot.order = order;
            slot.outputs = Set.copyOf(expected.keySet());
            slot.pending = plan;
            slot.remaining = expected;
            waiting.add(slot);
        }
        return true;
    }

    void returned(AEKey key, long amount) {
        if (amount <= 0) return;
        for (Slot slot : waiting) {
            Long left = slot.remaining.get(key);
            if (left == null) continue;
            if (amount >= left) slot.remaining.remove(key);
            else slot.remaining.put(key, left - amount);
            return;
        }
    }

    void finish() {
        waiting.removeIf(slot -> {
            if (!slot.remaining.isEmpty()) return false;
            slot.confirmed = slot.pending;
            slot.cancel();
            return true;
        });
    }

    void cancelPending() {
        waiting.forEach(Slot::cancel);
        waiting.clear();
    }

    void clear() {
        cancelPending();
        for (Slot slot : slots) if (slot != null) slot.confirmed = null;
    }

    private static Map<AEKey, Long> expectedOutputs(IPatternDetails pattern, KeyCounter[] inputs) {
        try {
            long copies = countCopies(pattern, inputs);
            if (copies <= 0) {
                return Map.of();
            }
            Map<AEKey, Long> outputs = new HashMap<>();
            for (GenericStack output : pattern.getOutputs()) {
                if (output.what() == null || output.amount() <= 0) {
                    return Map.of();
                }
                outputs.merge(output.what(), Math.multiplyExact(output.amount(), copies), Math::addExact);
            }
            return outputs;
        } catch (RuntimeException ignored) {
            // An addon's pattern metadata must not make an already committed native insertion fail.
            return Map.of();
        }
    }
    static long countCopies(IPatternDetails pattern, KeyCounter[] inputs) {
        var slots = pattern.getInputs();
        if (slots.length != inputs.length || inputs.length == 0) return 0;
        long copies = -1;
        for (int i = 0; i < slots.length; i++) {
            if (inputs[i] == null || inputs[i].size() != 1) return 0;
            var entry = inputs[i].getFirstEntry();
            long unit = 0;
            for (GenericStack possible : slots[i].getPossibleInputs()) {
                if (possible != null && possible.what().equals(entry.getKey())) {
                    unit = Math.multiplyExact(possible.amount(), slots[i].getMultiplier());
                    break;
                }
            }
            if (unit <= 0 || entry.getLongValue() % unit != 0) return 0;
            long count = entry.getLongValue() / unit;
            if (copies >= 0 && copies != count) return 0;
            copies = count;
        }
        return copies;
    }
}
