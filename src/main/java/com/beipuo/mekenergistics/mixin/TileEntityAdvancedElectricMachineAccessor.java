package com.beipuo.mekenergistics.mixin;

import mekanism.common.inventory.slot.InputInventorySlot;
import mekanism.common.inventory.slot.OutputInventorySlot;
import mekanism.common.inventory.slot.ChemicalInventorySlot;
import mekanism.common.tile.prefab.TileEntityAdvancedElectricMachine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = TileEntityAdvancedElectricMachine.class, remap = false)
public interface TileEntityAdvancedElectricMachineAccessor {
    @Accessor("inputSlot")
    InputInventorySlot mekenergistics$getInputSlot();

    @Accessor("outputSlot")
    OutputInventorySlot mekenergistics$getOutputSlot();

    @Accessor("secondarySlot")
    ChemicalInventorySlot mekenergistics$getSecondarySlot();
}
