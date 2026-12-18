package com.beipuo.mekenergistics.blockentity.support.io;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import me.ramidzkh.mekae2.ae2.MekanismKey;
import mekanism.api.Action;
import org.jetbrains.annotations.Nullable;

/**
 * Immutable physical input layout shared by AE2 pushes and passive crafting.
 *
 * @param supplied what the supply interface keeps stocked; patterns may leave these inputs out
 */
public record MeInputLayout(List<? extends MeInputPort> ports,
        List<? extends List<? extends MeInputPort>> lanes, Supplier<Set<AEKey>> supplied) {
    private static final MeInputLayout EMPTY = new MeInputLayout(List.of(), List.of());

    private MeInputLayout(List<? extends MeInputPort> ports, List<? extends List<? extends MeInputPort>> lanes) {
        this(ports, lanes, Set::of);
    }

    public MeInputLayout {
        ports = List.copyOf(ports);
        lanes = lanes.stream().map(List::copyOf).toList();
        if (!ports.isEmpty() && !lanes.isEmpty()) {
            throw new IllegalArgumentException("An input layout cannot be unordered and lane-based at once");
        }
    }

    public static MeInputLayout empty() {
        return EMPTY;
    }

    public static MeInputLayout unordered(List<? extends MeInputPort> ports) {
        return ports == null || ports.isEmpty() ? EMPTY : new MeInputLayout(ports, List.of());
    }

    public static MeInputLayout lanes(List<? extends List<? extends MeInputPort>> lanes) {
        return lanes == null || lanes.isEmpty() ? EMPTY : new MeInputLayout(List.of(), lanes);
    }

    public MeInputLayout withSupply(Supplier<Set<AEKey>> keys) {
        return isEmpty() ? this : new MeInputLayout(this.ports, this.lanes, keys);
    }

    public boolean isEmpty() {
        return this.ports.isEmpty() && this.lanes.isEmpty();
    }

    /** Fingerprint of everything held by the inputs; see {@link MeInputPort#contentStamp()}. */
    public long contentStamp() {
        return this.lanes.isEmpty() ? MeInputPort.combineStamps(this.ports)
                : MeInputPort.combineStamps(() -> this.lanes.stream().<MeInputPort>flatMap(List::stream).iterator());
    }

    /** Whether nothing is left in the inputs except what the supply interface keeps there. */
    public boolean holdsOnlySupplied() {
        if (contentStamp() == MeInputPort.EMPTY_STAMP) {
            return true;
        }
        Set<AEKey> keys = this.supplied.get();
        return !keys.isEmpty() && this.ports.stream().allMatch(port -> port.holdsOnly(keys))
                && this.lanes.stream().flatMap(List::stream).allMatch(port -> port.holdsOnly(keys));
    }

    public boolean route(KeyCounter[] inputs) {
        if (isEmpty()) {
            return false;
        }
        return this.lanes.isEmpty()
                ? MePatternInputRouter.route(inputs, portsFor(inputs))
                : MePatternInputRouter.routeLanes(inputs, lanesFor(inputs));
    }

    public boolean supportsReusablePlan() {
        return !isEmpty();
    }

    public MePatternInputRouter.Plan plan(KeyCounter[] inputs) {
        return lanes.isEmpty() ? MePatternInputRouter.plan(inputs, portsFor(inputs))
                : MePatternInputRouter.lanePlan(inputs, lanesFor(inputs));
    }

    public long maxAcceptedCopies(KeyCounter[] oneCraftInputs) {
        if (isEmpty()) {
            return 0;
        }
        return this.lanes.isEmpty()
                ? MePatternInputRouter.maxAcceptedCopies(oneCraftInputs, portsFor(oneCraftInputs))
                : MePatternInputRouter.maxAcceptedLaneCopies(oneCraftInputs, lanesFor(oneCraftInputs));
    }

    /** Whether an emptied machine could take this craft, given what the interface supplies now. */
    public boolean hasLanesFor(KeyCounter[] inputs) {
        int missing = this.lanes.size() - inputs.length;
        return missing <= 0 || chooseLanes(inputs, new ArrayList<>(this.supplied.get()), 0, missing,
                new ArrayList<>(), true) != null;
    }

    /** The ports of a pattern without lanes: it leaves alone the only place of a supplied resource. */
    private List<? extends MeInputPort> portsFor(KeyCounter[] inputs) {
        if (inputs == null || this.ports.size() < 2) {
            return this.ports;
        }
        Set<AEKey> keys = this.supplied.get();
        if (keys.isEmpty()) {
            return this.ports;
        }
        Map<MeInputPort, Set<AEKey>> refused = new IdentityHashMap<>();
        for (KeyCounter input : inputs) {
            if (input == null) {
                continue;
            }
            for (var entry : input) {
                AEKey key = entry.getKey();
                for (MeInputPort port : portsReservedFrom(key, keys, this.ports)) {
                    refused.computeIfAbsent(port, ignored -> new HashSet<>()).add(key);
                }
            }
        }
        return refused.isEmpty() ? this.ports : this.ports.stream()
                .map(port -> refused.containsKey(port) ? new ReservedPort(port, refused.get(port)) : port).toList();
    }

    /**
     * The ports {@code key} should leave to the others: one of them fits nowhere else, while
     * {@code key} does. Red dye, for example, fits both slots of a combiner, but blue dye only one.
     */
    private static Set<MeInputPort> portsReservedFrom(AEKey key, Set<AEKey> others, List<? extends MeInputPort> ports) {
        List<? extends MeInputPort> own = ports.stream().filter(port -> port.allows(key)).toList();
        if (own.size() < 2) {
            return Set.of();
        }
        Set<MeInputPort> reserved = Collections.newSetFromMap(new IdentityHashMap<>());
        for (AEKey other : others) {
            if (other.equals(key)) {
                continue;
            }
            List<? extends MeInputPort> places = ports.stream().filter(port -> port.allows(other)).toList();
            if (places.size() < own.size() && own.containsAll(places)) {
                reserved.addAll(places);
            }
        }
        return reserved.size() < own.size() ? reserved : Set.of();
    }

    /**
     * The lanes a pattern fills. Lanes are positional, so a pattern needs one input per lane, except
     * for lanes the supply interface takes care of: those may be missing, whichever they are.
     */
    private List<? extends List<? extends MeInputPort>> lanesFor(KeyCounter[] inputs) {
        int missing = inputs == null ? 0 : this.lanes.size() - inputs.length;
        if (missing <= 0 || inputs.length == 0) {
            return this.lanes;
        }
        Set<AEKey> keys = this.supplied.get();
        if (keys.size() < missing) {
            return this.lanes;
        }
        List<List<? extends MeInputPort>> chosen =
                chooseLanes(inputs, new ArrayList<>(keys), 0, missing, new ArrayList<>(), false);
        return chosen == null ? this.lanes : chosen;
    }

    /**
     * Leaves out later lanes first, because the main input usually comes first. Every lane left out
     * takes one of the supplied keys.
     *
     * @param emptied judges by the recipes alone, as if the machine held nothing
     */
    @Nullable
    private List<List<? extends MeInputPort>> chooseLanes(KeyCounter[] inputs, List<AEKey> keys, int lane,
            int missing, List<List<? extends MeInputPort>> chosen, boolean emptied) {
        if (lane == this.lanes.size()) {
            return emptied || MePatternInputRouter.maxAcceptedLaneCopies(inputs, chosen) > 0 ? List.copyOf(chosen) : null;
        }
        List<? extends MeInputPort> ports = this.lanes.get(lane);
        if (chosen.size() < inputs.length && (!emptied || allowsFirstKey(ports, inputs[chosen.size()]))) {
            chosen.add(ports);
            List<List<? extends MeInputPort>> found = chooseLanes(inputs, keys, lane + 1, missing, chosen, emptied);
            if (found != null) {
                return found;
            }
            chosen.removeLast();
        }
        for (int i = 0; missing > 0 && i < keys.size(); i++) {
            AEKey key = keys.get(i);
            if (ports.stream().anyMatch(port -> emptied ? port.allows(key) : port.hasPlaceFor(key))) {
                keys.remove(i);
                List<List<? extends MeInputPort>> found = chooseLanes(inputs, keys, lane + 1, missing - 1, chosen, emptied);
                keys.add(i, key);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static boolean allowsFirstKey(List<? extends MeInputPort> ports, KeyCounter input) {
        AEKey key = input == null ? null : input.getFirstKey();
        return key != null && ports.stream().anyMatch(port -> port.allows(key));
    }

    /** Whether any input inserts into the given slot or tank. */
    public boolean fills(Object container) {
        return container != null && (this.ports.stream().anyMatch(port -> port.fills(container))
                || this.lanes.stream().flatMap(List::stream).anyMatch(port -> port.fills(container)));
    }

    /**
     * Feeds one resource of the supply interface into any compatible input and returns the amount
     * taken; stocking is not a positional pattern, so lanes do not matter here. Simulating can
     * promise more than is taken: two empty tanks of one recipe may each accept the resource, but
     * the second refuses it once the first holds it.
     *
     * @param beside what shares the inputs with the resource, or null when the interface has the
     *               machine for itself and may fill it up
     * @param target how much an input keeps beside patterns, at most half of what it can hold, so
     *               that a pattern which brings the same resource still fits
     */
    public long supply(AEKey key, long amount, long target, @Nullable Set<AEKey> beside, Action action) {
        if (key == null || amount <= 0) {
            return 0;
        }
        List<? extends MeInputPort> candidates = allPorts();
        // Asks the recipes, so only once something fits.
        Set<MeInputPort> reserved = null;
        long supplied = 0;
        for (MeInputPort port : candidates) {
            if (supplied >= amount) {
                break;
            }
            if (!port.supports(key)) {
                continue;
            }
            // Item and fluid stacks count in ints.
            long limit = key instanceof MekanismKey ? Long.MAX_VALUE : Integer.MAX_VALUE;
            long offered = Math.min(limit, amount - supplied);
            if (beside != null) {
                long held = port.held(key);
                long capacity = held + port.insert(key, limit - held, Action.SIMULATE);
                offered = Math.min(offered, Math.min(target, Math.max(1, capacity / 2)) - held);
                if (offered <= 0 || capacity <= held) {
                    continue;
                }
                if (reserved == null) {
                    reserved = candidates.size() < 2 ? Set.of() : portsReservedFrom(key, beside, candidates);
                }
                if (reserved.contains(port)) {
                    continue;
                }
            }
            if (offered > 0) {
                supplied += Math.max(0, port.insert(key, offered, action));
            }
        }
        return supplied;
    }

    public boolean allowsKey(AEKey key) {
        return allPorts().stream().anyMatch(port -> port.allows(key));
    }

    public boolean acceptsTypes(KeyCounter[] inputs) {
        if (!lanes.isEmpty()) {
            if (inputs.length != lanes.size()) return inputs.length < lanes.size() && hasLanesFor(inputs);
            for (int i = 0; i < inputs.length; i++) {
                if (!allowsFirstKey(lanes.get(i), inputs[i])) return false;
            }
            return true;
        }
        var candidates = allPorts();
        for (var input : inputs) {
            if (candidates.stream().noneMatch(port -> port.allows(input.getFirstKey()))) return false;
        }
        return true;
    }

    public boolean containsAny(Set<AEKey> keys) {
        for (MeInputPort port : allPorts()) {
            for (AEKey key : keys) {
                if (port.held(key) > 0) return true;
            }
        }
        return false;
    }

    private List<? extends MeInputPort> allPorts() {
        if (!this.ports.isEmpty()) {
            return this.ports;
        }
        Set<MeInputPort> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        return this.lanes.stream().flatMap(List::stream).filter(seen::add).toList();
    }

    /** A port that keeps its place free by refusing some keys. */
    private record ReservedPort(MeInputPort port, Set<AEKey> refused) implements MeInputPort {
        @Override public boolean supports(AEKey key) { return !this.refused.contains(key) && this.port.supports(key); }
        @Override public long insert(AEKey key, long amount, Action action) {
            return this.refused.contains(key) ? 0 : this.port.insert(key, amount, action);
        }
        @Override public long contentStamp() { return this.port.contentStamp(); }
        @Override public Object snapshot() { return this.port.snapshot(); }
        @Override public void restore(Object snapshot) { this.port.restore(snapshot); }
    }
}
