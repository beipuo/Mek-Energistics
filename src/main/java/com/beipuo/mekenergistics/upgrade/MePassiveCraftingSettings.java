package com.beipuo.mekenergistics.upgrade;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import com.beipuo.mekenergistics.blockentity.support.MeStorageTags;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.Nullable;

public final class MePassiveCraftingSettings {
    public static final int DEFAULT_INTERVAL_TICKS = 20;
    public static final int MIN_INTERVAL_TICKS = 1;
    public static final int MAX_INTERVAL_TICKS = 72_000;
    /** Copies per run with one card; every further card doubles the limit. */
    public static final long COPIES_WITH_ONE_CARD = 64;
    public static final long MAX_COPIES_PER_TICK = copyLimit(MeUpgradeType.PASSIVE_CRAFTING.getMaxCount());
    public static final int MAX_PATTERN_SCAN_PER_TICK = 8;
    private static final String TAG_RECOVERY_BUFFER = "PassiveCraftingRecoveryBuffer";
    private static final String TAG_RECOVERY_KEY = "Key";
    private static final String TAG_STOCK_LOW = "PassiveCraftingStockLow";
    private static final String TAG_STOCK_HIGH = "PassiveCraftingStockHigh";
    private static final String TAG_RESERVE = "PassiveCraftingReserve";
    private static final String TAG_ORDER = "PassiveCraftingOrder";
    private static final String TAG_REFILLING = "PassiveCraftingRefilling";

    private int intervalTicks = DEFAULT_INTERVAL_TICKS;
    private long multiplier = 1;
    private int countdown = DEFAULT_INTERVAL_TICKS;
    private int patternScanCursor;
    private long stockLow;
    private long stockHigh;
    private long reserve;
    private MePassiveOrder order = MePassiveOrder.ROUND_ROBIN;
    /** Result of the last run; not saved. */
    @Nullable
    private MeAutomationStatus status;
    /** Outputs that fell below the lower bound and are being crafted up to the upper one. */
    private final Set<AEKey> refilling = new HashSet<>();
    private final List<RecoveryEntry> recoveryBuffer = new ArrayList<>();
    private int patternsScanned;
    private int patternsRejected;
    private int patternsRestored;
    private int patternsSubmitted;
    private int bufferFlushes;

    public int intervalTicks() { return intervalTicks; }
    public long multiplier() { return multiplier; }
    public int patternScanCursor() { return patternScanCursor; }
    public int patternScanBudget() { return MAX_PATTERN_SCAN_PER_TICK; }

    public static long copyLimit(int cards) {
        return COPIES_WITH_ONE_CARD << Math.clamp(cards, 1, MeUpgradeType.PASSIVE_CRAFTING.getMaxCount()) - 1;
    }

    public long cappedCopies(long requestedCopies) {
        return Math.max(1, Math.min(requestedCopies, MAX_COPIES_PER_TICK));
    }

    public void set(int requestedIntervalTicks, long requestedMultiplier) {
        intervalTicks = Math.clamp(requestedIntervalTicks, MIN_INTERVAL_TICKS, MAX_INTERVAL_TICKS);
        multiplier = cappedCopies(requestedMultiplier);
        countdown = intervalTicks;
    }

    /** Lower bound exactly as entered; see {@link #copiesUntilStocked} for how it is applied. */
    public long stockLow() { return stockLow; }
    /** Upper bound; 0 turns the stock target off. */
    public long stockHigh() { return stockHigh; }
    public boolean hasStockTarget() { return stockHigh > 0; }

    /** Amount of every ingredient that passive crafting leaves in the network; 0 uses everything. */
    public long reserve() { return reserve; }
    public void setReserve(long amount) { this.reserve = Math.max(0, amount); }

    public MePassiveOrder order() { return order; }
    public void setOrder(MePassiveOrder newOrder) {
        if (newOrder != this.order) {
            this.order = newOrder;
            this.patternScanCursor = 0;
        }
    }

    @Nullable
    public MeAutomationStatus status() { return status; }
    void setStatus(MeAutomationStatus newStatus) { this.status = newStatus; }

    public void setStockTarget(long low, long high) {
        long newLow = Math.max(0, low);
        long newHigh = Math.max(0, high);
        if (newLow != this.stockLow || newHigh != this.stockHigh) {
            this.stockLow = newLow;
            this.stockHigh = newHigh;
            this.refilling.clear();
        }
    }

    /**
     * Copies still wanted of a pattern whose primary output is {@code output}. Crafting starts once
     * the network holds less than the lower bound and goes on until the upper one is reached. A
     * missing lower bound, or one above the upper bound, means the upper bound.
     */
    public long copiesUntilStocked(AEKey output, long stored, long amountPerCopy) {
        if (!hasStockTarget() || amountPerCopy <= 0) {
            return Long.MAX_VALUE;
        }
        if (stored >= this.stockHigh) {
            this.refilling.remove(output);
            return 0;
        }
        long low = this.stockLow <= 0 ? this.stockHigh : Math.min(this.stockLow, this.stockHigh);
        if (stored < low) {
            this.refilling.add(output);
        } else if (!this.refilling.contains(output)) {
            return 0;
        }
        long missing = this.stockHigh - stored;
        return missing / amountPerCopy + (missing % amountPerCopy == 0 ? 0 : 1);
    }

    public boolean tick() {
        if (--countdown > 0) return false;
        countdown = intervalTicks;
        return true;
    }

    public void save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("PassiveCraftingInterval", intervalTicks);
        tag.putLong("PassiveCraftingMultiplier", multiplier);
        tag.putInt("PassiveCraftingScanCursor", patternScanCursor);
        tag.putLong(TAG_STOCK_LOW, stockLow);
        tag.putLong(TAG_STOCK_HIGH, stockHigh);
        tag.putLong(TAG_RESERVE, reserve);
        tag.putByte(TAG_ORDER, (byte) order.ordinal());
        if (this.refilling.isEmpty()) {
            tag.remove(TAG_REFILLING);
        } else {
            ListTag keys = new ListTag();
            for (AEKey key : this.refilling) {
                var output = MeStorageTags.output(registries);
                key.toTagGeneric(output);
                keys.add(output.buildResult());
            }
            tag.put(TAG_REFILLING, keys);
        }
        if (this.recoveryBuffer.isEmpty()) {
            tag.remove(TAG_RECOVERY_BUFFER);
            return;
        }
        ListTag buffer = new ListTag();
        for (RecoveryEntry entry : this.recoveryBuffer) {
            CompoundTag entryTag = new CompoundTag();
            entryTag.put(TAG_RECOVERY_KEY, MeStorageTags.writeStack(registries, new GenericStack(entry.key, entry.amount)));
            buffer.add(entryTag);
        }
        tag.put(TAG_RECOVERY_BUFFER, buffer);
    }

    public void load(CompoundTag tag, HolderLookup.Provider registries) {
        set(tag.getIntOr("PassiveCraftingInterval", DEFAULT_INTERVAL_TICKS),
                tag.getLongOr("PassiveCraftingMultiplier", 1));
        setReserve(tag.getLongOr(TAG_RESERVE, 0));
        setOrder(MePassiveOrder.byId(tag.getByteOr(TAG_ORDER, (byte) 0)));
        this.patternScanCursor = Math.max(0, tag.getIntOr("PassiveCraftingScanCursor", 0));
        setStockTarget(tag.getLongOr(TAG_STOCK_LOW, 0), tag.getLongOr(TAG_STOCK_HIGH, 0));
        this.refilling.clear();
        for (Tag entry : tag.getListOrEmpty(TAG_REFILLING)) {
            if (!(entry instanceof CompoundTag keyTag)) continue;
            AEKey key = AEKey.fromTagGeneric(MeStorageTags.input(registries, keyTag));
            if (key != null) {
                this.refilling.add(key);
            }
        }
        this.recoveryBuffer.clear();
        ListTag buffer = tag.getListOrEmpty(TAG_RECOVERY_BUFFER);
        for (int i = 0; i < buffer.size(); i++) {
            try {
                GenericStack stack = MeStorageTags.readStack(registries,
                        buffer.getCompoundOrEmpty(i).getCompoundOrEmpty(TAG_RECOVERY_KEY));
                if (stack != null && stack.amount() > 0) {
                    this.recoveryBuffer.add(new RecoveryEntry(stack.what(), stack.amount()));
                }
            } catch (RuntimeException ignored) {
                // A corrupt recovery entry must never fail the machine load; skip it.
            }
        }
    }

    public void bufferRemainder(AEKey key, long amount) {
        if (key == null || amount <= 0) {
            return;
        }
        for (int i = 0; i < this.recoveryBuffer.size(); i++) {
            RecoveryEntry entry = this.recoveryBuffer.get(i);
            if (entry.key.equals(key)) {
                long merged = entry.amount > Long.MAX_VALUE - amount ? Long.MAX_VALUE : entry.amount + amount;
                this.recoveryBuffer.set(i, new RecoveryEntry(key, merged));
                return;
            }
        }
        this.recoveryBuffer.add(new RecoveryEntry(key, amount));
    }

    public List<RecoveryEntry> drainRecoveryBuffer() {
        List<RecoveryEntry> drained = List.copyOf(this.recoveryBuffer);
        this.recoveryBuffer.clear();
        return drained;
    }

    public boolean hasRecoverableRemainders() {
        return !this.recoveryBuffer.isEmpty();
    }

    public int recoveryBufferSize() {
        return this.recoveryBuffer.size();
    }

    public void beginRun() {
        this.patternsScanned = 0;
        this.patternsRejected = 0;
        this.patternsRestored = 0;
        this.patternsSubmitted = 0;
        this.bufferFlushes = 0;
    }

    public void recordPatternScanned() { this.patternsScanned++; }
    public void recordRejected() { this.patternsRejected++; }
    public void recordRestored() { this.patternsRestored++; }
    public void recordSubmitted() { this.patternsSubmitted++; }
    public void recordBufferFlush() { this.bufferFlushes++; }

    public int patternsScanned() { return this.patternsScanned; }
    public int patternsRejected() { return this.patternsRejected; }
    public int patternsRestored() { return this.patternsRestored; }
    public int patternsSubmitted() { return this.patternsSubmitted; }
    public int bufferFlushes() { return this.bufferFlushes; }

    public void setPatternScanCursor(int cursor) {
        this.patternScanCursor = Math.max(0, cursor);
    }

    public record RecoveryEntry(AEKey key, long amount) {
        public RecoveryEntry {
            if (amount <= 0) {
                throw new IllegalArgumentException("Recovery amounts must be positive");
            }
        }
    }
}
