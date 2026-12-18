package com.beipuo.mekenergistics.blockentity.support;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToLongFunction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/** Persistent return queue shared by manual refunds and ingredients recovered from old saves. */
final class LegacyPatternRefunds {
    private static final String TAG_PENDING = "SmartPatternMultiplicationPending";
    private static final String TAG_REFUNDS = "SmartPatternRefunds";
    private static final String TAG_QUARANTINE = "SmartPatternMultiplicationQuarantined";
    private final List<RefundBalance> refunds = new ArrayList<>();
    private final List<CompoundTag> quarantined = new ArrayList<>();
    private record RefundBalance(AEKey key, BigInteger amount) {}

    void enqueue(AEKey key, long amount) {
        refunds.add(new RefundBalance(key, BigInteger.valueOf(amount)));
    }

    boolean hasPending() { return !this.refunds.isEmpty(); }
    boolean hasSavedData() { return hasPending() || !this.quarantined.isEmpty(); }

    boolean refundPending(ToLongFunction<GenericStack> insert) {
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

    void save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.remove("SmartPatternMultiplication");
        tag.remove(TAG_PENDING);
        ListTag balances = new ListTag();
        for (RefundBalance balance : this.refunds) {
            CompoundTag saved = new CompoundTag();
            saved.put("Key", GenericStack.writeTag(registries, new GenericStack(balance.key(), 1)));
            saved.putString("Amount", balance.amount().toString());
            balances.add(saved);
        }
        if (balances.isEmpty()) tag.remove(TAG_REFUNDS); else tag.put(TAG_REFUNDS, balances);
        if (this.quarantined.isEmpty()) tag.remove(TAG_QUARANTINE);
        else {
            ListTag invalid = new ListTag();
            this.quarantined.forEach(entry -> invalid.add(entry.copy()));
            tag.put(TAG_QUARANTINE, invalid);
        }
    }

    void load(CompoundTag tag, HolderLookup.Provider registries) {
        this.refunds.clear();
        this.quarantined.clear();
        ListTag invalid = tag.getList(TAG_QUARANTINE, Tag.TAG_COMPOUND);
        for (int i = 0; i < invalid.size(); i++) this.quarantined.add(invalid.getCompound(i).copy());
        ListTag balances = tag.getList(TAG_REFUNDS, Tag.TAG_COMPOUND);
        for (int i = 0; i < balances.size(); i++) {
            CompoundTag saved = balances.getCompound(i);
            try {
                GenericStack key = GenericStack.readTag(registries, saved.getCompound("Key"));
                BigInteger amount = new BigInteger(saved.getString("Amount"));
                if (key == null || amount.signum() <= 0) throw new IllegalArgumentException();
                this.refunds.add(new RefundBalance(key.what(), amount));
            } catch (RuntimeException ex) { this.quarantined.add(saved.copy()); }
        }
        ListTag pending = tag.getList(TAG_PENDING, Tag.TAG_COMPOUND);
        for (int i = 0; i < pending.size(); i++) {
            CompoundTag saved = pending.getCompound(i);
            try {
                long copies = saved.getLong("Remaining");
                ListTag inputs = saved.getList("Inputs", Tag.TAG_COMPOUND);
                if (copies <= 0 || inputs.isEmpty()) throw new IllegalArgumentException();
                List<RefundBalance> decoded = new ArrayList<>();
                for (int j = 0; j < inputs.size(); j++) {
                    GenericStack input = GenericStack.readTag(registries, inputs.getCompound(j).getCompound("Input"));
                    if (input == null || input.amount() <= 0) throw new IllegalArgumentException();
                    decoded.add(new RefundBalance(input.what(), BigInteger.valueOf(input.amount()).multiply(BigInteger.valueOf(copies))));
                }
                this.refunds.addAll(decoded);
            } catch (RuntimeException ex) { this.quarantined.add(saved.copy()); }
        }
    }
}
