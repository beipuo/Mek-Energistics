package com.beipuo.mekenergistics.blockentity.support;

import com.beipuo.mekenergistics.blockentity.api.AeOutputMode;

import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.networking.security.IActionHost;
import com.beipuo.mekenergistics.blockentity.api.MeAeMachine;
import com.beipuo.mekenergistics.upgrade.MePassiveOrder;
import java.util.function.Consumer;
import java.util.function.Supplier;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.inventory.container.sync.SyncableBoolean;
import mekanism.common.inventory.container.sync.SyncableInt;
import mekanism.common.inventory.container.sync.SyncableLong;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;

public final class MeRecipeMachineAeSupport<TILE extends TileEntityMekanism & MeAeMachine & ICraftingProvider & IActionHost>
        extends AbstractMeAeSupport<TILE> {
    public MeRecipeMachineAeSupport(TILE owner) {
        super(owner);
    }

    public void addAeTrackers(MekanismContainer container, Supplier<AeOutputMode> outputModeSupplier,
            Consumer<AeOutputMode> outputModeSetter) {
        container.track(SyncableInt.create(this.owner::getPassiveCraftingCards, this::setClientPassiveCraftingCards));
        container.track(SyncableInt.create(this::machineModeId, this::setClientMachineMode));
        container.track(SyncableInt.create(() -> outputModeSupplier.get().id(), mode -> outputModeSetter.accept(AeOutputMode.byId(mode))));
        container.track(SyncableBoolean.create(this::isVisibleInPatternAccessTerminal, this::setVisibleInPatternAccessTerminal));
        container.track(SyncableInt.create(() -> getPassiveCraftingSettings().intervalTicks(), value -> getPassiveCraftingSettings().set(value, getPassiveCraftingSettings().multiplier())));
        container.track(SyncableLong.create(() -> getPassiveCraftingSettings().multiplier(), value -> getPassiveCraftingSettings().set(getPassiveCraftingSettings().intervalTicks(), value)));
        container.track(SyncableLong.create(() -> getPassiveCraftingSettings().stockLow(), value -> getPassiveCraftingSettings().setStockTarget(value, getPassiveCraftingSettings().stockHigh())));
        container.track(SyncableLong.create(() -> getPassiveCraftingSettings().stockHigh(), value -> getPassiveCraftingSettings().setStockTarget(getPassiveCraftingSettings().stockLow(), value)));
        container.track(SyncableLong.create(() -> getPassiveCraftingSettings().reserve(), value -> getPassiveCraftingSettings().setReserve(value)));
        container.track(SyncableInt.create(() -> getPassiveCraftingSettings().order().ordinal(), value -> getPassiveCraftingSettings().setOrder(MePassiveOrder.byId(value))));
    }

    /** Processes machine outputs and interface stock. */
    public boolean processPatternIo(AeOutputMode mode, boolean sendUpdatePacket) {
        return processPatternModeTick(this.owner, mode, sendUpdatePacket);
    }

    @Override
    protected boolean hasAeOutputWork() {
        return hasOutputTickWork(effectiveOutputMode());
    }

    @Override
    protected boolean processAeOutputWork() {
        return processOutputTick(effectiveOutputMode());
    }

    @Override
    protected AeOutputMode effectiveOutputMode() {
        return this.owner.getAeOutputMode();
    }

    @Override
    protected String patternOwnerName() {
        return this.owner.getBlockState().getBlock().getDescriptionId();
    }

    public void saveAeState(CompoundTag tag, HolderLookup.Provider registries, AeOutputMode aeOutputMode) {
        tag.putInt("AeOutputMode", aeOutputMode.id());
        saveCommon(tag, registries);
    }

    public AeOutputMode loadAeState(CompoundTag tag, HolderLookup.Provider registries) {
        AeOutputMode aeOutputMode = AeOutputMode.byId(tag.getIntOr("AeOutputMode", 0));
        loadCommon(tag, registries);
        return aeOutputMode;
    }
}
