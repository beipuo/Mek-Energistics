package com.beipuo.mekenergistics.mixin;

import com.beipuo.mekenergistics.upgrade.MeUpgradeRecipeMachineAdapter;
import mekanism.common.tile.interfaces.ISideConfiguration;
import org.spongepowered.asm.mixin.Mixin;

/** Gives standard Mekanism I/O machines the common ME upgrade runtime. */
@Mixin(value = ISideConfiguration.class, remap = false)
public interface ISideConfigurationMeUpgradeMixin extends MeUpgradeRecipeMachineAdapter {
}
