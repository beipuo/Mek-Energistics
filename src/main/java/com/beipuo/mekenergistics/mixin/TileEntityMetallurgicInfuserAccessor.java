package com.beipuo.mekenergistics.mixin;

import mekanism.common.inventory.slot.InputInventorySlot;
import mekanism.common.inventory.slot.OutputInventorySlot;
import mekanism.common.inventory.slot.ChemicalInventorySlot;
import mekanism.common.tile.machine.TileEntityMetallurgicInfuser;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = TileEntityMetallurgicInfuser.class, remap = false)
public interface TileEntityMetallurgicInfuserAccessor {
    @Accessor("inputSlot")
    InputInventorySlot mekenergistics$getInputSlot();

    @Accessor("outputSlot")
    OutputInventorySlot mekenergistics$getOutputSlot();

    @Accessor("infusionSlot")
    ChemicalInventorySlot mekenergistics$getInfusionSlot();
}
