package com.beipuo.mekenergistics.blockentity.support;

import appeng.api.stacks.AEKey;
import java.util.function.BiConsumer;
import java.util.function.ToLongFunction;
import appeng.api.stacks.GenericStack;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;

/** Separate from input refunds: only successful output deliveries confirm a dispatch. */
final class MeOutputRecovery {
    private static final String TAG = "MeOutputRecovery";
    private final LegacyPatternRefunds pending = new LegacyPatternRefunds();
    private boolean retrying;

    boolean hasWork() { return pending.hasPending(); }
    boolean hasData() { return pending.hasSavedData(); }
    void enqueue(AEKey key, long amount) { if (amount > 0) pending.enqueue(key, amount); }

    boolean retry(ToLongFunction<GenericStack> send, BiConsumer<AEKey, Long> delivered) {
        if (retrying || !hasWork()) return false;
        retrying = true;
        try {
            return pending.refundPending(stack -> {
                long accepted = Math.clamp(send.applyAsLong(stack), 0L, stack.amount());
                if (accepted > 0) delivered.accept(stack.what(), accepted);
                return accepted;
            });
        } finally {
            retrying = false;
        }
    }

    void save(CompoundTag tag, HolderLookup.Provider registries) {
        if (!hasData()) { tag.remove(TAG); return; }
        CompoundTag data = new CompoundTag();
        pending.save(data, registries);
        tag.put(TAG, data);
    }

    void load(CompoundTag tag, HolderLookup.Provider registries) {
        pending.load(tag.getCompoundOrEmpty(TAG), registries);
    }
}
