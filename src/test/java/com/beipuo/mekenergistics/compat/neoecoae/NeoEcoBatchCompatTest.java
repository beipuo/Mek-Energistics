package com.beipuo.mekenergistics.compat.neoecoae;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import com.beipuo.mekenergistics.testfixture.FakeKey;
import org.junit.jupiter.api.Test;

class NeoEcoBatchCompatTest {
    private static final AEKey INPUT = new FakeKey("input");
    private static final AEKey SECONDARY = new FakeKey("secondary");

    @Test
    void fullInputValidationPreservesMultipleKeysAndMultipliers() {
        KeyCounter first = new KeyCounter();
        first.add(INPUT, 2);
        first.add(SECONDARY, 3);
        KeyCounter second = new KeyCounter();
        second.add(INPUT, 5);

        KeyCounter[] prototype = new KeyCounter[] {first, second};
        KeyCounter expectedFirst = new KeyCounter();
        expectedFirst.add(INPUT, 8);
        expectedFirst.add(SECONDARY, 12);
        KeyCounter expectedSecond = new KeyCounter();
        expectedSecond.add(INPUT, 20);
        assertTrue(NeoEcoBatchCompat.sameInputs(
                NeoEcoBatchCompat.scale(prototype, 4), new KeyCounter[] {expectedFirst, expectedSecond}));
        assertFalse(NeoEcoBatchCompat.sameInputs(
                NeoEcoBatchCompat.scale(prototype, 4), new KeyCounter[] {first, second}));
    }

    @Test
    void rejectsOverflowingScales() {
        assertNull(NeoEcoBatchCompat.scale(inputs(Long.MAX_VALUE), 2));
    }

    private static KeyCounter[] inputs(long amount) {
        KeyCounter counter = new KeyCounter();
        counter.add(INPUT, amount);
        return new KeyCounter[] {counter};
    }
}
