package com.beipuo.mekenergistics.blockentity.support;

import appeng.api.config.Actionable;
import appeng.api.config.PowerMultiplier;
import appeng.api.networking.energy.IEnergySource;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import appeng.api.storage.StorageHelper;
import net.minecraft.network.chat.Component;

/** Network storage whose real extractions cost AE power, like those of an ME Interface. */
record MePoweredStorage(MEStorage storage, IEnergySource energy) implements MEStorage {
    /** Whether the stored power covers extracting all inputs together, priced like the extraction itself. */
    static boolean canPay(IEnergySource energy, KeyCounter[] inputs) {
        double required = 0;
        for (KeyCounter input : inputs) {
            for (var entry : input) {
                required += entry.getLongValue() / Math.max(1.0, entry.getKey().getAmountPerOperation());
            }
        }
        return energy.extractAEPower(required, Actionable.SIMULATE, PowerMultiplier.CONFIG) >= required - 0.001;
    }

    @Override
    public long extract(AEKey what, long amount, Actionable mode, IActionSource source) {
        return mode == Actionable.SIMULATE ? this.storage.extract(what, amount, mode, source)
                : StorageHelper.poweredExtraction(this.energy, this.storage, what, amount, source, mode);
    }

    @Override
    public long insert(AEKey what, long amount, Actionable mode, IActionSource source) {
        return this.storage.insert(what, amount, mode, source);
    }

    @Override
    public boolean isPreferredStorageFor(AEKey what, IActionSource source) {
        return this.storage.isPreferredStorageFor(what, source);
    }

    @Override
    public void getAvailableStacks(KeyCounter out) {
        this.storage.getAvailableStacks(out);
    }

    @Override
    public Component getDescription() {
        return this.storage.getDescription();
    }
}
