package com.beipuo.mekenergistics.blockentity.compat.meke.factory;

import com.beipuo.mekenergistics.blockentity.api.MeFactoryIoOwner;
import com.beipuo.mekenergistics.blockentity.support.MeFactoryAeSupport;
import com.beipuo.mekenergistics.blockentity.support.io.MeInputLayout;
import com.beipuo.mekenergistics.blockentity.support.io.MeMachineIoAdapter;
import com.beipuo.mekenergistics.common.machine.MeMekanismMachine;
import com.beipuo.mekenergistics.mixin.TileEntityExtraPressingFactoryAccessor;
import com.beipuo.mekenergistics.registry.ModBlocks;
import com.jerry.mekextras.common.integration.mekmm.tile.factory.TileEntityExtraPressingFactory;
import java.util.List;
import mekanism.api.IContentsListener;
import mekanism.api.inventory.IInventorySlot;
import mekanism.common.capabilities.holder.slot.IInventorySlotHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;

/** AE-backed Mekanism Extras pressing factory with positional three-input routing. */
public class MeExtraPressingFactoryBlockEntity extends TileEntityExtraPressingFactory implements MeFactoryIoOwner {
    private final MeMekanismMachine machine;
    private MeFactoryAeSupport aeSupport;

    public MeExtraPressingFactoryBlockEntity(MeMekanismMachine machine, BlockPos pos, BlockState state) {
        super(ModBlocks.getMachineBlock(machine), pos, state);
        this.machine = machine;
    }

    @NotNull
    @Override
    protected IInventorySlotHolder getInitialInventory(IContentsListener listener) {
        return withPatternSlots(super.getInitialInventory(listener));
    }

    @Override
    public List<IInventorySlot> meInputSlots() {
        return this.inputSlots;
    }

    @Override
    public List<IInventorySlot> meOutputSlots() {
        return this.outputSlots;
    }

    @Override
    public MeInputLayout getPatternInputLayout() {
        TileEntityExtraPressingFactoryAccessor pressing = (TileEntityExtraPressingFactoryAccessor) this;
        return MeInputLayout.lanes(List.of(
                List.of(MeMachineIoAdapter.autoSortedFactoryItemInput(this.inputSlots)),
                List.of(MeMachineIoAdapter.itemInput(pressing.mekenergistics$getSecondarySlot())),
                List.of(MeMachineIoAdapter.itemInput(pressing.mekenergistics$getTertiarySlot()))));
    }

    @Override
    public void unpauseRecipeMonitors() {
        for (var monitor : this.recipeCacheLookupMonitors) {
            if (monitor != null) {
                monitor.unpause();
            }
        }
    }

    @Override
    public MeFactoryAeSupport getAeSupport() {
        if (this.aeSupport == null) {
            this.aeSupport = new MeFactoryAeSupport(this);
        }
        return this.aeSupport;
    }

    @Override
    public MeMekanismMachine getMachine() {
        return this.machine;
    }

    @Override
    public Level getOwnerLevel() {
        return getLevel();
    }

    @Override
    public mekanism.api.recipes.cache.CachedRecipe<com.jerry.mekmm.api.recipes.TripleItemToItemRecipe>
            createNewCachedRecipe(@NotNull com.jerry.mekmm.api.recipes.TripleItemToItemRecipe recipe, int cacheIndex) {
        return MeFactoryAeSupport.withAeRecipeEnergy(this, getEnergyContainer(),
                super.createNewCachedRecipe(recipe, cacheIndex));
    }

    @Override
    protected boolean onUpdateServer() {
        return getAeSupport().processPatternIo(super.onUpdateServer());
    }
}
