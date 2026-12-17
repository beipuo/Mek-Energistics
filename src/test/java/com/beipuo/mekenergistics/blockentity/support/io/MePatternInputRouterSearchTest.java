package com.beipuo.mekenergistics.blockentity.support.io;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import com.beipuo.mekenergistics.testfixture.FakeKey;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import mekanism.api.Action;
import org.junit.jupiter.api.Test;

/** Compares the pruned port search with an exhaustive one. */
class MePatternInputRouterSearchTest {
    private static final AEKey[] KEYS = {new FakeKey("a"), new FakeKey("b"), new FakeKey("c")};

    @Test
    void findsExactlyTheBatchesAnExhaustiveSearchFinds() {
        Random random = new Random(20261217);
        for (int round = 0; round < 4000; round++) {
            int keys = 2 + random.nextInt(2);
            long[] amounts = new long[keys];
            for (int i = 0; i < keys; i++) amounts[i] = 1 + random.nextInt(4);
            List<Port> ports = new ArrayList<>();
            int portCount = 1 + random.nextInt(6);
            for (int i = 0; i < portCount; i++) {
                long[] capacity = new long[keys];
                for (int j = 0; j < keys; j++) capacity[j] = random.nextInt(4) == 0 ? 0 : random.nextInt(3) * 4L + 1;
                ports.add(new Port(capacity));
            }
            long expected = 0;
            while (feasible(ports, amounts, expected + 1, new long[keys], 0)) expected++;

            assertEquals(expected, MePatternInputRouter.maxAcceptedCopies(craft(amounts, 1), ports), "round " + round);
            assertTrue(ports.stream().allMatch(port -> port.stored == 0), "probing changed a port");
            if (expected > 0) {
                assertTrue(MePatternInputRouter.route(craft(amounts, expected), ports), "round " + round);
                for (int j = 0; j < keys; j++) {
                    int key = j;
                    assertEquals(amounts[j] * expected,
                            ports.stream().filter(port -> port.key == KEYS[key]).mapToLong(port -> port.stored).sum());
                }
            }
        }
    }

    @Test
    void contendedPortsAreNotSearchedInEveryOrder() {
        List<Port> ports = new ArrayList<>();
        for (int i = 0; i < 18; i++) ports.add(new Port(new long[] {4096, 4096}));
        assertEquals(13 * 4096L / 3, MePatternInputRouter.maxAcceptedCopies(craft(new long[] {1, 3}, 1), ports));
        long simulations = ports.stream().mapToLong(port -> port.simulations).sum();
        assertTrue(simulations < 5_000, "took " + simulations + " simulations");
    }

    private static boolean feasible(List<Port> ports, long[] amounts, long copies, long[] given, int index) {
        if (index == ports.size()) {
            for (int j = 0; j < amounts.length; j++) if (given[j] < amounts[j] * copies) return false;
            return true;
        }
        for (int j = 0; j < amounts.length; j++) {
            given[j] += ports.get(index).capacity[j];
            boolean found = feasible(ports, amounts, copies, given, index + 1);
            given[j] -= ports.get(index).capacity[j];
            if (found) return true;
        }
        return false;
    }

    private static KeyCounter[] craft(long[] amounts, long copies) {
        KeyCounter[] inputs = new KeyCounter[amounts.length];
        for (int i = 0; i < amounts.length; i++) {
            inputs[i] = new KeyCounter();
            inputs[i].add(KEYS[i], amounts[i] * copies);
        }
        return inputs;
    }

    /** Accepts several keys, but holds only one at a time, like a machine slot. */
    private static final class Port implements MeInputPort {
        private final long[] capacity;
        private AEKey key;
        private long stored;
        private long simulations;

        private Port(long[] capacity) {
            this.capacity = capacity;
        }

        @Override
        public boolean supports(AEKey key) {
            return capacityOf(key) > 0;
        }

        private long capacityOf(AEKey key) {
            for (int i = 0; i < this.capacity.length; i++) if (KEYS[i] == key) return this.capacity[i];
            return 0;
        }

        @Override
        public long insert(AEKey key, long amount, Action action) {
            if (this.stored > 0 && this.key != key) return 0;
            long accepted = Math.min(amount, capacityOf(key) - this.stored);
            if (action.execute()) {
                this.key = key;
                this.stored += accepted;
            } else {
                this.simulations++;
            }
            return accepted;
        }

        @Override
        public Object snapshot() {
            return Map.entry(this.stored, this.key == null ? KEYS[0] : this.key);
        }

        @Override
        public void restore(Object snapshot) {
            this.stored = (long) ((Map.Entry<?, ?>) snapshot).getKey();
        }
    }
}
