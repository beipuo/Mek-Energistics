package com.beipuo.mekenergistics.blockentity.compat.mekmm.machine;

import appeng.api.util.AECableType;
import com.beipuo.mekenergistics.blockentity.api.AeOutputMode;
import com.beipuo.mekenergistics.blockentity.api.MeNativeRecipeMachine;
import com.beipuo.mekenergistics.blockentity.api.MePatternIoVariant;
import com.beipuo.mekenergistics.blockentity.support.MeRecipeMachineAeSupport;
import com.beipuo.mekenergistics.blockentity.support.io.MeInputLayout;
import com.beipuo.mekenergistics.blockentity.support.io.MeMachineIoAdapter;
import com.beipuo.mekenergistics.blockentity.support.io.MeOutputPort;
import com.beipuo.mekenergistics.common.machine.MeMekanismMachine;
import com.beipuo.mekenergistics.mixin.TileEntityLargeRotaryCondensentratorAccessor;
import com.jerry.meklm.common.tile.machine.TileEntityLargeRotaryCondensentrator;
import java.util.List;
import mekanism.api.IContentsListener;
import mekanism.api.RelativeSide;
import mekanism.api.recipes.RotaryRecipe;
import mekanism.api.recipes.cache.CachedRecipe;
import mekanism.common.capabilities.holder.energy.EnergyContainerHelper;
import mekanism.common.capabilities.holder.energy.IEnergyContainerHolder;
import mekanism.common.capabilities.holder.slot.IInventorySlotHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;

public class MeLargeRotaryCondensentratorBlockEntity extends TileEntityLargeRotaryCondensentrator
        implements MeNativeRecipeMachine, MePatternIoVariant {
    @Override
    public AECableType getCableConnectionType(Direction dir) {
        return AECableType.SMART;
    }

    private MeRecipeMachineAeSupport<MeLargeRotaryCondensentratorBlockEntity> aeSupport;
    private AeOutputMode outputMode = AeOutputMode.BOTH;

    public MeLargeRotaryCondensentratorBlockEntity(MeMekanismMachine machine, BlockPos pos, BlockState state) {
        super(pos, state);
    }

    private MeRecipeMachineAeSupport<MeLargeRotaryCondensentratorBlockEntity> support() {
        if (this.aeSupport == null) {
            this.aeSupport = new MeRecipeMachineAeSupport<>(this);
        }
        return this.aeSupport;
    }

    @Override
    public MeRecipeMachineAeSupport<MeLargeRotaryCondensentratorBlockEntity> getRecipeAeSupport() {
        return support();
    }

    @NotNull
    @Override
    protected IEnergyContainerHolder getInitialEnergyContainers(IContentsListener listener,
            IContentsListener recipeCacheListener, IContentsListener recipeCacheUnpauseListener) {
        EnergyContainerHelper builder = EnergyContainerHelper.forSide(this.facingSupplier);
        var energy = new MeRecipeMachineAeSupport.AeBackedEnergyContainer<TileEntityLargeRotaryCondensentrator>(
                this, support(), recipeCacheUnpauseListener);
        ((TileEntityLargeRotaryCondensentratorAccessor) this).mekenergistics$setEnergyContainer(energy);
        builder.addContainer(energy, RelativeSide.BACK);
        return builder.build();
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
    public CachedRecipe<RotaryRecipe> createNewCachedRecipe(@NotNull RotaryRecipe recipe, int cacheIndex) {
        return support().wrapRecipeEnergy(getEnergyContainer(), super.createNewCachedRecipe(recipe, cacheIndex));
    }

    @Override
    public MeInputLayout getPatternInputLayout() {
        return MeInputLayout.unordered(List.of(getMode()
                ? MeMachineIoAdapter.fluidInput(this.fluidTank)
                : MeMachineIoAdapter.chemicalInput(this.chemicalTank)));
    }

    @Override
    public List<? extends MeOutputPort> getPatternOutputPorts() {
        return List.of(getMode()
                ? MeMachineIoAdapter.chemicalOutput(this.chemicalTank)
                : MeMachineIoAdapter.fluidOutput(this.fluidTank));
    }

    @Override public MeMekanismMachine getMachine() { return MeMekanismMachine.LARGE_ROTARY_CONDENSENTRATOR; }
    @Override public AeOutputMode getAeOutputMode() { return this.outputMode; }
    @Override public void cycleAeOutputMode() { this.outputMode = this.outputMode.next(); setChanged(); }
    @Override public Object getPatternIoVariant() { return getMode(); }
    @Override public void restoreAeOutputMode(AeOutputMode mode) { this.outputMode = mode; }
}
