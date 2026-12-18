package com.beipuo.mekenergistics.blockentity.support.io;

import appeng.api.stacks.AEKey;
import mekanism.api.Action;
import org.jetbrains.annotations.Nullable;

/** A transactional machine output containing at most one AE key. */
public interface MeOutputPort {
    @Nullable
    AEKey key();

    long amount();

    /** Returns the amount extracted. */
    long extract(long amount, Action action);

    /** Transfers up to the current output amount to ME and returns the amount actually moved. */
    default long transfer(AEKey key, long amount, java.util.function.BiFunction<AEKey, Long, Long> networkInserter) {
        long inserted = Math.min(amount, Math.max(0, networkInserter.apply(key, amount)));
        return inserted > 0 ? extract(inserted, Action.EXECUTE) : 0;
    }

    /** The slot or tank this port empties, if known. */
    @Nullable
    default Object container() {
        return null;
    }

    Object snapshot();

    void restore(Object snapshot);
}
