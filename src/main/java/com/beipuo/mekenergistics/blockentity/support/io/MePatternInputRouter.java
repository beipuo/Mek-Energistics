package com.beipuo.mekenergistics.blockentity.support.io;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.KeyCounter;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.LongPredicate;
import mekanism.api.Action;
import me.ramidzkh.mekae2.ae2.MekanismKey;

public final class MePatternInputRouter {
    /** A malformed port must never be able to monopolize the server thread. */
    private static final int MAX_ASSIGNMENT_STEPS = 256;
    /**
     * Bounds the total backtracking work of one assignment. {@link #MAX_ASSIGNMENT_STEPS} only
     * limits search depth; without a call budget a multi-key request over many ports could still
     * explore a combinatorial number of partial plans in one tick.
     */
    private static final int MAX_ASSIGNMENT_CALLS = 4096;

    private MePatternInputRouter() {
    }

    public static boolean route(KeyCounter[] inputHolders, List<? extends MeInputPort> ports) {
        Plan plan = plan(inputHolders, ports);
        return plan != null && executePlan(plan.insertions);
    }

    /** A fully simulated physical assignment, reusable only on the same stable ports. */
    public static Plan plan(KeyCounter[] inputHolders, List<? extends MeInputPort> ports) {
        Map<AEKey, Long> requests = normalize(inputHolders);
        if (requests == null || requests.isEmpty() || ports.isEmpty()) {
            return null;
        }

        Assignment assignment = new Assignment();
        return assignment.assign(requests, ports) ? new Plan(requests, assignment.plan) : null;
    }

    public static final class Plan {
        private final Map<AEKey, Long> requests;
        private final List<Insertion> insertions;
        private List<Long> laneAmounts;

        private Plan(Map<AEKey, Long> requests, List<Insertion> insertions) {
            this.requests = Map.copyOf(requests);
            this.insertions = List.copyOf(insertions);
        }

        /** Reuses the successful slot distribution for another integral batch size. */
        public Plan forInputs(KeyCounter[] inputs) {
            // The same key may occupy multiple positional lanes. Aggregated totals alone
            // cannot prove that a changed split preserves the original assignment.
            if (laneAmounts != null) {
                if (inputs.length != laneAmounts.size()) return null;
                for (int i = 0; i < inputs.length; i++) {
                    if (inputs[i].getFirstEntry().getLongValue() != laneAmounts.get(i)) return null;
                }
            }
            Map<AEKey, Long> requested = normalize(inputs);
            if (requested == null || !this.requests.keySet().equals(requested.keySet())) {
                return null;
            }
            if (this.requests.equals(requested)) {
                return this;
            }
            List<Insertion> scaled = new ArrayList<>(this.insertions.size());
            try {
                for (Insertion insertion : this.insertions) {
                    long total = Math.multiplyExact(insertion.amount(), requested.get(insertion.key()));
                    long previous = this.requests.get(insertion.key());
                    if (total % previous != 0 || total / previous <= 0) {
                        return null;
                    }
                    scaled.add(new Insertion(insertion.port(), insertion.key(), total / previous));
                }
            } catch (ArithmeticException ignored) {
                return null;
            }
            return new Plan(requested, scaled);
        }

        public boolean sameAssignment(Plan other) {
            return this.requests.equals(other.requests) && this.insertions.equals(other.insertions);
        }

        public boolean execute() {
            Map<MeInputPort, Long> reservations = new IdentityHashMap<>();
            for (Insertion insertion : this.insertions) {
                long reserved = reservations.getOrDefault(insertion.port(), 0L);
                if (simulateAdditionalCapacity(insertion.port(), insertion.key(), insertion.amount(), reserved) < insertion.amount()) {
                    return false;
                }
                reservations.put(insertion.port(), reserved + insertion.amount());
            }
            return executePlan(this.insertions);
        }
    }

    /**
     * Routes one AE counter per physical lane as one transaction. A port can
     * appear in more than one lane, but its simulated reservations are shared
     * across the complete assignment and all lanes roll back together.
     */
    public static boolean routeLanes(KeyCounter[] laneInputs,
            List<? extends List<? extends MeInputPort>> lanePorts) {
        if (!validLanes(laneInputs, lanePorts)) {
            return false;
        }

        Assignment assignment = new Assignment();
        return assignment.assignLanes(laneInputs, lanePorts, 0) && executePlan(assignment.plan);
    }

    static Plan lanePlan(KeyCounter[] inputs, List<? extends List<? extends MeInputPort>> lanes) {
        if (!validLanes(inputs, lanes)) return null;
        var requests = normalize(inputs);
        Assignment assignment = new Assignment();
        if (requests == null || !assignment.assignLanes(inputs, lanes, 0)) return null;
        Plan plan = new Plan(requests, assignment.plan);
        if (requests.size() < inputs.length) {
            plan.laneAmounts = java.util.Arrays.stream(inputs).map(input -> input.getFirstEntry().getLongValue()).toList();
        }
        return plan;
    }

    /** Returns the largest whole-copy batch that can be simulated by the ports. */
    public static long maxAcceptedCopies(KeyCounter[] oneCraftInputs,
            List<? extends MeInputPort> ports) {
        if (oneCraftInputs == null || ports == null || ports.isEmpty()) {
            return 0;
        }
        Map<AEKey, Long> requests = normalize(oneCraftInputs);
        if (requests == null || requests.isEmpty()) {
            return 0;
        }
        if (requests.size() == 1) {
            Map.Entry<AEKey, Long> request = requests.entrySet().iterator().next();
            long capacity = 0;
            long probeAmount = request.getKey() instanceof MekanismKey ? Long.MAX_VALUE : Integer.MAX_VALUE;
            for (MeInputPort port : ports) {
                if (port.supports(request.getKey())) {
                    long accepted = Math.max(0, port.insert(request.getKey(), probeAmount, Action.SIMULATE));
                    capacity = accepted > Long.MAX_VALUE - capacity ? Long.MAX_VALUE : capacity + accepted;
                }
            }
            return capacity / request.getValue();
        }
        long upperBound = Long.MAX_VALUE;
        for (Map.Entry<AEKey, Long> request : requests.entrySet()) {
            upperBound = Math.min(upperBound, combinedCapacity(request.getKey(), ports) / request.getValue());
        }
        return largestRoutable(upperBound, copies -> canRoute(scale(oneCraftInputs, copies), ports));
    }

    /** Returns the largest batch accepted by position-sensitive lanes. */
    public static long maxAcceptedLaneCopies(KeyCounter[] oneCraftInputs,
            List<? extends List<? extends MeInputPort>> lanePorts) {
        if (!validLanes(oneCraftInputs, lanePorts)) {
            return 0;
        }
        long upperBound = Long.MAX_VALUE;
        for (int lane = 0; lane < oneCraftInputs.length; lane++) {
            Map<AEKey, Long> requests = normalize(new KeyCounter[] {oneCraftInputs[lane]});
            if (requests == null) {
                return 0;
            }
            Map.Entry<AEKey, Long> request = requests.entrySet().iterator().next();
            upperBound = Math.min(upperBound,
                    combinedCapacity(request.getKey(), lanePorts.get(lane)) / request.getValue());
        }
        return largestRoutable(upperBound, copies -> canRouteLanes(scale(oneCraftInputs, copies), lanePorts));
    }

    /**
     * What all ports together would take of {@code key} if nothing else were routed. Ignoring the
     * other keys can only overestimate, so it bounds the batch size from above.
     */
    private static long combinedCapacity(AEKey key, List<? extends MeInputPort> ports) {
        long capacity = 0;
        for (MeInputPort port : ports) {
            if (port.supports(key)) {
                long accepted = simulateAdditionalCapacity(port, key, Long.MAX_VALUE, 0);
                capacity = accepted > Long.MAX_VALUE - capacity ? Long.MAX_VALUE : capacity + accepted;
            }
        }
        return capacity;
    }

    /**
     * Largest routable count in {@code [0, upperBound]}. Inputs rarely compete for the same port, so
     * the bound itself is usually the answer and the search below is skipped.
     */
    private static long largestRoutable(long upperBound, LongPredicate routable) {
        if (upperBound <= 0) {
            return 0;
        }
        if (routable.test(upperBound)) {
            return upperBound;
        }
        if (upperBound == 1 || !routable.test(1)) {
            return 0;
        }
        long low = 1;
        long high = Math.min(2, upperBound);
        while (high < upperBound && routable.test(high)) {
            low = high;
            high = high > upperBound / 2 ? upperBound : high * 2;
        }
        while (low + 1 < high) {
            long middle = low + (high - low) / 2;
            if (routable.test(middle)) {
                low = middle;
            } else {
                high = middle;
            }
        }
        return low;
    }

    /** One attempt to spread requests over ports. Only simulates; the plan is executed separately. */
    private static final class Assignment {
        private final List<Insertion> plan = new ArrayList<>();
        private final Map<MeInputPort, AEKey> reservedKeys = new IdentityHashMap<>();
        private final Map<MeInputPort, Long> reservedAmounts = new IdentityHashMap<>();
        private int calls = MAX_ASSIGNMENT_CALLS;

        private List<Map.Entry<AEKey, Long>> requests = List.of();
        private List<? extends MeInputPort> ports = List.of();
        /** Capacity per port and request; computed once the straightforward assignment failed. */
        private long[][] capacities;

        boolean assign(Map<AEKey, Long> requested, List<? extends MeInputPort> candidates) {
            this.requests = new ArrayList<>(requested.entrySet());
            this.ports = candidates;
            return assign(0, this.requests.getFirst().getValue(), 0);
        }

        /**
         * Places the rest of one request on the ports from {@code firstPort} on, then the following
         * requests. A port serves one key only, so the order in which a request fills its ports does
         * not matter and each set of ports is tried once.
         */
        private boolean assign(int index, long remaining, int firstPort) {
            if (remaining <= 0) {
                return index + 1 >= this.requests.size()
                        || assign(index + 1, this.requests.get(index + 1).getValue(), 0);
            }
            if (exhausted() || this.capacities != null && !enoughCapacity(index, remaining, firstPort)) {
                return false;
            }
            AEKey key = this.requests.get(index).getKey();
            for (int i = firstPort; i < this.ports.size(); i++) {
                MeInputPort port = this.ports.get(i);
                if (!accepts(port, key) || this.capacities != null && equalsRejectedPort(i, firstPort)) {
                    continue;
                }
                long reserved = reserved(port);
                long accepted = Math.min(remaining, simulateAdditionalCapacity(port, key, remaining, reserved));
                if (accepted <= 0 || reserved > Long.MAX_VALUE - accepted) {
                    continue;
                }
                int planSize = this.plan.size();
                reserve(port, key, reserved, accepted);
                if (assign(index, remaining - accepted, i + 1)) {
                    return true;
                }
                release(port, reserved, planSize);
                if (this.requests.size() == 1) {
                    // Every port was already used as far as it goes.
                    return false;
                }
                if (this.capacities == null) {
                    measureCapacities();
                }
            }
            return false;
        }

        private void measureCapacities() {
            this.capacities = new long[this.ports.size()][this.requests.size()];
            for (int i = 0; i < this.capacities.length; i++) {
                MeInputPort port = this.ports.get(i);
                for (int j = 0; j < this.capacities[i].length; j++) {
                    AEKey key = this.requests.get(j).getKey();
                    this.capacities[i][j] = port.supports(key)
                            ? simulateAdditionalCapacity(port, key, Long.MAX_VALUE, 0) : 0;
                }
            }
        }

        /** Whether the free ports could hold this request and each later one if it had them alone. */
        private boolean enoughCapacity(int index, long remaining, int firstPort) {
            for (int j = index; j < this.requests.size(); j++) {
                long missing = j == index ? remaining : this.requests.get(j).getValue();
                for (int i = j == index ? firstPort : 0; i < this.capacities.length && missing > 0; i++) {
                    if (!this.reservedKeys.containsKey(this.ports.get(i))) {
                        missing -= this.capacities[i][j];
                    }
                }
                if (missing > 0) {
                    return false;
                }
            }
            return true;
        }

        /** A free port that looks exactly like one that just led nowhere leads nowhere either. */
        private boolean equalsRejectedPort(int candidate, int firstPort) {
            for (int i = firstPort; i < candidate; i++) {
                if (!this.reservedKeys.containsKey(this.ports.get(i))
                        && java.util.Arrays.equals(this.capacities[i], this.capacities[candidate])) {
                    return true;
                }
            }
            return false;
        }

        private boolean assignLanes(KeyCounter[] laneInputs,
                List<? extends List<? extends MeInputPort>> lanePorts, int lane) {
            if (lane >= laneInputs.length) {
                return true;
            }
            Map<AEKey, Long> lanesRequests = normalize(new KeyCounter[] {laneInputs[lane]});
            if (lanesRequests == null || lanesRequests.size() != 1) {
                return false;
            }
            Map.Entry<AEKey, Long> request = lanesRequests.entrySet().iterator().next();
            return assignLanePorts(laneInputs, lanePorts, lane, request.getKey(), request.getValue(), 0);
        }

        private boolean assignLanePorts(KeyCounter[] laneInputs, List<? extends List<? extends MeInputPort>> lanePorts,
                int lane, AEKey key, long remaining, int portIndex) {
            if (remaining <= 0) {
                return assignLanes(laneInputs, lanePorts, lane + 1);
            }
            List<? extends MeInputPort> candidates = lanePorts.get(lane);
            if (portIndex >= candidates.size() || exhausted()) {
                return false;
            }
            MeInputPort port = candidates.get(portIndex);
            if (accepts(port, key)) {
                long reserved = reserved(port);
                long maximum = Math.min(remaining, simulateAdditionalCapacity(port, key, remaining, reserved));
                if (maximum > 0) {
                    if (tryLaneAmount(laneInputs, lanePorts, lane, key, remaining, portIndex, reserved, maximum)) {
                        return true;
                    }
                    // Leave as much as possible of a port shared with a later lane.
                    long minimum = remaining - laneCapacity(key, remaining, candidates, portIndex + 1);
                    if (minimum > 0 && minimum < maximum
                            && tryLaneAmount(laneInputs, lanePorts, lane, key, remaining, portIndex, reserved, minimum)) {
                        return true;
                    }
                }
            }
            return assignLanePorts(laneInputs, lanePorts, lane, key, remaining, portIndex + 1);
        }

        private boolean tryLaneAmount(KeyCounter[] laneInputs, List<? extends List<? extends MeInputPort>> lanePorts,
                int lane, AEKey key, long remaining, int portIndex, long reserved, long amount) {
            MeInputPort port = lanePorts.get(lane).get(portIndex);
            int planSize = this.plan.size();
            reserve(port, key, reserved, amount);
            if (assignLanePorts(laneInputs, lanePorts, lane, key, remaining - amount, portIndex + 1)) {
                return true;
            }
            release(port, reserved, planSize);
            return false;
        }

        private long laneCapacity(AEKey key, long requested, List<? extends MeInputPort> candidates, int start) {
            long capacity = 0;
            for (int i = start; i < candidates.size() && capacity < requested; i++) {
                MeInputPort port = candidates.get(i);
                if (accepts(port, key)) {
                    capacity += Math.min(requested - capacity,
                            simulateAdditionalCapacity(port, key, requested - capacity, reserved(port)));
                }
            }
            return capacity;
        }

        private boolean exhausted() {
            return this.plan.size() >= MAX_ASSIGNMENT_STEPS || --this.calls < 0;
        }

        private boolean accepts(MeInputPort port, AEKey key) {
            AEKey reservedKey = this.reservedKeys.get(port);
            return (reservedKey == null || reservedKey.equals(key)) && port.supports(key);
        }

        private long reserved(MeInputPort port) {
            return this.reservedAmounts.getOrDefault(port, 0L);
        }

        private void reserve(MeInputPort port, AEKey key, long reserved, long amount) {
            this.plan.add(new Insertion(port, key, amount));
            this.reservedKeys.put(port, key);
            this.reservedAmounts.put(port, reserved + amount);
        }

        private void release(MeInputPort port, long reserved, int planSize) {
            while (this.plan.size() > planSize) {
                this.plan.removeLast();
            }
            if (reserved == 0) {
                this.reservedKeys.remove(port);
                this.reservedAmounts.remove(port);
            } else {
                this.reservedAmounts.put(port, reserved);
            }
        }
    }

    private static long simulateAdditionalCapacity(MeInputPort port, AEKey key,
            long requested, long alreadyReserved) {
        long numericLimit = key instanceof AEItemKey || key instanceof AEFluidKey
                ? Integer.MAX_VALUE : Long.MAX_VALUE;
        if (requested <= 0 || alreadyReserved < 0 || alreadyReserved >= numericLimit) {
            return 0;
        }
        long offered = requested > numericLimit - alreadyReserved
                ? numericLimit : requested + alreadyReserved;
        long acceptedIncludingReservations = port.insert(key, offered, Action.SIMULATE);
        return Math.max(0L, acceptedIncludingReservations - alreadyReserved);
    }

    private static Map<AEKey, Long> normalize(KeyCounter[] holders) {
        if (holders == null || holders.length == 0) {
            return null;
        }
        Map<AEKey, Long> result = new LinkedHashMap<>();
        try {
            for (KeyCounter holder : holders) {
                // Unordered native ports receive every supplied material. AE alternatives can be
                // resolved to different keys by the CPU without imposing machine recipe semantics.
                if (holder == null || holder.isEmpty()) {
                    return null;
                }
                for (var entry : holder) {
                    if (entry.getKey() == null || entry.getLongValue() <= 0) {
                        return null;
                    }
                    result.merge(entry.getKey(), entry.getLongValue(), Math::addExact);
                }
            }
        } catch (ArithmeticException ignored) {
            return null;
        }
        return result;
    }

    private static boolean canRoute(KeyCounter[] inputs, List<? extends MeInputPort> ports) {
        Map<AEKey, Long> requests = normalize(inputs);
        if (requests == null || requests.isEmpty()) {
            return false;
        }
        return new Assignment().assign(requests, ports);
    }

    private static boolean validLanes(KeyCounter[] inputs, List<? extends List<? extends MeInputPort>> lanePorts) {
        if (inputs == null || lanePorts == null || inputs.length == 0 || inputs.length != lanePorts.size()) {
            return false;
        }
        for (KeyCounter input : inputs) {
            if (input == null || input.size() != 1) {
                return false;
            }
        }
        for (List<? extends MeInputPort> ports : lanePorts) {
            if (ports == null || ports.isEmpty()) {
                return false;
            }
            for (MeInputPort port : ports) {
                if (port == null) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean canRouteLanes(KeyCounter[] inputs,
            List<? extends List<? extends MeInputPort>> lanePorts) {
        if (!validLanes(inputs, lanePorts)) {
            return false;
        }
        return new Assignment().assignLanes(inputs, lanePorts, 0);
    }

    public static KeyCounter[] scale(KeyCounter[] inputs, long copies) {
        KeyCounter[] scaled = new KeyCounter[inputs.length];
        try {
            for (int i = 0; i < inputs.length; i++) {
                KeyCounter counter = new KeyCounter();
                if (inputs[i] == null) {
                    return new KeyCounter[inputs.length];
                }
                for (var entry : inputs[i]) {
                    counter.add(entry.getKey(), Math.multiplyExact(entry.getLongValue(), copies));
                }
                scaled[i] = counter;
            }
            return scaled;
        } catch (ArithmeticException ex) {
            return new KeyCounter[inputs.length];
        }
    }

    /**
     * Executes a fully simulated plan, rolling every touched port back if any real insert falls
     * short. Snapshots are taken lazily, right before the first real insert into each port:
     * planning only simulates, so that is the same state an up-front snapshot would capture, but
     * ports the plan never touches are never copied. Ports may wrap overlapping slots (a grouped port and one of its members),
     * so rollback restores in reverse order and the earliest, untouched snapshot is applied last.
     */
    private static boolean executePlan(List<Insertion> plan) {
        Set<MeInputPort> snapshotted = java.util.Collections.newSetFromMap(new IdentityHashMap<>());
        List<MeInputPort> touchedPorts = new ArrayList<>();
        List<Object> touchedSnapshots = new ArrayList<>();
        int completed = 0;
        try {
            for (Insertion insertion : plan) {
                MeInputPort port = insertion.port();
                if (snapshotted.add(port)) {
                    Object snapshot = port.snapshot();
                    touchedPorts.add(port);
                    touchedSnapshots.add(snapshot);
                }
                if (port.insert(insertion.key(), insertion.amount(), Action.EXECUTE) != insertion.amount()) {
                    break;
                }
                completed++;
            }
        } catch (RuntimeException exception) {
            com.beipuo.mekenergistics.MekEnergistics.LOGGER.debug("Native pattern insertion failed; rolling back", exception);
        }
        if (completed == plan.size()) {
            return true;
        }
        for (int i = touchedPorts.size() - 1; i >= 0; i--) {
            touchedPorts.get(i).restore(touchedSnapshots.get(i));
        }
        return false;
    }

    private record Insertion(MeInputPort port, AEKey key, long amount) {
    }
}
