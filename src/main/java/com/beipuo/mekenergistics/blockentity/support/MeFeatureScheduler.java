package com.beipuo.mekenergistics.blockentity.support;

import com.beipuo.mekenergistics.blockentity.api.AeOutputMode;
import com.beipuo.mekenergistics.blockentity.api.MeAeMachine;

final class MeFeatureScheduler {
    interface Context {
        boolean isInterfaceMode();
        void wakeAeTickerIfIdle();
        boolean isInterfaceOnly();
        MeInterfaceStock stock();
        boolean hasPatternOutputBacklog(AeOutputMode mode);
        boolean drainPatternOutputs(AeOutputMode mode);
        boolean buffered();
        boolean isPatternBusy();
        boolean isEnabledByRedstone();
        boolean online();
        boolean refill();
        void dirty();
        boolean processPassiveCrafting(int cards);
        boolean processInterfaceMode();
    }

    private final Context host;

    MeFeatureScheduler(Context host) {
        this.host = host;
    }

    /**
     * Spaces out block-entity attempts to empty outputs into a network that takes nothing. Each
     * attempt walks the whole ME storage, and the AE ticker already backs off the same way.
     */
    static final class OutputRetry {
        private int countdown;
        private int delay;

        boolean delayed() {
            if (this.countdown <= 0) {
                return false;
            }
            this.countdown--;
            return true;
        }

        void finish(boolean progressed) {
            if (progressed) {
                reset();
                return;
            }
            this.delay = Math.min(MAX_IDLE_TICK_RATE, Math.max(1, this.delay * 2));
            this.countdown = this.delay;
        }

        void reset() {
            this.countdown = 0;
            this.delay = 0;
        }
    }

    static final int MAX_IDLE_TICK_RATE = 20;
    final OutputRetry outputRetry = new OutputRetry();

    boolean processPatternModeTick(MeAeMachine machine, AeOutputMode mode, boolean sendUpdatePacket) {
        if (host.isInterfaceMode()) {
            // Only the AE ticker supplies the machine.
            host.wakeAeTickerIfIdle();
            if (host.isInterfaceOnly()) {
                return sendUpdatePacket;
            }
        } else if (host.stock().crafting().hasOrders()) {
            // The interface upgrade was removed while an order was running.
            host.stock().crafting().cancelAll();
        }
        boolean changed = sendUpdatePacket;
        if (host.hasPatternOutputBacklog(mode)) {
            if (outputRetry.delayed()) {
                return changed;
            }
            boolean drained = host.drainPatternOutputs(mode);
            outputRetry.finish(drained);
            changed |= drained;
            if (host.hasPatternOutputBacklog(mode)) {
                return changed;
            }
        } else {
            outputRetry.reset();
        }
        if (host.buffered()) {
            if (!host.isPatternBusy() && host.isEnabledByRedstone() && host.online()
                    && host.refill()) {
                host.dirty();
                changed = true;
            }
            if (host.buffered()) return changed;
        }
        if (machine.hasPassiveCraftingUpgrade()) {
            changed |= host.processPassiveCrafting(machine.getPassiveCraftingCards());
        }
        return changed;
    }

    boolean processOutputTick(AeOutputMode mode) {
        boolean changed = host.processInterfaceMode();
        if (!host.isInterfaceOnly()) {
            changed |= host.drainPatternOutputs(mode);
        }
        return changed;
    }
}
