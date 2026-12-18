package com.beipuo.mekenergistics.blockentity.support;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import com.beipuo.mekenergistics.blockentity.support.io.MeInputLayout;
import com.beipuo.mekenergistics.blockentity.support.io.MePatternInputRouter;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import org.jetbrains.annotations.Nullable;

/** Remembers only assignments whose complete declared output was actually returned. */
final class MeConfirmedDispatchCache {
    private static final int MAX_PATTERNS = 64;
    private final Map<AEKey, MePatternInputRouter.Plan> confirmed = new LinkedHashMap<>(16, 0.75F, true);
    private MeInputLayout layout;
    private Pending pending;

    private record Pending(AEKey definition, MePatternInputRouter.Plan plan, Map<AEKey, Long> remaining) {
    }

    boolean route(MeInputLayout layout, @Nullable IPatternDetails pattern, KeyCounter[] inputs, boolean outputEmpty) {
        if (this.layout != layout) {
            clear();
            this.layout = layout;
        }
        if (!layout.supportsReusablePlan() || pattern == null) {
            boolean accepted = layout.route(inputs);
            if (accepted) {
                this.pending = null;
            }
            return accepted;
        }
        AEKey definition = pattern.getDefinition();
        boolean isolated = this.pending == null && outputEmpty && layout.holdsOnlySupplied();
        MePatternInputRouter.Plan confirmedPlan = this.confirmed.get(definition);
        MePatternInputRouter.Plan plan = confirmedPlan == null ? null : confirmedPlan.forInputs(inputs);
        boolean cached = plan != null;
        if (!cached || !plan.execute()) {
            if (cached) {
                this.confirmed.remove(definition);
            }
            plan = layout.plan(inputs);
            if (plan == null || !plan.execute()) {
                return false;
            }
        }
        boolean samePending = this.pending != null && this.pending.definition().equals(definition)
                && this.pending.plan().sameAssignment(plan);
        Map<AEKey, Long> expected = isolated || samePending ? expectedOutputs(pattern, inputs) : Map.of();
        if (samePending && !expected.isEmpty()) {
            try {
                expected.forEach((key, amount) -> this.pending.remaining().merge(key, amount, Math::addExact));
            } catch (ArithmeticException ignored) {
                this.pending = null;
            }
        } else {
            // Different accepted jobs make later outputs ambiguous, so they cannot confirm a plan.
            this.pending = isolated && !expected.isEmpty() ? new Pending(definition, plan, expected) : null;
        }
        return true;
    }

    void returned(AEKey key, long amount) {
        if (this.pending == null || amount <= 0) {
            return;
        }
        Long remaining = this.pending.remaining().get(key);
        if (remaining == null || amount > remaining) {
            this.confirmed.remove(this.pending.definition());
            this.pending = null;
            return;
        }
        if (amount == remaining) {
            this.pending.remaining().remove(key);
        } else {
            this.pending.remaining().put(key, remaining - amount);
        }
    }

    void finish() {
        if (this.pending != null && !this.layout.supportsReusablePlan()) {
            this.pending = null;
        }
        if (this.pending != null && this.pending.remaining().isEmpty()) {
            this.confirmed.put(this.pending.definition(), this.pending.plan());
            if (this.confirmed.size() > MAX_PATTERNS) {
                this.confirmed.remove(this.confirmed.keySet().iterator().next());
            }
            this.pending = null;
        }
    }

    void clear() {
        this.confirmed.clear();
        this.pending = null;
        this.layout = null;
    }

    private static Map<AEKey, Long> expectedOutputs(IPatternDetails pattern, KeyCounter[] inputs) {
        try {
            SmartPatternRequest request = SmartPatternRequest.create(pattern, inputs);
            if (request == null) {
                return Map.of();
            }
            Map<AEKey, Long> outputs = new HashMap<>();
            for (GenericStack output : pattern.getOutputs()) {
                if (output.what() == null || output.amount() <= 0) {
                    return Map.of();
                }
                outputs.merge(output.what(), Math.multiplyExact(output.amount(), request.remaining()), Math::addExact);
            }
            return outputs;
        } catch (RuntimeException ignored) {
            // An addon's pattern metadata must not make an already committed native insertion fail.
            return Map.of();
        }
    }
}
