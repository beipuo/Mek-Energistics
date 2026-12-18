package com.beipuo.mekenergistics.blockentity.machine.process;

import appeng.api.util.AECableType;
import com.beipuo.mekenergistics.blockentity.api.AeOutputMode;
import com.beipuo.mekenergistics.blockentity.api.MeNativeRecipeMachine;

import com.beipuo.mekenergistics.blockentity.support.MeRecipeMachineAeSupport;
import com.beipuo.mekenergistics.blockentity.support.io.MeInputLayout;
import com.beipuo.mekenergistics.blockentity.support.io.MeMachineIoAdapter;
import com.beipuo.mekenergistics.blockentity.support.io.MeOutputPort;
import com.beipuo.mekenergistics.common.machine.MeMekanismMachine;
import com.beipuo.mekenergistics.mixin.TileEntityAdvancedElectricMachineAccessor;
import com.beipuo.mekenergistics.registry.ModBlocks;
import mekanism.api.IContentsListener;
import mekanism.api.recipes.ItemStackChemicalToItemStackRecipe;
import mekanism.api.recipes.cache.CachedRecipe;
import mekanism.api.recipes.vanilla_input.SingleItemChemicalRecipeInput;
import mekanism.client.recipe_viewer.type.IRecipeViewerRecipeType;
import mekanism.client.recipe_viewer.type.RecipeViewerRecipeType;
import mekanism.common.capabilities.holder.energy.EnergyContainerHelper;
import mekanism.common.capabilities.holder.energy.IEnergyContainerHolder;
import mekanism.common.capabilities.holder.slot.IInventorySlotHolder;
import mekanism.common.config.MekanismConfig;
import mekanism.common.inventory.slot.InputInventorySlot;
import mekanism.common.recipe.IMekanismRecipeTypeProvider;
import mekanism.common.recipe.MekanismRecipeType;
import mekanism.common.recipe.lookup.cache.InputRecipeCache.ItemChemical;
import mekanism.common.tile.prefab.TileEntityAdvancedElectricMachine;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.NotNull;

public class MeAdvancedElectricMachineBlockEntity extends TileEntityAdvancedElectricMachine
        implements MeNativeRecipeMachine {
    @Override
    public AECableType getCableConnectionType(Direction dir) {
        return AECableType.SMART;
    }

    private final MeMekanismMachine machine;
    private MeRecipeMachineAeSupport<MeAdvancedElectricMachineBlockEntity> aeSupport;
    private AeOutputMode aeOutputMode = AeOutputMode.BOTH;

    public MeAdvancedElectricMachineBlockEntity(MeMekanismMachine machine, BlockPos pos, BlockState state) {
        super(ModBlocks.getMachineBlock(machine), pos, state, BASE_TICKS_REQUIRED);
        this.machine = machine;
        getRecipeAeSupport();
    }

    @Override
    public MeRecipeMachineAeSupport<MeAdvancedElectricMachineBlockEntity> getRecipeAeSupport() {
        if (this.aeSupport == null) {
            this.aeSupport = new MeRecipeMachineAeSupport<>(this);
        }
        return this.aeSupport;
    }

    @NotNull
    @Override
    public IMekanismRecipeTypeProvider<SingleItemChemicalRecipeInput, ItemStackChemicalToItemStackRecipe, ItemChemical<ItemStackChemicalToItemStackRecipe>> getRecipeType() {
        return switch (this.machine.factoryType()) {
            case COMPRESSING -> MekanismRecipeType.COMPRESSING;
            case PURIFYING -> MekanismRecipeType.PURIFYING;
            case INJECTING -> MekanismRecipeType.INJECTING;
            default -> MekanismRecipeType.COMPRESSING;
        };
    }

    @Override
    public IRecipeViewerRecipeType<ItemStackChemicalToItemStackRecipe> recipeViewerType() {
        return switch (this.machine.factoryType()) {
            case COMPRESSING -> RecipeViewerRecipeType.COMPRESSING;
            case PURIFYING -> RecipeViewerRecipeType.PURIFYING;
            case INJECTING -> RecipeViewerRecipeType.INJECTING;
            default -> RecipeViewerRecipeType.COMPRESSING;
        };
    }

    @Override
    protected boolean useStatisticalMechanics() {
        MeMekanismMachine machine = getMachineEarly();
        return (machine.factoryType() == mekanism.common.content.blocktype.FactoryType.PURIFYING
                || machine.factoryType() == mekanism.common.content.blocktype.FactoryType.INJECTING)
                && MekanismConfig.usage.randomizedConsumption.get();
    }

    @NotNull
    @Override
    protected IEnergyContainerHolder getInitialEnergyContainers(IContentsListener listener, IContentsListener recipeCacheListener,
          IContentsListener recipeCacheUnpauseListener) {
        EnergyContainerHelper builder = EnergyContainerHelper.forSideWithConfig(this);
        var energy = new MeRecipeMachineAeSupport.AeBackedEnergyContainer<TileEntityAdvancedElectricMachine>(this, getRecipeAeSupport(), recipeCacheUnpauseListener);
        ((TileEntityAdvancedElectricMachineAccessor) this).mekenergistics$setEnergyContainer(energy);
        builder.addContainer(energy);
        return builder.build();
    }

    @NotNull
    @Override
    protected IInventorySlotHolder getInitialInventory(IContentsListener listener, IContentsListener recipeCacheListener,
          IContentsListener recipeCacheUnpauseListener) {
        return withPatternSlots(super.getInitialInventory(listener, recipeCacheListener, recipeCacheUnpauseListener));
    }

    @Override
    protected boolean onUpdateServer() {
        return getRecipeAeSupport().processPatternIo(this.aeOutputMode, super.onUpdateServer());
    }

    @NotNull
    @Override
    public CachedRecipe<ItemStackChemicalToItemStackRecipe> createNewCachedRecipe(@NotNull ItemStackChemicalToItemStackRecipe recipe, int cacheIndex) {
        return getRecipeAeSupport().wrapRecipeEnergy(getEnergyContainer(), super.createNewCachedRecipe(recipe, cacheIndex));
    }

    @Override
    public MeInputLayout getPatternInputLayout() {
        InputInventorySlot inputSlot = ((TileEntityAdvancedElectricMachineAccessor) this).mekenergistics$getInputSlot();
        return MeInputLayout.unordered(java.util.List.of(
                MeMachineIoAdapter.itemInput(inputSlot),
                MeMachineIoAdapter.chemicalInput(this.chemicalTank),
                MeMachineIoAdapter.itemInput(
                        ((TileEntityAdvancedElectricMachineAccessor) this).mekenergistics$getSecondarySlot())));
    }

    @Override
    public java.util.List<? extends MeOutputPort> getPatternOutputPorts() {
        return java.util.List.of(MeMachineIoAdapter.itemOutput(
                ((TileEntityAdvancedElectricMachineAccessor) this).mekenergistics$getOutputSlot()));
    }

    @Override
    public MeMekanismMachine getMachine() {
        return this.machine;
    }

    private MeMekanismMachine getMachineEarly() {
        return this.machine == null ? ModBlocks.getMachine(getBlockState().getBlock()) : this.machine;
    }

    @Override
    public AeOutputMode getAeOutputMode() {
        return this.aeOutputMode;
    }

    @Override
    public void cycleAeOutputMode() {
        this.aeOutputMode = this.aeOutputMode.next();
        setChanged();
    }
    @Override public void restoreAeOutputMode(AeOutputMode mode) { this.aeOutputMode = mode; }
}
