package com.beipuo.mekenergistics.blockentity.compat.meke.factory;

import com.beipuo.mekenergistics.blockentity.support.MeFactoryAeSupport;
import com.beipuo.mekenergistics.blockentity.api.MeFactoryIoOwner;
import com.beipuo.mekenergistics.blockentity.support.io.MeInputLayout;
import com.beipuo.mekenergistics.blockentity.support.io.MeMachineIoAdapter;
import com.beipuo.mekenergistics.common.machine.MeMekanismMachine;
import com.beipuo.mekenergistics.mixin.TileEntityExtraDissolvingFactoryAccessor;
import com.beipuo.mekenergistics.registry.ModBlocks;
import com.jerry.mekextras.common.integration.mekaf.tile.factory.TileEntityExtraDissolvingFactory;
import java.util.List;
import mekanism.api.IContentsListener;
import mekanism.api.inventory.IInventorySlot;
import mekanism.common.capabilities.holder.slot.IInventorySlotHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;

public class MeExtraAdvancedDissolvingFactoryBlockEntity extends TileEntityExtraDissolvingFactory implements MeFactoryIoOwner {
    private final MeMekanismMachine machine;
    private MeFactoryAeSupport aeSupport;

    public MeExtraAdvancedDissolvingFactoryBlockEntity(MeMekanismMachine machine, BlockPos pos, BlockState state) {
        super(ModBlocks.getMachineBlock(machine), pos, state,
                com.beipuo.mekenergistics.compat.mekmm.MekanismMoreMachineAdvancedCompat.advancedFactoryType(machine));
        this.machine = machine;
    }

    @NotNull @Override protected IInventorySlotHolder getInitialInventory(IContentsListener listener) { return withPatternSlots(super.getInitialInventory(listener)); }
    @Override public List<IInventorySlot> meInputSlots() { return this.inputItemSlots; }
    @Override public List<IInventorySlot> meOutputSlots() { return java.util.Collections.emptyList(); }
    @Override public List<? extends mekanism.api.chemical.IChemicalTank> meChemicalInputTanks() { return List.of(this.chemicalTank); }
    @Override public List<? extends mekanism.api.chemical.IChemicalTank> meChemicalOutputTanks() { return this.outputChemicalTanks; }
    @Override public MeInputLayout getPatternInputLayout() {
        return MeInputLayout.unordered(List.of(
                MeMachineIoAdapter.autoSortedFactoryItemInput(this.inputItemSlots),
                MeMachineIoAdapter.chemicalInput(this.chemicalTank),
                MeMachineIoAdapter.itemInput(
                        ((TileEntityExtraDissolvingFactoryAccessor) this).mekenergistics$getChemicalInputSlot())));
    }
    @Override public void unpauseRecipeMonitors() { for (var monitor : this.recipeCacheLookupMonitors) monitor.unpause(); }
    @Override public MeFactoryAeSupport getAeSupport() { if (this.aeSupport == null) this.aeSupport = new MeFactoryAeSupport(this); return this.aeSupport; }
    @Override public MeMekanismMachine getMachine() { return this.machine; }
    @Override public Level getOwnerLevel() { return getLevel(); }
    @Override public mekanism.api.recipes.cache.CachedRecipe<mekanism.api.recipes.ChemicalDissolutionRecipe> createNewCachedRecipe(@NotNull mekanism.api.recipes.ChemicalDissolutionRecipe recipe, int cacheIndex) { return MeFactoryAeSupport.withAeRecipeEnergy(this, this.energyContainer, super.createNewCachedRecipe(recipe, cacheIndex)); }
    @Override protected boolean onUpdateServer() { return getAeSupport().processPatternIo(super.onUpdateServer()); }
}
