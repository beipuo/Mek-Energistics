package com.beipuo.mekenergistics.mixin;

import com.beipuo.mekenergistics.upgrade.MeUpgradeComponentState;
import com.jerry.mekaf.common.upgrade.PRCUpgradeData;
import java.util.List;
import mekanism.api.chemical.IChemicalTank;
import mekanism.api.energy.IEnergyContainer;
import mekanism.common.capabilities.fluid.BasicFluidTank;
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

/** Carries ME state through pressurized reaction chamber upgrades. */
@Mixin(value = PRCUpgradeData.class, remap = false)
public abstract class MekmmReactionUpgradeDataMixin {
    @Shadow(remap = false) @Final public CompoundTag components;

    @Inject(method = "<init>(Lnet/minecraft/core/HolderLookup$Provider;ZLmekanism/common/tile/interfaces/IRedstoneControl$RedstoneControl;Lmekanism/api/energy/IEnergyContainer;[ILmekanism/common/inventory/slot/EnergyInventorySlot;Lmekanism/api/chemical/IChemicalTank;Lmekanism/common/capabilities/fluid/BasicFluidTank;Ljava/util/List;Ljava/util/List;Lmekanism/api/chemical/IChemicalTank;ZLjava/util/List;)V",
            at = @At("RETURN"))
    private void mekenergistics$captureMeState(HolderLookup.Provider registries, boolean redstone,
            RedstoneControl control, IEnergyContainer energy, int[] progress, EnergyInventorySlot energySlot,
            IChemicalTank inputTank, BasicFluidTank fluidTank,
            List<?> inputs, List<?> outputs, IChemicalTank outputTank, boolean sorting,
            List<ITileComponent> sourceComponents, CallbackInfo ci) {
        MeUpgradeComponentState.captureTierState(this.components, registries, sourceComponents);
    }
}
