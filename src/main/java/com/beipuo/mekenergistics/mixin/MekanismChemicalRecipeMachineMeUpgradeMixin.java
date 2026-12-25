package com.beipuo.mekenergistics.mixin;

import com.beipuo.mekenergistics.blockentity.api.AeOutputMode;
import com.beipuo.mekenergistics.blockentity.api.MeUpgradeableMachine;
import com.beipuo.mekenergistics.blockentity.api.MePatternIoVariant;
import com.beipuo.mekenergistics.blockentity.support.AbstractMeAeSupport;
import com.beipuo.mekenergistics.blockentity.support.io.MeInputLayout;
import com.beipuo.mekenergistics.blockentity.support.io.MeOutputPort;
import com.beipuo.mekenergistics.upgrade.MeUpgradeContainer;
import com.beipuo.mekenergistics.upgrade.MeUpgradeMachineProfile;
import com.beipuo.mekenergistics.upgrade.MeUpgradeRecipeMachineRuntime;
import com.beipuo.mekenergistics.upgrade.MeUpgradeStateOwner;
import com.beipuo.mekenergistics.upgrade.MekanismChemicalUpgradeProfiles;
import java.util.List;
import mekanism.api.IContentsListener;
import mekanism.api.inventory.IInventorySlot;
import mekanism.common.capabilities.holder.container.IContainerHolder;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.machine.TileEntityAntiprotonicNucleosynthesizer;
import mekanism.common.tile.machine.TileEntityChemicalCrystallizer;
import mekanism.common.tile.machine.TileEntityChemicalDissolutionChamber;
import mekanism.common.tile.machine.TileEntityChemicalInfuser;
import mekanism.common.tile.machine.TileEntityChemicalOxidizer;
import mekanism.common.tile.machine.TileEntityChemicalWasher;
import mekanism.common.tile.machine.TileEntityElectrolyticSeparator;
import mekanism.common.tile.machine.TileEntityIsotopicCentrifuge;
import mekanism.common.tile.machine.TileEntityNutritionalLiquifier;
import mekanism.common.tile.machine.TileEntityPigmentExtractor;
import mekanism.common.tile.machine.TileEntityPigmentMixer;
import mekanism.common.tile.machine.TileEntityPaintingMachine;
import mekanism.common.tile.machine.TileEntityPressurizedReactionChamber;
import mekanism.common.tile.machine.TileEntityRotaryCondensentrator;
import mekanism.common.tile.machine.TileEntitySolarNeutronActivator;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.neoforged.neoforge.common.extensions.IBlockEntityExtension;
import org.jetbrains.annotations.NotNull;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = {TileEntityAntiprotonicNucleosynthesizer.class, TileEntityChemicalCrystallizer.class,
        TileEntityChemicalDissolutionChamber.class, TileEntityChemicalInfuser.class,
        TileEntityChemicalOxidizer.class, TileEntityChemicalWasher.class,
        TileEntityElectrolyticSeparator.class, TileEntityIsotopicCentrifuge.class,
        TileEntityNutritionalLiquifier.class, TileEntityPaintingMachine.class, TileEntityPigmentExtractor.class,
        TileEntityPigmentMixer.class, TileEntityPressurizedReactionChamber.class,
        TileEntityRotaryCondensentrator.class, TileEntitySolarNeutronActivator.class}, remap = false)
public abstract class MekanismChemicalRecipeMachineMeUpgradeMixin implements MeUpgradeableMachine, MeUpgradeStateOwner, MePatternIoVariant, IBlockEntityExtension {
    @Unique private MeUpgradeRecipeMachineRuntime mekenergistics$runtime;

    @Unique private TileEntityMekanism mekenergistics$tile() { return (TileEntityMekanism) (Object) this; }
    @Unique
    private MeUpgradeRecipeMachineRuntime mekenergistics$runtime() {
        if (this.mekenergistics$runtime == null) {
            this.mekenergistics$runtime = new MeUpgradeRecipeMachineRuntime(mekenergistics$tile(), AeOutputMode.ITEMS);
        }
        return this.mekenergistics$runtime;
    }

    @Override
    public MeUpgradeContainer getMeUpgradeContainer() {
        return mekenergistics$runtime().upgrades();
    }

    @Override
    public boolean isPatternInventoryEmpty() {
        return mekenergistics$runtime().isPatternInventoryEmpty();
    }

    @Override
    public void onMeUpgradeStateChanged() {
        mekenergistics$runtime().onMeUpgradeStateChanged();
    }

    /** Memoized upgrade profile; deliberately no initializer (see MeUpgradeProfileCache). */
    @Unique
    private com.beipuo.mekenergistics.upgrade.MeUpgradeProfileCache mekenergistics$profileCache;

    @Unique
    private com.beipuo.mekenergistics.upgrade.MeUpgradeProfileCache mekenergistics$profileCache() {
        if (this.mekenergistics$profileCache == null) {
            this.mekenergistics$profileCache = new com.beipuo.mekenergistics.upgrade.MeUpgradeProfileCache();
        }
        return this.mekenergistics$profileCache;
    }

    @Override public MeUpgradeMachineProfile<?> getMeUpgradeProfile() {
        return mekenergistics$profileCache().get(mekenergistics$tile(),
                () -> MekanismChemicalUpgradeProfiles.forTile(mekenergistics$tile()), true);
    }
    @Override public boolean isMeUpgradeTarget() { return getMeUpgradeProfile() != null; }
    @Override public boolean isMeUpgradeActive() { return mekenergistics$runtime().active(isMeUpgradeTarget()); }
    @Override public AbstractMeAeSupport<?> getRecipeAeSupport() { return mekenergistics$runtime().support(); }
    @Override public AeOutputMode getAeOutputMode() { return mekenergistics$runtime().outputMode(); }
    @Override public void cycleAeOutputMode() { mekenergistics$runtime().cycleOutputMode(); }

    @Override
    @SuppressWarnings({"rawtypes", "unchecked"})
    public MeInputLayout getPatternInputLayout() {
        return ((MeUpgradeMachineProfile) getMeUpgradeProfile()).inputLayoutFor(mekenergistics$tile());
    }
    @Override
    @SuppressWarnings({"rawtypes", "unchecked"})
    public List<? extends MeOutputPort> getPatternOutputPorts() {
        return ((MeUpgradeMachineProfile) getMeUpgradeProfile()).outputPortsFor(mekenergistics$tile());
    }

    @Inject(method = "getInitialInventory", at = @At("RETURN"), cancellable = true)
    private void mekenergistics$addPatternSlots(IContentsListener listener, IContentsListener recipeCacheListener,
            IContentsListener recipeCacheUnpauseListener,
            CallbackInfoReturnable<@NotNull IContainerHolder<IInventorySlot>> cir) {
        if (isMeUpgradeTarget()) cir.setReturnValue(
                mekenergistics$runtime().withPatternSlots(cir.getReturnValue(), recipeCacheListener));
    }

    @Override
    public Object getPatternIoVariant() {
        return mekenergistics$tile() instanceof TileEntityRotaryCondensentrator rotary ? rotary.getMode() : null;
    }

    @Inject(method = "onUpdateServer", at = @At("RETURN"), cancellable = true)
    private void mekenergistics$processPatternIo(CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(mekenergistics$runtime().tick(isMeUpgradeActive(), cir.getReturnValue()));
    }

    @Override public void createMeNodeIfActive() { mekenergistics$runtime().createNodeIfActive(isMeUpgradeActive()); }
    @Override public void destroyMeNode() { if (this.mekenergistics$runtime != null) this.mekenergistics$runtime.destroyNode(); }
    @Override public void onChunkUnloaded() { destroyMeNode(); }
    @Override public void addMeTrackers(MekanismContainer container) { mekenergistics$runtime().addTrackers(container, isMeUpgradeTarget()); }
    @Override public void saveMeState(CompoundTag tag, HolderLookup.Provider registries) { if (this.mekenergistics$runtime != null) this.mekenergistics$runtime.save(tag, registries); }
    @Override public void loadMeState(CompoundTag tag, HolderLookup.Provider registries) { if (isMeUpgradeTarget()) mekenergistics$runtime().load(tag, registries); }
}
