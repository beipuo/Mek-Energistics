package com.beipuo.mekenergistics.blockentity.compat.mekmm.machine;

import appeng.api.util.AECableType;
import com.beipuo.mekenergistics.blockentity.api.AeOutputMode;
import com.beipuo.mekenergistics.blockentity.api.MeNativeRecipeMachine;
import com.beipuo.mekenergistics.common.machine.MeMekanismMachine;
import com.beipuo.mekenergistics.blockentity.support.MeRecipeMachineAeSupport;
import com.beipuo.mekenergistics.blockentity.support.io.MeInputLayout;
import com.beipuo.mekenergistics.blockentity.support.io.MeOutputPort;
import com.jerry.mekmm.common.tile.machine.TileEntityReplicator;
import mekanism.api.IContentsListener;
import mekanism.common.capabilities.holder.chemical.IChemicalTankHolder;
import mekanism.common.capabilities.holder.slot.IInventorySlotHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class MeReplicatorBlockEntity extends TileEntityReplicator implements MeNativeRecipeMachine {
    @Override
    public AECableType getCableConnectionType(Direction dir) {
        return AECableType.SMART;
    }

    private MeMekmmItemChemicalMachineSupport<MeReplicatorBlockEntity> meSupport;

    public MeReplicatorBlockEntity(MeMekanismMachine machine, BlockPos pos, BlockState state) {
        super(pos, state);
        meSupport();
    }

    @NotNull
    @Override
    public IChemicalTankHolder getInitialChemicalTanks(IContentsListener listener, IContentsListener recipeCacheListener, IContentsListener recipeCacheUnpauseListener) {
        IChemicalTankHolder original = super.getInitialChemicalTanks(listener, recipeCacheListener, recipeCacheUnpauseListener);
        return this.meSupport().captureChemicalTank(original);
    }

    @Nullable
    @Override
    protected IInventorySlotHolder getInitialInventory(IContentsListener listener, IContentsListener recipeCacheListener, IContentsListener recipeCacheUnpauseListener) {
        IInventorySlotHolder original = super.getInitialInventory(listener, recipeCacheListener, recipeCacheUnpauseListener);
        return this.meSupport().withPatternSlots(original);
    }

    @Override
    protected boolean onUpdateServer() {
        return this.meSupport().processPatternIo(super.onUpdateServer());
    }

    @Override
    public mekanism.api.recipes.cache.CachedRecipe<com.jerry.mekmm.api.recipes.basic.MMBasicItemStackChemicalToItemStackRecipe> createNewCachedRecipe(
            @NotNull com.jerry.mekmm.api.recipes.basic.MMBasicItemStackChemicalToItemStackRecipe recipe, int cacheIndex) {
        return this.meSupport().wrapRecipeEnergy(getEnergyContainer(), super.createNewCachedRecipe(recipe, cacheIndex));
    }

    private MeMekmmItemChemicalMachineSupport<MeReplicatorBlockEntity> meSupport() {
        if (this.meSupport == null) {
            this.meSupport = new MeMekmmItemChemicalMachineSupport<>(this, MeMekanismMachine.REPLICATOR);
        }
        return this.meSupport;
    }

    @Override public MeInputLayout getPatternInputLayout() { return this.meSupport().inputLayout(); }
    @Override public java.util.List<? extends MeOutputPort> getPatternOutputPorts() { return this.meSupport().outputPorts(); }
    @Override public MeMekanismMachine getMachine() { return this.meSupport().getMachine(); }
    @Override public MeRecipeMachineAeSupport<?> getRecipeAeSupport() { return this.meSupport().aeSupport(); }
    @Override public AeOutputMode getAeOutputMode() { return this.meSupport().getAeOutputMode(); }
    @Override public void cycleAeOutputMode() { this.meSupport().cycleAeOutputMode(); }
    @Override public void restoreAeOutputMode(AeOutputMode mode) { meSupport().restoreAeOutputMode(mode); }
}
