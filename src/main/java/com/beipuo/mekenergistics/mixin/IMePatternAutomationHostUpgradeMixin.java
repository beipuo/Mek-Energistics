package com.beipuo.mekenergistics.mixin;

import com.beipuo.mekenergistics.api.upgrade.IMePatternAutomationHost;
import com.beipuo.mekenergistics.upgrade.MeUpgradeRecipeMachineAdapter;
import mekanism.common.tile.base.TileEntityMekanism;
import org.spongepowered.asm.mixin.Mixin;

/**
 * Adds the ME-upgrade adapter only to tiles that actually implement the public SPI, not to every
 * {@link TileEntityMekanism}.
 */
@Mixin(IMePatternAutomationHost.class)
public interface IMePatternAutomationHostUpgradeMixin extends MeUpgradeRecipeMachineAdapter {
}
