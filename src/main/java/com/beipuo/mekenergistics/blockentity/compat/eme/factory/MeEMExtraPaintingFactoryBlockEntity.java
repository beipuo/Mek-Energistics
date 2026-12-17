package com.beipuo.mekenergistics.blockentity.compat.eme.factory;

import com.beipuo.mekenergistics.blockentity.support.MeFactoryAeSupport;
import com.beipuo.mekenergistics.blockentity.support.io.MeInputLayout;
import com.beipuo.mekenergistics.blockentity.support.io.MeMachineIoAdapter;
import com.beipuo.mekenergistics.common.machine.MeMekanismMachine;
import com.beipuo.mekenergistics.registry.ModBlocks;
import io.github.masyumero.emextras.common.integration.mekaf.tile.factory.TileEntityEMExtraPaintingFactory;
import java.util.List;
import mekanism.api.IContentsListener;
import mekanism.api.inventory.IInventorySlot;
import mekanism.api.recipes.ItemStackChemicalToItemStackRecipe;
import mekanism.api.recipes.cache.CachedRecipe;
import mekanism.common.capabilities.holder.slot.IInventorySlotHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;

/** AE adapter for EMEKE MekAF painting factories. */
public class MeEMExtraPaintingFactoryBlockEntity extends TileEntityEMExtraPaintingFactory implements MeEvolvedMekanismExtrasFactoryAeMachine {
    private final MeMekanismMachine machine;
    private MeFactoryAeSupport aeSupport;
    public MeEMExtraPaintingFactoryBlockEntity(MeMekanismMachine machine, BlockPos pos, BlockState state) { super(ModBlocks.getMachineBlock(machine), pos, state); this.machine = machine; }
    @Override protected IInventorySlotHolder getInitialInventory(IContentsListener listener) { return withPatternSlots(super.getInitialInventory(listener)); }
    @Override public List<IInventorySlot> meInputSlots() { return this.inputItemSlots; }
    @Override public List<IInventorySlot> meOutputSlots() { return this.outputItemSlots; }
    @Override public void unpauseRecipeMonitors() { for (var monitor : this.recipeCacheLookupMonitors) monitor.unpause(); }
    @Override public MeFactoryAeSupport getAeSupport() { if (aeSupport == null) aeSupport = new MeFactoryAeSupport(this); return aeSupport; }
    @Override public MeMekanismMachine getMachine() { return machine; }
    @Override public Level getOwnerLevel() { return getLevel(); }
    @Override public MeInputLayout getPatternInputLayout() {
        return MeInputLayout.unordered(List.of(
                MeMachineIoAdapter.autoSortedFactoryItemInput(this.inputItemSlots),
                MeMachineIoAdapter.chemicalInput(this.chemicalTank),
                MeMachineIoAdapter.itemInput(getExtraSlot())));
    }
    @Override public CachedRecipe<ItemStackChemicalToItemStackRecipe> createNewCachedRecipe(@NotNull ItemStackChemicalToItemStackRecipe r, int i) { return MeFactoryAeSupport.withAeRecipeEnergy(this, this.energyContainer, super.createNewCachedRecipe(r, i)); }
    @Override protected boolean onUpdateServer() { return getAeSupport().processPatternIo(super.onUpdateServer()); }
}
