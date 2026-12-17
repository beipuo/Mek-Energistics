package com.beipuo.mekenergistics.upgrade;

import appeng.api.config.Actionable;
import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import com.beipuo.mekenergistics.MekEnergistics;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import me.ramidzkh.mekae2.ae2.MekanismKey;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

public final class MePassiveCraftingDispatcher {
    private MePassiveCraftingDispatcher() {
    }

    public static boolean submitAvailable(List<IPatternDetails> patterns, long copies, Level level,
            MEStorage storage, IActionSource source, Predicate<KeyCounter[]> submitter,
            MePassiveCraftingSettings settings) {
        return submitAvailable(patterns, copies, level, storage, source, new Machine() {
            @Override public long capacity(KeyCounter[] oneCraftInputs) { return Long.MAX_VALUE; }
            @Override public KeyCounter contents() { return new KeyCounter(); }
            @Override public GenericStack conversion(AEKey item) { return null; }
            @Override public boolean canPay(KeyCounter[] inputs) { return true; }
            @Override public boolean submit(KeyCounter[] inputs) { return submitter.test(inputs); }
        }, settings);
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
        int cursor = settings.patternScanCursor();
        if (cursor < 0 || cursor >= size) {
            cursor = 0;
        }
        settings.setPatternScanCursor(cursor);
        KeyCounter contents = settings.hasStockTarget() ? machine.contents() : null;
        int budget = settings.patternScanBudget();
        long requested = settings.cappedCopies(copies);
        int cursorSteps = 0;
        for (int scanned = 0; scanned < budget && cursorSteps < size; scanned++) {
            cursorSteps++;
            IPatternDetails pattern = patterns.get(cursor);
            settings.recordPatternScanned();
            long wanted = Math.min(requested, missingCopies(pattern, patterns, contents, machine, storage, source, settings));
            KeyCounter[] inputs = planUpTo(pattern, wanted, level, storage, source, machine);
            if (inputs == null) {
                settings.recordRejected();
                cursor = advance(cursor, size);
                continue;
            }
            KeyCounter extracted = extract(inputs, storage, source, settings);
            if (extracted == null) {
                settings.recordRestored();
                cursor = advance(cursor, size);
                continue;
            }
            if (machine.submit(inputs)) {
                // Another pattern may make the same output; it must see this submission.
                contents = contents == null ? null : machine.contents();
                submitted = true;
                settings.recordSubmitted();
                cursor = advance(cursor, size);
                continue;
            }
            restoreRemainder(extracted, storage, source, settings);
            settings.recordRestored();
            cursor = advance(cursor, size);
        }
        settings.setPatternScanCursor(cursor);
        logRunMetrics(settings);
        return submitted;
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

    /** Plans as many copies as possible, at most {@code copies}; null when not even one is. */
    private static KeyCounter[] planUpTo(IPatternDetails pattern, long copies, Level level,
            MEStorage storage, IActionSource source, Machine machine) {
        KeyCounter[] best = copies < 1 ? null : payablePlan(pattern, 1, level, storage, source, machine);
        if (best == null) return null;
        long limit = Math.min(copies, machine.capacity(best));
        if (limit < 1) return null;
        if (limit == 1) return best;
        KeyCounter[] all = payablePlan(pattern, limit, level, storage, source, machine);
        if (all != null) return all;
        long possible = 1;
        long impossible = limit;
        while (impossible - possible > 1) {
            long middle = possible + (impossible - possible) / 2;
            KeyCounter[] candidate = payablePlan(pattern, middle, level, storage, source, machine);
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
            MEStorage storage, IActionSource source, Machine machine) {
        KeyCounter[] inputs = plan(pattern, copies, level, storage, source);
        return inputs != null && machine.canPay(inputs) ? inputs : null;
    }

    /** Fills every input with a single key, because machine inputs refuse a mix of substitutes. */
    private static KeyCounter[] plan(IPatternDetails pattern, long copies, Level level,
            MEStorage storage, IActionSource source) {
        if (copies < 1) return null;
        Map<AEKey, Long> reserved = new HashMap<>();
        IPatternDetails.IInput[] patternInputs = pattern.getInputs();
        KeyCounter[] result = new KeyCounter[patternInputs.length];
        for (int index = 0; index < patternInputs.length; index++) {
            result[index] = new KeyCounter();
            IPatternDetails.IInput input = patternInputs[index];
            if (input == null) continue;
            long required;
            try { required = Math.multiplyExact(input.getMultiplier(), copies); }
            catch (ArithmeticException ignored) { return null; }
            for (GenericStack possible : input.getPossibleInputs()) {
                if (possible == null || possible.what() == null || !input.isValid(possible.what(), level)) continue;
                AEKey key = possible.what();
                // Ask only for what this plan needs; an unbounded request walks every storage cell.
                long alreadyReserved = reserved.getOrDefault(key, 0L);
                long wanted = required > Long.MAX_VALUE - alreadyReserved ? Long.MAX_VALUE : required + alreadyReserved;
                long available = storage.extract(key, wanted, Actionable.SIMULATE, source);
                if (available - alreadyReserved >= required) {
                    result[index].add(key, required);
                    reserved.merge(key, required, Long::sum);
                    required = 0;
                    break;
                }
            }
            if (required != 0) return null;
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
