package com.beipuo.mekenergistics.blockentity.support.io;

import appeng.api.stacks.AEKey;
import java.util.function.BiFunction;
import org.jetbrains.annotations.Nullable;

/** A machine output containing at most one AE key. */
public interface MeOutputPort {
    @Nullable
    AEKey key();

    long amount();

    /** Transfers up to the current output amount to ME and returns the amount actually moved. */
    long transfer(AEKey key, long amount, BiFunction<AEKey, Long, Long> networkInserter);

    default long transfer(AEKey key, long amount, BiFunction<AEKey, Long, Long> networkInserter,
            java.util.function.BiConsumer<AEKey, Long> recover) {
        return transfer(key, amount, networkInserter);
    }

    static void requireRecovery(AEKey key, long amount) {
        throw new IllegalStateException("Output recovery requires a machine owner: " + amount + " of " + key);
    }

    /** The slot or tank this port empties. */
    Object container();
}
