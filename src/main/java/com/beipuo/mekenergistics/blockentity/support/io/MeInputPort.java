package com.beipuo.mekenergistics.blockentity.support.io;

import appeng.api.config.Actionable;
import appeng.api.stacks.AEKey;
import java.util.Set;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;
import org.jetbrains.annotations.Nullable;

/** A transactional machine input that accepts one or more AE key types. */
public interface MeInputPort {
    boolean supports(AEKey key);

    /** Whether the recipes allow this key here, whatever the machine currently holds. */
    default boolean allows(AEKey key) {
        return supports(key);
    }

    /** How much of this key the port holds. */
    default long held(AEKey key) {
        return 0;
    }

    /** Returns the amount accepted. */
    long insert(AEKey key, long amount, TransactionContext transaction);

    default long insert(AEKey key, long amount, Actionable action) {
        try (var transaction = Transaction.openRoot()) {
            long accepted = insert(key, amount, transaction);
            if (accepted > 0 && action == Actionable.MODULATE) transaction.commit();
            return accepted;
        }
    }

    /** Stamp of a port that cannot describe its contents cheaply. */
    long UNKNOWN_STAMP = Long.MIN_VALUE;
    /** Stamp of a port that holds nothing; no other state may use it. */
    long EMPTY_STAMP = 0;

    /**
     * A cheap fingerprint of the port contents: {@link #EMPTY_STAMP} exactly when the port is empty,
     * and a different value after the stored kind or amount changed. Collisions only delay a retry.
     */
    default long contentStamp() {
        return UNKNOWN_STAMP;
    }

    static long stampOf(@Nullable Object kind, long amount) {
        if (kind == null || amount <= 0) {
            return EMPTY_STAMP;
        }
        long stamp = amount * 31 + System.identityHashCode(kind);
        return stamp == EMPTY_STAMP || stamp == UNKNOWN_STAMP ? 1 : stamp;
    }

    /** Combines port stamps so that the result is empty only when every port is empty. */
    static long combineStamps(Iterable<? extends MeInputPort> ports) {
        long combined = EMPTY_STAMP;
        boolean empty = true;
        for (MeInputPort port : ports) {
            long stamp = port.contentStamp();
            if (stamp == UNKNOWN_STAMP) {
                return UNKNOWN_STAMP;
            }
            empty &= stamp == EMPTY_STAMP;
            combined = combined * 31 + stamp;
        }
        if (empty) {
            return EMPTY_STAMP;
        }
        return combined == EMPTY_STAMP || combined == UNKNOWN_STAMP ? 1 : combined;
    }

    /** Whether everything in this port is one of the given keys. */
    default boolean holdsOnly(Set<AEKey> keys) {
        return contentStamp() == EMPTY_STAMP;
    }

    /** Whether this port holds the given key or could take it. */
    default boolean hasPlaceFor(AEKey key) {
        return supports(key) && (insert(key, 1, Actionable.SIMULATE) > 0
                || contentStamp() != EMPTY_STAMP && holdsOnly(Set.of(key)));
    }

    /** Whether this port inserts into the given slot or tank. */
    default boolean fills(Object container) {
        return false;
    }
}
