package com.beipuo.mekenergistics.blockentity.support;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import com.beipuo.mekenergistics.blockentity.support.io.MeInputPort;
import com.beipuo.mekenergistics.config.MekEnergisticsConfig;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.ToLongFunction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.Nullable;

public final class MeSmartPatternMultiplication {
    private static final String TAG_ENABLED = "SmartPatternMultiplication";
    private final SmartPatternQueue queue = new SmartPatternQueue();
    private final SmartPatternScheduler scheduler = new SmartPatternScheduler();
    private final MePendingPatternStore pendingStore = new MePendingPatternStore();
    private boolean enabled = MekEnergisticsConfig.smartPatternMultiplicationDefault();
    private final List<RefundBalance> refunds = new ArrayList<>();
    private record RefundBalance(AEKey key, BigInteger amount) {}

    public boolean requestRefund() {
        boolean changed = this.queue.hasPending();
        this.queue.entries().forEach(this::addRefund);
        this.queue.clear();
        return changed;
    }

    public boolean refundPending(ToLongFunction<GenericStack> insert) {
        boolean changed = false;
        for (int i = refunds.size() - 1; i >= 0; i--) {
            RefundBalance balance = refunds.get(i);
            long offered = balance.amount().min(BigInteger.valueOf(Long.MAX_VALUE)).longValueExact();
            long inserted = Math.clamp(insert.applyAsLong(new GenericStack(balance.key(), offered)), 0, offered);
            if (inserted == 0) continue;
            BigInteger left = balance.amount().subtract(BigInteger.valueOf(inserted));
            if (left.signum() == 0) refunds.remove(i);
            else refunds.set(i, new RefundBalance(balance.key(), left));
            changed = true;
        }
        return changed;
    }

    public boolean canRepresent(IPatternDetails details, KeyCounter[] holder) {
        return SmartPatternRequest.create(details, holder) != null;
    }

    public KeyCounter[] oneCraftInputs(IPatternDetails details, KeyCounter[] holder) {
        SmartPatternRequest request = SmartPatternRequest.create(details, holder);
        return request == null ? null : request.toKeyCounters(1);
    }

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public boolean hasPendingWork() { return queue.hasPending() || !refunds.isEmpty(); }
    public boolean isRefunding() { return !refunds.isEmpty(); }
    public void wake() { scheduler.wake(); }

    public boolean enqueue(IPatternDetails details, KeyCounter[] holder) {
        return enqueue(SmartPatternRequest.create(details, holder));
    }

    /** Queues an already decoded push; {@code null} marks a push the queue cannot represent. */
    boolean enqueue(@Nullable SmartPatternRequest request) {
        return this.enabled && !isRefunding() && request != null && enqueueRequest(request);
    }

    boolean enqueueForTesting(AEKey definition, List<GenericStack> inputs, long copies) {
        return definition != null && inputs != null && !inputs.isEmpty() && copies > 0
                && enqueueRequest(new SmartPatternRequest(definition, inputs, copies));
    }

    private boolean enqueueRequest(SmartPatternRequest request) {
        SmartPatternRequest existing = queue.find(request.key());
        if (existing != null) {
            boolean merged = existing.merge(request);
            if (merged) wake();
            return merged;
        }
        queue.add(request);
        wake();
        return true;
    }

    /** Whether inputs still wait to be fed, as opposed to balances already on their way back. */
    boolean hasQueuedInputs() {
        return this.queue.hasPending();
    }

    public boolean processNext(Feeder feeder) {
        if (!this.queue.hasPending() || isRefunding()) {
            return false;
        }
        if (this.scheduler.delayed(feeder.inputStamp())) {
            return false;
        }
        this.queue.clamp();
        promoteActiveInputs(feeder);
        Pass pass = new Pass(feeder);
        pass.feedHot();
        pass.scanQueue();
        this.scheduler.finish(pass.changed, feeder.inputStamp());
        return pass.changed;
    }

    private void promoteActiveInputs(Feeder feeder) {
        for (AEKey key : feeder.activeInputKeys()) {
            Set<SmartPatternRequest> matching = this.queue.matching(key);
            if (matching != null) {
                matching.forEach(this.queue::rememberHot);
            }
        }
    }

    /** One bounded scheduling pass: recently fed requests first, then the round-robin queue. */
    private final class Pass {
        private final Feeder feeder;
        private final Set<SmartPatternRequest> visited = Collections.newSetFromMap(new IdentityHashMap<>());
        private int feeds;
        private boolean changed;

        private Pass(Feeder feeder) {
            this.feeder = feeder;
        }

        private void feedHot() {
            for (SmartPatternRequest request : List.copyOf(queue.hotEntries())) {
                if (this.feeds >= SmartPatternScheduler.FEED_BUDGET) {
                    return;
                }
                this.visited.add(request);
                feed(request);
            }
        }

        private void scanQueue() {
            int scanned = 0;
            int maxSteps = queue.size();
            for (int step = 0; step < maxSteps && queue.hasPending()
                    && scanned < SmartPatternScheduler.SCAN_BUDGET
                    && this.feeds < SmartPatternScheduler.FEED_BUDGET; step++) {
                SmartPatternRequest request = queue.current();
                if (!this.visited.add(request)) {
                    queue.advance();
                    continue;
                }
                scanned++;
                if (!feed(request)) {
                    queue.advance();
                }
            }
        }

        /** Returns true when the request was finished and left the queue. */
        private boolean feed(SmartPatternRequest request) {
            SmartPatternScheduler.Result result = SmartPatternScheduler.feed(request, this.feeder,
                    SmartPatternScheduler.FEED_BUDGET - this.feeds);
            this.feeds += result.feedAttempts();
            this.changed |= result.changed();
            if (request.remaining() <= 0) {
                queue.remove(request);
                this.changed = true;
                return true;
            }
            if (result.changed()) {
                queue.rememberHot(request);
            }
            return false;
        }
    }

    /**
     * Turns every queued request that {@code unroutable} rejects into a refund balance.
     *
     * @return the pattern definitions whose inputs were released
     */
    boolean hasUnroutable(Predicate<KeyCounter[]> unroutable) {
        return this.queue.entries().stream().anyMatch(request -> unroutable.test(request.toKeyCounters(1)));
    }

    List<AEKey> releaseUnroutable(Predicate<KeyCounter[]> unroutable) {
        List<AEKey> released = new ArrayList<>();
        for (SmartPatternRequest request : List.copyOf(this.queue.entries())) {
            if (unroutable.test(request.toKeyCounters(1))) {
                addRefund(request);
                this.queue.remove(request);
                released.add(request.definition());
            }
        }
        return released;
    }

    private void addRefund(SmartPatternRequest request) {
        for (GenericStack input : request.inputs()) {
            this.refunds.add(new RefundBalance(input.what(),
                    BigInteger.valueOf(input.amount()).multiply(BigInteger.valueOf(request.remaining()))));
        }
    }

    public void saveConfig(CompoundTag tag) { tag.putBoolean(TAG_ENABLED, enabled); }
    public void loadConfig(CompoundTag tag) { if (tag.contains(TAG_ENABLED)) enabled = tag.getBoolean(TAG_ENABLED); }

    public void savePending(CompoundTag tag, HolderLookup.Provider registries) {
        SmartPatternPersistence.save(tag, registries, queue.entries());
        pendingStore.saveQuarantined(tag);
        ListTag balances = new ListTag();
        for (RefundBalance balance : refunds) {
            CompoundTag saved = new CompoundTag();
            saved.put("Key", GenericStack.writeTag(registries, new GenericStack(balance.key(), 1)));
            saved.putString("Amount", balance.amount().toString());
            balances.add(saved);
        }
        tag.put("SmartPatternRefunds", balances);
    }

    public void loadPending(CompoundTag tag, HolderLookup.Provider registries) {
        queue.clear();
        refunds.clear();
        pendingStore.loadQuarantined(tag);
        ListTag balances = tag.getList("SmartPatternRefunds", Tag.TAG_COMPOUND);
        for (int i = 0; i < balances.size(); i++) {
            CompoundTag saved = balances.getCompound(i);
            try {
                GenericStack key = GenericStack.readTag(registries, saved.getCompound("Key"));
                BigInteger amount = new BigInteger(saved.getString("Amount"));
                if (key == null || amount.signum() <= 0) throw new IllegalArgumentException("Invalid refund balance");
                refunds.add(new RefundBalance(key.what(), amount));
            } catch (RuntimeException ex) {
                pendingStore.quarantine(i, "Invalid refund balance", saved);
            }
        }
        List<SmartPatternPersistence.SavedEntry> entries = SmartPatternPersistence.load(tag, registries);
        for (int i = 0; i < entries.size(); i++) {
            SmartPatternPersistence.SavedEntry entry = entries.get(i);
            if (entry.valid()) {
                enqueueLoaded(new SmartPatternRequest(entry.definition(), entry.inputs(), entry.remaining()));
                continue;
            }
            MePendingPatternStore.logDroppedPending(i, entry.reason());
            if (entry.remaining() <= 0) {
                continue;
            }
            pendingStore.quarantine(i, entry.reason(), entry.raw());
        }
    }

    private void enqueueLoaded(SmartPatternRequest request) {
        SmartPatternRequest existing = this.queue.find(request.key());
        if (existing == null || !existing.merge(request)) {
            this.queue.add(request);
        }
    }

    public int quarantinedPendingCount() {
        return this.pendingStore.quarantinedCount();
    }

    public interface Feeder {
        /** Returned by feeders that cannot tell whether the machine inputs changed. */
        long UNKNOWN_STAMP = MeInputPort.UNKNOWN_STAMP;

        boolean feed(KeyCounter[] oneCraftInputs);

        default boolean feed(AEKey definition, KeyCounter[] inputs) {
            return feed(inputs);
        }

        default Iterable<AEKey> activeInputKeys() {
            return List.of();
        }

        /** Changes whenever the contents of the machine inputs change. */
        default long inputStamp() {
            return UNKNOWN_STAMP;
        }
    }

    public interface CapacityAwareFeeder extends Feeder {
        long maxAcceptedCopies(KeyCounter[] oneCraftInputs);
    }
}
