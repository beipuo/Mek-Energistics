package com.beipuo.mekenergistics.blockentity.support;

import appeng.api.config.Actionable;
import appeng.api.config.PowerMultiplier;
import appeng.api.config.PowerUnit;
import appeng.api.networking.IGrid;
import com.beipuo.mekenergistics.config.MekEnergisticsConfig;
import mekanism.api.energy.IEnergyContainer;
import org.jetbrains.annotations.Nullable;

/** Prepay into the real FE buffer before Mekanism opens a recipe transaction. */
final class MeNetworkEnergyHelper {
    private MeNetworkEnergyHelper() {
    }

    static void refillLocalEnergy(@Nullable IEnergyContainer buffer, IGrid grid) {
        if (buffer == null) return;
        long stored = buffer.getAmountAsLong();
        long capacity = buffer.getCapacityAsLong();
        // Mekanism 10.8 sizes its machine buffers for at least four ticks of use,
        // including the parallel processes of a factory. Leave room for local power
        // when the server prefers it, and avoid a network walk on every recipe check.
        boolean preferNetwork = MekEnergisticsConfig.preferNetworkEnergy();
        long threshold = Math.ceilDiv(capacity, preferNetwork ? 2 : 4);
        if (stored >= threshold) return;
        long target = preferNetwork ? capacity : Math.ceilDiv(capacity, 2);
        long requested = Math.min(Integer.MAX_VALUE, target - stored);
        var energy = grid.getEnergyService();
        double available = energy.extractAEPower(PowerUnit.FE.convertTo(PowerUnit.AE, requested),
                Actionable.SIMULATE, PowerMultiplier.ONE);
        // Never withdraw a fractional FE that the machine cannot store.
        long offered = Math.min(requested, (long) PowerUnit.AE.convertTo(PowerUnit.FE, available));
        if (offered <= 0) return;

        double required = PowerUnit.FE.convertTo(PowerUnit.AE, offered);
        double paid = energy.extractAEPower(required, Actionable.MODULATE, PowerMultiplier.ONE);
        long credited = paid >= required ? offered : (long) PowerUnit.AE.convertTo(PowerUnit.FE, paid);
        if (credited > 0) buffer.setEnergy(stored + credited, null);
        double remainder = paid - PowerUnit.FE.convertTo(PowerUnit.AE, credited);
        if (remainder > 0) energy.injectPower(remainder, Actionable.MODULATE);
    }
}
