package com.beipuo.mekenergistics.blockentity.support;

/** Refill below the low-water mark, leaving headroom when local power is preferred. */
final class MeEnergyRefillPolicy {
    private MeEnergyRefillPolicy() {
    }

    static long requestedFe(long stored, long capacity, boolean preferNetwork) {
        // Mekanism sizes its machine buffers for at least four ticks of use.
        long threshold = Math.ceilDiv(capacity, preferNetwork ? 2 : 4);
        if (stored >= threshold) return 0;
        long target = preferNetwork ? capacity : Math.ceilDiv(capacity, 2);
        return Math.min(Integer.MAX_VALUE, target - stored);
    }
}
