package com.beipuo.mekenergistics.blockentity.compat.mekmm.machine;

import appeng.api.util.AECableType;
import com.beipuo.mekenergistics.blockentity.api.AeOutputMode;
import com.beipuo.mekenergistics.blockentity.api.MeNativeRecipeMachine;
import com.beipuo.mekenergistics.blockentity.support.MeRecipeMachineAeSupport;
import com.beipuo.mekenergistics.blockentity.support.io.MeInputLayout;
import com.beipuo.mekenergistics.blockentity.support.io.MeMachineIoAdapter;
import com.beipuo.mekenergistics.blockentity.support.io.MeOutputPort;
import com.beipuo.mekenergistics.common.machine.MeMekanismMachine;
import com.jerry.meklm.common.tile.machine.TileEntityLargeElectrolyticSeparator;
import java.util.List;
import mekanism.api.IContentsListener;
import mekanism.api.recipes.ElectrolysisRecipe;
import mekanism.api.recipes.cache.CachedRecipe;
import mekanism.common.capabilities.holder.slot.IInventorySlotHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;

public class MeLargeElectrolyticSeparatorBlockEntity extends TileEntityLargeElectrolyticSeparator
        implements MeNativeRecipeMachine {
    @Override
    public AECableType getCableConnectionType(Direction dir) {
        return AECableType.SMART;
    }

    private MeRecipeMachineAeSupport<MeLargeElectrolyticSeparatorBlockEntity> aeSupport;
    private AeOutputMode outputMode = AeOutputMode.BOTH;

    public MeLargeElectrolyticSeparatorBlockEntity(MeMekanismMachine machine, BlockPos pos, BlockState state) {
        super(pos, state);
    }

    private MeRecipeMachineAeSupport<MeLargeElectrolyticSeparatorBlockEntity> support() {
        if (this.aeSupport == null) {
            this.aeSupport = new MeRecipeMachineAeSupport<>(this);
        }
        return this.aeSupport;
    }

    @Override
    public MeRecipeMachineAeSupport<MeLargeElectrolyticSeparatorBlockEntity> getRecipeAeSupport() {
        return support();
    }

    @NotNull
    @Override
    protected IInventorySlotHolder getInitialInventory(IContentsListener listener,
            IContentsListener recipeCacheListener, IContentsListener recipeCacheUnpauseListener) {
        return support().withPatternSlots(super.getInitialInventory(
                listener, recipeCacheListener, recipeCacheUnpauseListener));
    }

    @Override
    protected boolean onUpdateServer() {
        return support().processPatternIo(this.outputMode, super.onUpdateServer());
    }

    @NotNull
    @Override
    public CachedRecipe<ElectrolysisRecipe> createNewCachedRecipe(
            @NotNull ElectrolysisRecipe recipe, int cacheIndex) {
        return support().wrapRecipeEnergy(getEnergyContainer(), super.createNewCachedRecipe(recipe, cacheIndex));
    }

    @Override
    public MeInputLayout getPatternInputLayout() {
        return MeInputLayout.unordered(List.of(MeMachineIoAdapter.fluidInput(this.fluidTank)));
    }

    @Override
    public List<? extends MeOutputPort> getPatternOutputPorts() {
        return List.of(
                MeMachineIoAdapter.chemicalOutput(this.leftTank),
                MeMachineIoAdapter.chemicalOutput(this.rightTank));
    }

    @Override public MeMekanismMachine getMachine() { return MeMekanismMachine.LARGE_ELECTROLYTIC_SEPARATOR; }
    @Override public AeOutputMode getAeOutputMode() { return this.outputMode; }
    @Override public void cycleAeOutputMode() { this.outputMode = this.outputMode.next(); setChanged(); }
    @Override public void restoreAeOutputMode(AeOutputMode mode) { this.outputMode = mode; }
}
