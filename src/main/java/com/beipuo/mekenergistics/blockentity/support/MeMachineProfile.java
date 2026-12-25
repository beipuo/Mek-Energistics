package com.beipuo.mekenergistics.blockentity.support;

import appeng.api.stacks.AEKey;
import com.beipuo.mekenergistics.blockentity.api.AeOutputMode;
import com.beipuo.mekenergistics.blockentity.api.MeAeMachine;
import com.beipuo.mekenergistics.blockentity.api.MePatternIoOwner;
import com.beipuo.mekenergistics.blockentity.api.MePatternIoVariant;
import com.beipuo.mekenergistics.blockentity.support.io.MeInputLayout;
import com.beipuo.mekenergistics.blockentity.support.io.MeOutputPort;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import mekanism.common.tile.base.TileEntityMekanism;
import java.util.function.Supplier;

/** Resolves native or SPI ports lazily. Cache structure only, never live contents. */
final class MeMachineProfile {
    private final MePatternIoOwner owner;
    private final TileEntityMekanism ownerTile;
    private final Supplier<Set<AEKey>> suppliedKeys;
    private final Runnable invalidate;
    private final Runnable resetRetry;

    MeMachineProfile(MePatternIoOwner owner, TileEntityMekanism tile, Supplier<Set<AEKey>> suppliedKeys,
            Runnable invalidate, Runnable resetRetry) {
        this.owner = owner;
        this.ownerTile = tile;
        this.suppliedKeys = suppliedKeys;
        this.invalidate = invalidate;
        this.resetRetry = resetRetry;
    }

    void clear() {
        cachedInputLayout = null;
        cachedOutputPorts = null;
    }

    private void invalidateIoCacheIfModeChanged() {
        Object variant = this.ownerTile instanceof MePatternIoVariant owner ? owner.getPatternIoVariant() : null;
        if (!Objects.equals(variant, this.cachedIoVariant)) {
            this.cachedIoVariant = variant;
            invalidate.run();
        }
        if (this.owner instanceof MeAeMachine aeMachine) {
            AeOutputMode mode = aeMachine.getAeOutputMode();
            if (mode != this.cachedIoMode) {
                invalidate.run();
                this.cachedIoMode = mode;
                // Outputs the old mode kept back may be allowed now.
                resetRetry.run();
            }
        }
    }

    private Object cachedIoVariant;
    private AeOutputMode cachedIoMode;
    private List<? extends MeOutputPort> cachedOutputPorts;
    private MeInputLayout cachedInputLayout;

    MeInputLayout patternInputLayout() {
        invalidateIoCacheIfModeChanged();
        if (cachedInputLayout == null) {
            MeInputLayout layout = com.beipuo.mekenergistics.upgrade.NativeMachineIoProfiles.hasConfiguration(ownerTile)
                    ? com.beipuo.mekenergistics.upgrade.NativeMachineIoProfiles.inputLayout(ownerTile)
                    : owner.getPatternInputLayout();
            cachedInputLayout = layout.withSupply(suppliedKeys);
        }
        return cachedInputLayout;
    }

    List<? extends MeOutputPort> patternOutputPorts() {
        invalidateIoCacheIfModeChanged();
        if (cachedOutputPorts == null) {
            cachedOutputPorts = List.copyOf(com.beipuo.mekenergistics.upgrade.NativeMachineIoProfiles.hasConfiguration(ownerTile)
                    ? com.beipuo.mekenergistics.upgrade.NativeMachineIoProfiles.outputPorts(ownerTile)
                    : owner.getPatternOutputPorts());
        }
        return cachedOutputPorts;
    }
}
