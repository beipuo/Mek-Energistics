package com.beipuo.mekenergistics.upgrade;

import mekanism.common.tile.base.TileEntityMekanism;

public interface CatalogFactoryUpgradeAdapter extends MeUpgradeRecipeMachineAdapter,
        MekanismFactoryUpgradeProfiles.FactoryIoAccess {
    TileEntityMekanism meUpgradeTile();

    @Override
    default MeUpgradeMachineProfile<?> getMeUpgradeProfile() {
        MeUpgradeMachineProfile<?> profile = MekanismFactoryUpgradeProfiles.forTile(meUpgradeTile(), this);
        return profile != null ? profile : NativeMachineIoProfiles.forTile(meUpgradeTile());
    }
}
