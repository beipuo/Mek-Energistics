package com.beipuo.mekenergistics.blockentity.support.io;

import net.neoforged.neoforge.transfer.transaction.Transaction;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

/** A single all-or-nothing input operation. Only native adapters see its platform context. */
public final class MeTransferBatch implements AutoCloseable {
    private final Transaction transaction = Transaction.openRoot();

    private MeTransferBatch() {}
    static MeTransferBatch open() { return new MeTransferBatch(); }
    TransactionContext context() { return transaction; }
    void commit() { transaction.commit(); }
    @Override public void close() { transaction.close(); }
}
