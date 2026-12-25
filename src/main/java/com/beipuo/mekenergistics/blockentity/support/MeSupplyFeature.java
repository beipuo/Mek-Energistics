package com.beipuo.mekenergistics.blockentity.support;

import appeng.api.networking.IGrid;
import appeng.api.stacks.AEKey;
import com.beipuo.mekenergistics.blockentity.support.io.MeInputLayout;
import java.util.Set;
import net.minecraft.world.level.Level;

final class MeSupplyFeature {
    interface Context {
        boolean isInterfaceMode();
        MeInterfaceStock stock();
        IGrid getGrid();
        Level level();
        MeInputLayout patternInputLayout();
        boolean isEnabledByRedstone();
        Set<AEKey> keysBesideSupply();
        boolean isInterfaceOnly();
        boolean drainInterface();
    }

    private final Context host;

    MeSupplyFeature(Context host) {
        this.host = host;
    }


    boolean processInterfaceMode() {
        if (!host.isInterfaceMode()) {
            return false;
        }
        boolean changed = host.stock().process(host.getGrid(), host.level(), host.patternInputLayout(),
                host.isEnabledByRedstone(), host.keysBesideSupply());
        return host.isInterfaceOnly() && host.drainInterface() || changed;
    }
}
