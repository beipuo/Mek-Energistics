package com.beipuo.mekenergistics.blockentity.support.io;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import com.beipuo.mekenergistics.testfixture.FakeInputPort;
import com.beipuo.mekenergistics.testfixture.FakeKey;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import mekanism.api.Action;
import org.junit.jupiter.api.Test;

/**
 * How a machine declares where a pattern's ingredients may go. Around seventy machines build their
 * layout through these two factories, and a machine that ends up with an empty layout can never
 * accept a pattern again — silently, since nothing throws.
 *
 * <p>The two halves are mutually exclusive: unordered ports let the router put any ingredient in any
 * matching port, lanes pin each ingredient to a position. Routing and capacity must always pick the
 * same half, or the scheduler is told a batch fits and then has it refused.
 */
class MeInputLayoutTest {
    private static final AEKey IRON = new FakeKey("iron");

    private static KeyCounter[] request(long amount) {
        KeyCounter counter = new KeyCounter();
        counter.add(IRON, amount);
        return new KeyCounter[] {counter};
    }

    @Test
    void aLayoutCannotBeUnorderedAndLaneBasedAtOnce() {
        List<FakeInputPort> ports = List.of(new FakeInputPort(IRON, 64));

        assertThrows(IllegalArgumentException.class,
                () -> new MeInputLayout(ports, List.of(ports), Set::of),
                "the router would have to guess which half to use");
    }

    @Test
    void aMissingOrEmptyPortListCollapsesToTheEmptyLayout() {
        assertSame(MeInputLayout.empty(), MeInputLayout.unordered(null));
        assertSame(MeInputLayout.empty(), MeInputLayout.unordered(List.of()));
        assertSame(MeInputLayout.empty(), MeInputLayout.lanes(null));
        assertSame(MeInputLayout.empty(), MeInputLayout.lanes(List.of()));
    }

    @Test
    void anEmptyLayoutRefusesEverythingAndPromisesNothing() {
        // These two have to agree: a layout that advertised capacity while refusing to route would
        // leave the batching scheduler retrying the same pattern forever.
        assertTrue(MeInputLayout.empty().isEmpty());
        assertFalse(MeInputLayout.empty().route(request(1)), "an empty layout accepts nothing");
        assertEquals(0, MeInputLayout.empty().maxAcceptedCopies(request(1)),
                "and must not promise room it does not have");
    }

    @Test
    void anUnorderedLayoutRoutesAndSizesThroughItsPorts() {
        FakeInputPort port = new FakeInputPort(IRON, 64);
        MeInputLayout layout = MeInputLayout.unordered(List.of(port));

        assertFalse(layout.isEmpty());
        assertEquals(64, layout.maxAcceptedCopies(request(1)));
        assertTrue(layout.route(request(10)));
        assertEquals(10, port.amount());
    }

    @Test
    void aPatternMayLeaveOutOnlyTheLaneThatIsSupplied() {
        AEKey cobblestone = new FakeKey("cobblestone");
        FakeInputPort main = new FakeInputPort(IRON, 64);
        FakeInputPort extra = new FakeInputPort(cobblestone, 64);
        for (List<List<FakeInputPort>> lanes : List.of(List.of(List.of(main), List.of(extra)), List.of(List.of(extra), List.of(main)))) {
            MeInputLayout layout = MeInputLayout.lanes(lanes);
            assertEquals(0, layout.maxAcceptedCopies(request(1)), "without the interface every lane needs an input");
            assertFalse(layout.withSupply(() -> Set.of(new FakeKey("dirt"))).route(request(1)), "nothing supplies the other lane");

            MeInputLayout supplied = layout.withSupply(() -> Set.of(cobblestone));
            main.setAmount(0);
            assertEquals(64, supplied.maxAcceptedCopies(request(1)));
            assertTrue(supplied.route(request(10)));
            assertEquals(10, main.amount());
            assertEquals(0, extra.amount());
        }
    }

    @Test
    void oneSuppliedKeyStandsInForOneLaneOnly() {
        AEKey fluid = new FakeKey("fluid");
        List<List<FakeInputPort>> lanes = List.of(List.of(new FakeInputPort(IRON, 64)),
                List.of(new FakeInputPort(fluid, 64)), List.of(new FakeInputPort(fluid, 64)));
        MeInputLayout layout = MeInputLayout.lanes(lanes).withSupply(() -> Set.of(fluid));
        assertEquals(0, layout.maxAcceptedCopies(request(1)));
        assertFalse(layout.hasLanesFor(request(1)));

        KeyCounter second = new KeyCounter();
        second.add(fluid, 1);
        KeyCounter[] twoInputs = {request(1)[0], second};
        assertTrue(layout.hasLanesFor(twoInputs));
        assertTrue(layout.route(twoInputs));
    }

    @Test
    void besidePatternsTheInterfaceKeepsHalfTheInputFree() {
        FakeInputPort port = new FakeInputPort(IRON, 64);
        MeInputLayout layout = MeInputLayout.unordered(List.of(port));
        assertEquals(16, layout.supply(IRON, 100, 16, Set.of(), Action.SIMULATE));
        assertEquals(32, layout.supply(IRON, 100, 100, Set.of(), Action.EXECUTE));
        assertEquals(0, layout.supply(IRON, 100, 100, Set.of(), Action.EXECUTE));
        port.setAmount(40);
        assertEquals(0, layout.supply(IRON, 100, 100, Set.of(), Action.EXECUTE), "a pattern may go past the half");
        assertEquals(24, layout.supply(IRON, 100, 100, null, Action.EXECUTE), "the interface alone fills it up");
    }

    @Test
    void capacitySizingIsNotClampedToOneMillionCopies() {
        FakeInputPort port = new FakeInputPort(IRON, 2_000_000);
        MeInputLayout layout = MeInputLayout.unordered(List.of(port));

        assertEquals(2_000_000, layout.maxAcceptedCopies(request(1)));
    }

    @Test
    void aLaneLayoutRoutesAndSizesThroughItsLanes() {
        FakeInputPort first = new FakeInputPort(IRON, 8);
        FakeInputPort second = new FakeInputPort(IRON, 8);
        MeInputLayout layout = MeInputLayout.lanes(List.of(List.of(first), List.of(second)));

        assertFalse(layout.isEmpty());

        KeyCounter left = new KeyCounter();
        left.add(IRON, 3);
        KeyCounter right = new KeyCounter();
        right.add(IRON, 5);
        assertTrue(layout.route(new KeyCounter[] {left, right}));

        assertEquals(3, first.amount(), "each lane takes its own share");
        assertEquals(5, second.amount());
    }

    @Test
    void anInterfaceResourceCanEnterAnyCompatibleLane() {
        FakeInputPort first = new FakeInputPort(new FakeKey("gold"), 8);
        FakeInputPort second = new FakeInputPort(IRON, 8);
        MeInputLayout layout = MeInputLayout.lanes(List.of(List.of(first), List.of(second)));

        assertEquals(6, layout.supply(IRON, 6, 6, null, Action.SIMULATE));
        assertEquals(6, layout.supply(IRON, 6, 6, null, Action.EXECUTE));
        assertEquals(0, first.amount());
        assertEquals(6, second.amount());
    }

    @Test
    void aPortSharedByLanesIsOnlyCountedOnceForInterfaceStocking() {
        FakeInputPort shared = new FakeInputPort(IRON, 8);
        MeInputLayout layout = MeInputLayout.lanes(List.of(List.of(shared), List.of(shared)));

        assertEquals(8, layout.supply(IRON, 16, 16, null, Action.SIMULATE));
    }

    @Test
    void whicheverHalfIsPopulatedIsUsedByBothRoutingAndSizing() {
        FakeInputPort port = new FakeInputPort(IRON, 12);

        MeInputLayout unordered = MeInputLayout.unordered(List.of(port));
        long unorderedEstimate = unordered.maxAcceptedCopies(request(1));
        assertTrue(unordered.route(request(unorderedEstimate)),
                "the unordered estimate must be honoured by the unordered route");

        FakeInputPort lanePort = new FakeInputPort(IRON, 12);
        MeInputLayout laneBased = MeInputLayout.lanes(List.of(List.of(lanePort)));
        long laneEstimate = laneBased.maxAcceptedCopies(request(1));
        assertTrue(laneBased.route(request(laneEstimate)),
                "the lane estimate must be honoured by the lane route");
    }

    @Test
    void theLayoutKeepsItsOwnCopyOfThePortsItWasGiven() {
        List<FakeInputPort> mutable = new ArrayList<>();
        mutable.add(new FakeInputPort(IRON, 64));
        MeInputLayout layout = MeInputLayout.unordered(mutable);

        mutable.clear();

        assertFalse(layout.isEmpty(), "a machine's layout must not change under it");
        assertEquals(64, layout.maxAcceptedCopies(request(1)));
    }
}
