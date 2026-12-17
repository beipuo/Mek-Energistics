package com.beipuo.mekenergistics.crafting;

import appeng.api.config.Actionable;
import appeng.api.config.PowerMultiplier;
import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.networking.energy.IEnergyService;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.crafting.execution.CraftingCpuHelper;
import appeng.crafting.execution.ExecutingCraftingJob;
import appeng.crafting.inv.ListCraftingInventory;
import com.beipuo.mekenergistics.MekEnergistics;
import com.beipuo.mekenergistics.blockentity.api.MeAeSupportOwner;
import com.beipuo.mekenergistics.mixin.ae2.CraftingTaskProgressAccessor;
import com.beipuo.mekenergistics.mixin.ae2.ElapsedTimeTrackerAccessor;
import com.beipuo.mekenergistics.mixin.ae2.ExecutingCraftingJobAccessor;
import java.util.ArrayList;
import java.util.List;
import org.jetbrains.annotations.Nullable;

/** Batches already-planned AE2 tasks without changing pattern planning granularity. */
public final class MeCraftingCpuBatching {

    private static final double POWER_EPSILON = 0.01;

    private MeCraftingCpuBatching() {
    }

    public static boolean pushPattern(ICraftingProvider provider, IPatternDetails details,
            KeyCounter[] baseInputs, ListCraftingInventory inventory, ExecutingCraftingJob job,
            IEnergyService energyService, PatternPusher pusher) {
        if (!(provider instanceof MeAeSupportOwner owner)
                || !owner.isSmartPatternMultiplicationEnabled()) {
            return pusher.push(provider, details, baseInputs);
        }

        ExecutingCraftingJobAccessor jobAccess = (ExecutingCraftingJobAccessor) job;
        // Native AE2 CPUs can submit the whole extractable task balance to the persistent smart queue.
        // Immediate physical capacity is only an admission limit for counted third-party provider APIs.
        Batch batch = jobAccess != null
                && jobAccess.mekenergistics$getTasks().get(details) instanceof CraftingTaskProgressAccessor progress
                        ? prepareBatch(details, baseInputs, inventory, progress, energyService,
                                CraftingCpuHelper.calculatePatternPower(baseInputs)) : null;
        if (batch == null) {
            return pusher.push(provider, details, baseInputs);
        }

        boolean accepted = false;
        try {
            accepted = pusher.push(provider, details, baseInputs);
            if (accepted) {
                try {
                    commitBatch(batch, jobAccess.mekenergistics$getWaitingFor(),
                            (ElapsedTimeTrackerAccessor) jobAccess.mekenergistics$getTimeTracker(), energyService);
                } catch (RuntimeException failure) {
                    // The provider already owns the inputs, so the push itself succeeded and must
                    // be reported as such. commitBatch restored the CPU bookkeeping; letting the
                    // exception escape would crash AE2's crafting CPU tick and the server with it.
                    MekEnergistics.LOGGER.error("Failed to record a batched ME crafting push for {}; "
                            + "extra outputs will be returned to the network as unexpected items",
                            details.getDefinition(), failure);
                }
            }
            return accepted;
        } finally {
            if (!accepted) {
                rollbackBatch(batch, baseInputs, inventory);
            }
        }
    }

    /**
     * Extracts as many further copies of the craft in {@code baseInputs} as the task, the CPU
     * inventory and the stored power allow, and merges them into it. Every lane keeps the single
     * key AE2 already chose for it, because the machine queue tracks one key per lane.
     *
     * @return the extracted copies, or {@code null} when nothing can be added
     */
    @Nullable
    static Batch prepareBatch(IPatternDetails details, KeyCounter[] baseInputs, ListCraftingInventory inventory,
            CraftingTaskProgressAccessor taskProgress, IEnergyService energyService, double powerPerCraft) {
        if (details == null || baseInputs == null || baseInputs.length == 0) {
            return null;
        }
        KeyCounter[] extraInputs = new KeyCounter[baseInputs.length];
        try {
            IPatternDetails.IInput[] patternInputs = details.getInputs();
            long copies = maxAdditionalCopies(details, taskProgress.mekenergistics$getValue());
            if (copies <= 0 || patternInputs.length != baseInputs.length) {
                return null;
            }
            List<GenericStack> lanes = new ArrayList<>(baseInputs.length);
            KeyCounter perCraft = new KeyCounter();
            for (int i = 0; i < baseInputs.length; i++) {
                GenericStack lane = singleCraftLane(baseInputs[i], patternInputs[i]);
                if (lane == null) {
                    return null;
                }
                lanes.add(lane);
                perCraft.add(lane.what(), lane.amount());
            }
            for (var needed : perCraft) {
                copies = Math.min(copies, inventory.extract(needed.getKey(), Long.MAX_VALUE, Actionable.SIMULATE)
                        / needed.getLongValue());
            }
            copies = affordableExtraCopies(energyService, powerPerCraft, copies);
            if (copies <= 0) {
                return null;
            }

            KeyCounter outputs = new KeyCounter();
            for (GenericStack output : details.getOutputs()) {
                outputs.add(output.what(), Math.multiplyExact(output.amount(), copies));
            }
            KeyCounter containerItems = new KeyCounter();
            for (int i = 0; i < lanes.size(); i++) {
                AEKey remaining = patternInputs[i].getRemainingKey(lanes.get(i).what());
                if (remaining != null) {
                    containerItems.add(remaining, Math.multiplyExact(patternInputs[i].getMultiplier(), copies));
                }
            }
            for (int i = 0; i < lanes.size(); i++) {
                GenericStack lane = lanes.get(i);
                extraInputs[i] = new KeyCounter();
                long wanted = Math.multiplyExact(lane.amount(), copies);
                long extracted = inventory.extract(lane.what(), wanted, Actionable.MODULATE);
                extraInputs[i].add(lane.what(), extracted);
                if (extracted != wanted) {
                    throw new IllegalStateException("CPU inventory changed while batching " + lane.what());
                }
            }
            for (int i = 0; i < baseInputs.length; i++) {
                baseInputs[i].addAll(extraInputs[i]);
            }
            return new Batch(copies, extraInputs, outputs, containerItems, powerPerCraft * copies, taskProgress);
        } catch (RuntimeException ex) {
            CraftingCpuHelper.reinjectPatternInputs(inventory, extraInputs);
            MekEnergistics.LOGGER.warn("Unable to batch AE crafting task {}; using normal dispatch", details.getDefinition(), ex);
            return null;
        }
    }

    /**
     * The only key and amount of a lane holding exactly one craft. Returns {@code null} for lanes
     * mixing substitutes, and for lanes another addon already filled with several crafts: adding
     * copies on top of those would overrun the CPU's task balance.
     */
    @Nullable
    private static GenericStack singleCraftLane(@Nullable KeyCounter lane, IPatternDetails.IInput input) {
        if (lane == null || lane.size() != 1) {
            return null;
        }
        var entry = lane.getFirstEntry();
        long largestTemplate = 0;
        for (GenericStack possible : input.getPossibleInputs()) {
            largestTemplate = Math.max(largestTemplate, possible.amount());
        }
        return entry.getLongValue() <= 0 || entry.getLongValue() > largestTemplate * input.getMultiplier()
                ? null : new GenericStack(entry.getKey(), entry.getLongValue());
    }

    /** Copies payable on top of the base craft, whose own power AE2 charges after the push. */
    private static long affordableExtraCopies(IEnergyService energyService, double powerPerCraft, long copies) {
        if (copies <= 0 || powerPerCraft <= 0) {
            return copies;
        }
        double wanted = powerPerCraft * (copies + 1.0);
        double available = energyService.extractAEPower(wanted, Actionable.SIMULATE, PowerMultiplier.CONFIG);
        if (available >= wanted - POWER_EPSILON) {
            return copies;
        }
        return Math.min(copies, (long) Math.floor((available + POWER_EPSILON) / powerPerCraft) - 1);
    }

    static void commitBatch(Batch batch, ListCraftingInventory waitingFor,
            ElapsedTimeTrackerAccessor timeTracker, IEnergyService energyService) {
        long taskProgressBefore = batch.taskProgress().mekenergistics$getValue();
        // Only the keys touched below can need restoring; the full list can be very large.
        KeyCounter waitingForBefore = new KeyCounter();
        snapshot(waitingFor.list, batch.outputs(), waitingForBefore);
        snapshot(waitingFor.list, batch.containerItems(), waitingForBefore);
        double powerBefore = energyService.getStoredPower();
        try {
            for (var output : batch.outputs()) {
                waitingFor.insert(output.getKey(), output.getLongValue(), Actionable.MODULATE);
            }
            for (var containerItem : batch.containerItems()) {
                waitingFor.insert(containerItem.getKey(), containerItem.getLongValue(), Actionable.MODULATE);
                timeTracker.mekenergistics$addMaxItems(
                        containerItem.getLongValue(), containerItem.getKey().getType());
            }
            batch.taskProgress().mekenergistics$setValue(taskProgressBefore - batch.extraCopies());
            energyService.extractAEPower(batch.power(), Actionable.MODULATE, PowerMultiplier.CONFIG);
        } catch (RuntimeException ex) {
            batch.taskProgress().mekenergistics$setValue(taskProgressBefore);
            restoreCounter(waitingFor.list, waitingForBefore);
            double extracted = powerBefore - energyService.getStoredPower();
            if (extracted > 0) {
                try {
                    energyService.injectPower(extracted, Actionable.MODULATE);
                } catch (RuntimeException restoreEx) {
                    MekEnergistics.LOGGER.warn("Unable to restore AE power after failed batch commit", restoreEx);
                }
            }
            throw ex;
        }
    }

    private static void snapshot(KeyCounter source, KeyCounter keys, KeyCounter target) {
        for (var entry : keys) {
            target.set(entry.getKey(), source.get(entry.getKey()));
        }
    }

    private static void restoreCounter(KeyCounter target, KeyCounter snapshot) {
        for (var entry : snapshot) {
            target.set(entry.getKey(), entry.getLongValue());
        }
        target.removeZeros();
    }

    static void rollbackBatch(Batch batch, KeyCounter[] baseInputs,
            ListCraftingInventory inventory) {
        unmergeInputs(baseInputs, batch.extraInputs());
        CraftingCpuHelper.reinjectPatternInputs(inventory, batch.extraInputs());
    }

    static long maxAdditionalCopies(IPatternDetails details, long remainingTasks) {
        if (details == null || remainingTasks <= 1) {
            return 0;
        }
        long totalLimit = remainingTasks;
        for (IPatternDetails.IInput input : details.getInputs()) {
            long multiplier = input.getMultiplier();
            if (multiplier <= 0) {
                return 0;
            }
            totalLimit = Math.min(totalLimit, Long.MAX_VALUE / multiplier);
            for (GenericStack possible : input.getPossibleInputs()) {
                if (possible == null || possible.amount() <= 0) {
                    return 0;
                }
                totalLimit = Math.min(totalLimit, Long.MAX_VALUE / possible.amount() / multiplier);
            }
        }
        for (GenericStack output : details.getOutputs()) {
            if (output == null || output.amount() <= 0) {
                return 0;
            }
            totalLimit = Math.min(totalLimit, Long.MAX_VALUE / output.amount());
        }
        return Math.max(0, totalLimit - 1);
    }

    private static void unmergeInputs(KeyCounter[] target, KeyCounter[] extra) {
        for (int i = 0; i < target.length; i++) {
            for (var entry : extra[i]) {
                target[i].remove(entry.getKey(), entry.getLongValue());
            }
            // A leftover zero entry still counts as a second key for the next provider.
            target[i].removeZeros();
        }
    }

    record Batch(long extraCopies, KeyCounter[] extraInputs,
            KeyCounter outputs, KeyCounter containerItems, double power,
            CraftingTaskProgressAccessor taskProgress) {
    }

    @FunctionalInterface
    public interface PatternPusher {
        boolean push(ICraftingProvider provider, IPatternDetails details, KeyCounter[] inputs);
    }
}
