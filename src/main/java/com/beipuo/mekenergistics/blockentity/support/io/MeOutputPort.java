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

    /** The slot or tank this port empties. */
    Object container();
}
