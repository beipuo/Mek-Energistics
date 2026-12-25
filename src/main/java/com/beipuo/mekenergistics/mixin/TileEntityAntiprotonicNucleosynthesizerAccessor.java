package com.beipuo.mekenergistics.mixin;

import mekanism.common.inventory.slot.InputInventorySlot;
import mekanism.common.inventory.slot.OutputInventorySlot;
import mekanism.common.inventory.slot.ChemicalInventorySlot;
import mekanism.common.tile.machine.TileEntityAntiprotonicNucleosynthesizer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = TileEntityAntiprotonicNucleosynthesizer.class, remap = false)
public interface TileEntityAntiprotonicNucleosynthesizerAccessor {
    @Accessor("inputSlot")
    InputInventorySlot mekenergistics$getInputSlot();

    @Accessor("outputSlot")
    OutputInventorySlot mekenergistics$getOutputSlot();

    @Accessor("gasInputSlot")
    ChemicalInventorySlot mekenergistics$getGasInputSlot();
}
