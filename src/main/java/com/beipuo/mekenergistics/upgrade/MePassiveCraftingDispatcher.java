package com.beipuo.mekenergistics.upgrade;

import appeng.api.config.Actionable;
import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import com.beipuo.mekenergistics.MekEnergistics;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import me.ramidzkh.mekae2.ae2.MekanismKey;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

public final class MePassiveCraftingDispatcher {
    private MePassiveCraftingDispatcher() {
    }

    /** The machine a run works for. */
    public interface Machine {
        /** How many copies of the given single craft the machine can take. */
        long capacity(KeyCounter[] oneCraftInputs);

        /** Everything the machine holds, so that work under way counts as stock. */
        KeyCounter contents();

        /** The chemical one item turns into inside a machine, or null. */
        @Nullable
        GenericStack conversion(AEKey item);

        /** Whether the power for extracting all inputs is available. */
        boolean canPay(KeyCounter[] inputs);

        boolean submit(KeyCounter[] inputs);

        default boolean submit(IPatternDetails pattern, KeyCounter[] inputs) {
            return submit(inputs);
        }

        /** Whether a recipe is running, so that room for a refused pattern will come free. */
        boolean isWorking();

        /** Stock of a product in the network and the machine, in items or buckets. */
        double stock(AEKey product);
    }

    /** Why a pattern was not submitted. */
    private static final class Rejection {
        private MeAutomationStatus status;

        private void because(MeAutomationStatus.Kind kind) {
            this.status = MeAutomationStatus.of(kind);
        }
    }

    /**
     * Submits each scanned pattern as often as the request, the stock target, the machine and the
     * network contents allow.
     */
    public static boolean submitAvailable(List<IPatternDetails> patterns, long copies, Level level,
            MEStorage storage, IActionSource source, Machine machine, MePassiveCraftingSettings settings) {
        settings.beginRun();
        boolean submitted = flushRecoveryBuffer(settings, storage, source);
        int size = patterns.size();
        boolean ranked = settings.order() != MePassiveOrder.ROUND_ROBIN;
        List<IPatternDetails> ordered = settings.order() == MePassiveOrder.LOWEST_STOCK
                ? lowestStockFirst(patterns, machine) : patterns;
        int cursor = settings.patternScanCursor();
        // A ranking only holds when every run starts at the top and can reach the end.
        if (ranked || cursor < 0 || cursor >= size) {
            cursor = 0;
        }
        settings.setPatternScanCursor(cursor);
        KeyCounter contents = settings.hasStockTarget() ? machine.contents() : null;
        int budget = ranked ? size : settings.patternScanBudget();
        long requested = settings.cappedCopies(copies);
        MeAutomationStatus status = null;
        for (int scanned = 0; scanned < budget && scanned < size; scanned++) {
            IPatternDetails pattern = ordered.get(cursor);
            cursor = advance(cursor, size);
            settings.recordPatternScanned();
            long wanted = Math.min(requested, missingCopies(pattern, patterns, contents, machine, storage, source, settings));
            Rejection rejection = new Rejection();
            KeyCounter[] inputs = planUpTo(pattern, wanted, level, storage, source, machine, settings.reserve(), rejection);
            if (inputs == null) {
                settings.recordRejected();
                status = moreImportant(status, rejection.status);
                if (ranked && rejection.status.kind() == MeAutomationStatus.Kind.MACHINE_FULL && machine.isWorking()) {
                    // A pattern further down must not take the room this one is waiting for.
                    cursor = 0;
                    break;
                }
                continue;
            }
            KeyCounter extracted = extract(inputs, storage, source, settings);
            if (extracted == null) {
                settings.recordRestored();
                continue;
            }
            if (machine.submit(pattern, inputs)) {
                // Another pattern may make the same output; it must see this submission.
                contents = contents == null ? null : machine.contents();
                submitted = true;
                settings.recordSubmitted();
                status = MeAutomationStatus.of(MeAutomationStatus.Kind.WORKING);
                if (ranked) {
                    cursor = 0;
                    break;
                }
                continue;
            }
            restoreRemainder(extracted, storage, source, settings);
            settings.recordRestored();
        }
        settings.setPatternScanCursor(cursor);
        settings.setStatus(size == 0 ? MeAutomationStatus.of(MeAutomationStatus.Kind.NO_PATTERNS)
                : status == null ? MeAutomationStatus.of(MeAutomationStatus.Kind.MACHINE_FULL) : status);
        logRunMetrics(settings);
        return submitted;
    }

    private static MeAutomationStatus moreImportant(MeAutomationStatus first, MeAutomationStatus second) {
        return first == null || second.kind().ordinal() > first.kind().ordinal() ? second : first;
    }

    /** Patterns by how little of their main output is in stock; patterns without one come last. */
    private static List<IPatternDetails> lowestStockFirst(List<IPatternDetails> patterns, Machine machine) {
        record Ranked(IPatternDetails pattern, double stock) {
        }
        return patterns.stream()
                .map(pattern -> new Ranked(pattern, pattern.getOutputs().isEmpty() ? Double.MAX_VALUE
                        : machine.stock(pattern.getOutputs().getFirst().what())))
                .sorted(Comparator.comparingDouble(Ranked::stock))
                .map(Ranked::pattern)
                .toList();
    }

    private static int advance(int cursor, int size) {
        return size <= 0 ? 0 : (cursor + 1) % size;
    }

    /**
     * Returns the extracted inputs to the network. Anything the network cannot accept right now is
     * persisted into the durable recovery buffer instead of being silently dropped.
     */
    private static void restoreRemainder(KeyCounter extracted, MEStorage storage, IActionSource source,
            MePassiveCraftingSettings settings) {
        for (var entry : extracted) {
            long amount = entry.getLongValue();
            if (amount <= 0) {
                continue;
            }
            long inserted = storage.insert(entry.getKey(), amount, Actionable.MODULATE, source);
            long remainder = amount - inserted;
            if (remainder > 0) {
                settings.bufferRemainder(entry.getKey(), remainder);
            }
        }
    }

    /** Retries the durable recovery buffer first; returns true when any buffered remainder was returned. */
    private static boolean flushRecoveryBuffer(MePassiveCraftingSettings settings, MEStorage storage,
            IActionSource source) {
        boolean changed = false;
        for (MePassiveCraftingSettings.RecoveryEntry entry : settings.drainRecoveryBuffer()) {
            long amount = entry.amount();
            if (amount <= 0) {
                continue;
            }
            long inserted = storage.insert(entry.key(), amount, Actionable.MODULATE, source);
            changed |= inserted > 0;
            if (inserted >= amount) {
                settings.recordBufferFlush();
            } else {
                settings.bufferRemainder(entry.key(), amount - inserted);
            }
        }
        return changed;
    }

    private static void logRunMetrics(MePassiveCraftingSettings settings) {
        MekEnergistics.LOGGER.debug(
                "Passive crafting run: scanned={}, rejected={}, restored={}, submitted={}, bufferFlushes={}",
                settings.patternsScanned(), settings.patternsRejected(), settings.patternsRestored(),
                settings.patternsSubmitted(), settings.bufferFlushes());
    }

    private static long missingCopies(IPatternDetails pattern, List<IPatternDetails> patterns, KeyCounter contents,
            Machine machine, MEStorage storage, IActionSource source, MePassiveCraftingSettings settings) {
        if (contents == null || pattern.getOutputs().isEmpty()) {
            return Long.MAX_VALUE;
        }
        GenericStack output = pattern.getOutputs().getFirst();
        long stored = storage.extract(output.what(), settings.stockHigh(), Actionable.SIMULATE, source);
        long underWay = contents.get(output.what());
        // Other patterns may be making the same output from different ingredients.
        for (IPatternDetails other : patterns) {
            GenericStack made = other.getOutputs().isEmpty() ? null : other.getOutputs().getFirst();
            if (made != null && made.what().equals(output.what())) {
                underWay = saturatedAdd(underWay,
                        saturatedMultiply(copiesInMachine(other, contents, machine), made.amount()));
            }
        }
        return settings.copiesUntilStocked(output.what(), saturatedAdd(stored, underWay), output.amount());
    }

    /**
     * Crafts whose ingredients the machine already holds. Two things happen to ingredients before the
     * output appears: items can turn into a chemical, and some recipes use their chemical up gradually.
     * Both are counted in units of that chemical, and a partly used share counts as a whole one.
     */
    private static long copiesInMachine(IPatternDetails pattern, KeyCounter contents, Machine machine) {
        long copies = Long.MAX_VALUE;
        for (IPatternDetails.IInput input : pattern.getInputs()) {
            if (input == null || input.getMultiplier() <= 0) continue;
            long held = 0;
            long chemical = 0;
            long perItem = 1;
            for (GenericStack possible : input.getPossibleInputs()) {
                if (possible == null || possible.what() == null) continue;
                AEKey key = possible.what();
                long amount = contents.get(key);
                GenericStack conversion = machine.conversion(key);
                if (key instanceof MekanismKey) {
                    chemical = saturatedAdd(chemical, amount);
                } else if (conversion != null && conversion.amount() > 0) {
                    perItem = conversion.amount();
                    chemical = saturatedAdd(chemical, contents.get(conversion.what()));
                    held = saturatedAdd(held, saturatedMultiply(amount, perItem));
                } else {
                    held = saturatedAdd(held, amount);
                }
            }
            long perCopy = saturatedMultiply(input.getMultiplier(), perItem);
            long total = saturatedAdd(held, chemical);
            copies = Math.min(copies, total / perCopy + (chemical > 0 && total % perCopy != 0 ? 1 : 0));
        }
        return copies == Long.MAX_VALUE ? 0 : copies;
    }

    private static long saturatedAdd(long first, long second) {
        return first > Long.MAX_VALUE - second ? Long.MAX_VALUE : first + second;
    }

    private static long saturatedMultiply(long first, long second) {
        return first > 0 && second > Long.MAX_VALUE / first ? Long.MAX_VALUE : first * second;
    }

    /**
     * Plans as many copies as possible, at most {@code copies}; null, with the reason in
     * {@code rejection}, when not even one is.
     */
    private static KeyCounter[] planUpTo(IPatternDetails pattern, long copies, Level level,
            MEStorage storage, IActionSource source, Machine machine, long reserve, Rejection rejection) {
        if (copies < 1) {
            rejection.because(MeAutomationStatus.Kind.STOCKED);
            return null;
        }
        KeyCounter[] best = payablePlan(pattern, 1, level, storage, source, machine, reserve, rejection);
        if (best == null) return null;
        long limit = Math.min(copies, machine.capacity(best));
        if (limit < 1) {
            rejection.because(MeAutomationStatus.Kind.MACHINE_FULL);
            return null;
        }
        if (limit == 1) return best;
        KeyCounter[] all = payablePlan(pattern, limit, level, storage, source, machine, reserve, rejection);
        if (all != null) return all;
        long possible = 1;
        long impossible = limit;
        while (impossible - possible > 1) {
            long middle = possible + (impossible - possible) / 2;
            KeyCounter[] candidate = payablePlan(pattern, middle, level, storage, source, machine, reserve, rejection);
            if (candidate == null) {
                impossible = middle;
            } else {
                possible = middle;
                best = candidate;
            }
        }
        return best;
    }

    private static KeyCounter[] payablePlan(IPatternDetails pattern, long copies, Level level,
            MEStorage storage, IActionSource source, Machine machine, long reserve, Rejection rejection) {
        KeyCounter[] inputs = plan(pattern, copies, level, storage, source, reserve, rejection);
        if (inputs != null && !machine.canPay(inputs)) {
            rejection.because(MeAutomationStatus.Kind.NO_POWER);
            return null;
        }
        return inputs;
    }

    /** Fills every input with a single key, because machine inputs refuse a mix of substitutes. */
    private static KeyCounter[] plan(IPatternDetails pattern, long copies, Level level,
            MEStorage storage, IActionSource source, long reserve, Rejection rejection) {
        Map<AEKey, Long> reserved = new HashMap<>();
        IPatternDetails.IInput[] patternInputs = pattern.getInputs();
        KeyCounter[] result = new KeyCounter[patternInputs.length];
        for (int index = 0; index < patternInputs.length; index++) {
            result[index] = new KeyCounter();
            IPatternDetails.IInput input = patternInputs[index];
            if (input == null) continue;
            long required;
            try { required = Math.multiplyExact(input.getMultiplier(), copies); }
            catch (ArithmeticException ignored) {
                rejection.because(MeAutomationStatus.Kind.MACHINE_FULL);
                return null;
            }
            MeAutomationStatus shortage = null;
            for (GenericStack possible : input.getPossibleInputs()) {
                if (possible == null || possible.what() == null || !input.isValid(possible.what(), level)) continue;
                AEKey key = possible.what();
                // Ask only for what this plan needs; an unbounded request walks every storage cell.
                long alreadyReserved = reserved.getOrDefault(key, 0L);
                long wanted = saturatedAdd(saturatedAdd(required, alreadyReserved), reserve);
                long available = storage.extract(key, wanted, Actionable.SIMULATE, source);
                long usable = available - alreadyReserved;
                if (usable - reserve >= required) {
                    result[index].add(key, required);
                    reserved.merge(key, required, Long::sum);
                    required = 0;
                    break;
                }
                if (shortage == null) {
                    // The first substitute is the one the player encoded.
                    shortage = usable >= required
                            ? MeAutomationStatus.of(MeAutomationStatus.Kind.RESERVED, key, reserve)
                            : MeAutomationStatus.of(MeAutomationStatus.Kind.MISSING, key, required - Math.max(0, usable));
                }
            }
            if (required != 0) {
                rejection.status = shortage == null ? MeAutomationStatus.of(MeAutomationStatus.Kind.NO_PATTERNS) : shortage;
                return null;
            }
        }
        return result;
    }

    private static KeyCounter extract(KeyCounter[] inputs, MEStorage storage, IActionSource source,
            MePassiveCraftingSettings settings) {
        KeyCounter extracted = new KeyCounter();
        for (KeyCounter input : inputs) for (var entry : input) {
            long amount = storage.extract(entry.getKey(), entry.getLongValue(), Actionable.MODULATE, source);
            if (amount > 0) extracted.add(entry.getKey(), amount);
            if (amount != entry.getLongValue()) {
                restoreRemainder(extracted, storage, source, settings);
                return null;
            }
        }
        return extracted;
    }
}
