package com.beipuo.mekenergistics.mixin;

import com.beipuo.mekenergistics.upgrade.MeUpgradeComponentState;
import com.jerry.mekaf.common.upgrade.ChemicalToChemicalUpgradeData;
import com.jerry.mekaf.common.upgrade.ChemicalToItemUpgradeData;
import com.jerry.mekaf.common.upgrade.ItemToChemicalUpgradeData;
import java.util.List;
import mekanism.api.energy.IEnergyContainer;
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

/** Upgrade data that does not extend Mekanism's MachineUpgradeData; its subclasses share these constructors. */
@Mixin(value = {ChemicalToChemicalUpgradeData.class, ChemicalToItemUpgradeData.class, ItemToChemicalUpgradeData.class}, remap = false)
public abstract class MekmmChemicalUpgradeDataMixin {
    @Shadow(remap = false) @Final public CompoundTag components;

    @Inject(method = "<init>(Lnet/minecraft/core/HolderLookup$Provider;ZLmekanism/common/tile/interfaces/IRedstoneControl$RedstoneControl;Lmekanism/api/energy/IEnergyContainer;[ILmekanism/common/inventory/slot/EnergyInventorySlot;Ljava/util/List;Ljava/util/List;ZLjava/util/List;)V",
            at = @At("RETURN"))
    private void mekenergistics$captureMeState(HolderLookup.Provider registries, boolean redstone,
            RedstoneControl control, IEnergyContainer energy, int[] progress, EnergyInventorySlot energySlot,
            List<?> inputs, List<?> outputs, boolean sorting,
            List<ITileComponent> sourceComponents, CallbackInfo ci) {
        MeUpgradeComponentState.captureTierState(this.components, registries, sourceComponents);
    }
}
