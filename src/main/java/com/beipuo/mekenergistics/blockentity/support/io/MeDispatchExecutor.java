package com.beipuo.mekenergistics.blockentity.support.io;

import appeng.api.stacks.AEKey;
import java.util.List;

final class MeDispatchExecutor {
    private MeDispatchExecutor() {}

    /** Every slot and tank shares the same transaction, including overlapping factory inputs. */
    static boolean executePlan(List<Insertion> plan) {
        try (var transaction = MeTransferBatch.open()) {
            try {
                for (Insertion insertion : plan) {
                    if (insertion.port().insert(insertion.key(), insertion.amount(), transaction) != insertion.amount()) {
                        return false;
                    }
                }
            } catch (RuntimeException exception) {
                com.beipuo.mekenergistics.MekEnergistics.LOGGER.debug("Native pattern insertion failed; rolling back", exception);
                return false;
            }
            transaction.commit();
            return true;
        }
    }

    record Insertion(MeInputPort port, AEKey key, long amount) {
    }
}
