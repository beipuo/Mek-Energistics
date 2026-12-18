package com.beipuo.mekenergistics.mixin;

import com.beipuo.mekenergistics.upgrade.MeUpgradeComponentState;
import com.jerry.mekaf.common.upgrade.NutritionLiquifyingUpgradeData;
import java.util.List;
import mekanism.api.energy.IEnergyContainer;
import mekanism.api.fluid.IExtendedFluidTank;
import mekanism.common.inventory.slot.EnergyInventorySlot;
import mekanism.common.tile.component.ITileComponent;
import mekanism.common.tile.interfaces.IRedstoneControl.RedstoneControl;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Carries ME state through nutritional liquifier upgrades. */
@Mixin(value = NutritionLiquifyingUpgradeData.class, remap = false)
public abstract class MekmmNutritionLiquifyingUpgradeDataMixin {
    @Shadow(remap = false) @Final public CompoundTag components;

    @Inject(method = "<init>(Lnet/minecraft/core/HolderLookup$Provider;ZLmekanism/common/tile/interfaces/IRedstoneControl$RedstoneControl;Lmekanism/api/energy/IEnergyContainer;[ILmekanism/common/inventory/slot/EnergyInventorySlot;Ljava/util/List;Ljava/util/List;Lmekanism/api/fluid/IExtendedFluidTank;ZLjava/util/List;)V",
            at = @At("RETURN"))
    private void mekenergistics$captureMeState(HolderLookup.Provider registries, boolean redstone,
            RedstoneControl control, IEnergyContainer energy, int[] progress, EnergyInventorySlot energySlot,
            List<?> inputs, List<?> outputs, IExtendedFluidTank outputTank, boolean sorting,
            List<ITileComponent> sourceComponents, CallbackInfo ci) {
        MeUpgradeComponentState.captureTierState(this.components, registries, sourceComponents);
    }
}
