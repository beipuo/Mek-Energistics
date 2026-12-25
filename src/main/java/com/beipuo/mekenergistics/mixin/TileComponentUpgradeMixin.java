package com.beipuo.mekenergistics.mixin;

import com.beipuo.mekenergistics.blockentity.api.MeUpgradeableMachine;
import com.beipuo.mekenergistics.blockentity.support.MePatternSlotTransfer;
import com.beipuo.mekenergistics.upgrade.MeMekanismUpgrades;
import com.beipuo.mekenergistics.upgrade.MeUpgradeComponentState;
import com.beipuo.mekenergistics.upgrade.MeUpgradeConflictPolicy;
import com.beipuo.mekenergistics.upgrade.MeUpgradeStateOwner;
import com.beipuo.mekenergistics.upgrade.MeUpgradeType;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import mekanism.api.upgrade.Upgrade;
import mekanism.common.tile.component.TileComponentUpgrade;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.storage.ValueInput;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Forwards native Mekanism upgrade changes into the existing AE lifecycle. */
@Mixin(value = TileComponentUpgrade.class, remap = false)
public abstract class TileComponentUpgradeMixin implements MeUpgradeComponentState {
    @Shadow
    @Final
    private mekanism.common.tile.base.TileEntityMekanism tile;

    @Shadow
    private Object2IntMap<Holder<Upgrade>> upgrades;

    @Shadow
    public abstract int getUpgrades(Holder<Upgrade> upgrade);

    @Unique
    private int mekenergistics$countBeforeRemove;

    @Override
    public CompoundTag mekenergistics$captureTierState(HolderLookup.Provider registries) {
        var state = MePatternSlotTransfer.saveMeState(this.tile, registries);
        state.merge(MePatternSlotTransfer.save(this.tile, registries));
        return state;
    }

    /** Read the 1.21.1 stable names once, before Mekanism recalculates the loaded upgrades. */
    @Inject(method = "deserialize", at = @At(value = "INVOKE",
            target = "Lmekanism/common/tile/base/TileEntityMekanism;getUpgradeLookup(Lnet/minecraft/core/HolderGetter$Provider;)Lnet/minecraft/core/HolderGetter;"))
    @SuppressWarnings("deprecation")
    private void mekenergistics$restoreLegacyUpgrades(ValueInput input, CallbackInfo ci) {
        CompoundTag legacy = input.read("mekenergistics:native_upgrades", CompoundTag.CODEC).orElse(null);
        if (legacy == null || !(tile instanceof MeUpgradeableMachine machine) || !machine.isMeUpgradeTarget()) {
            return;
        }
        var lookup = tile.getUpgradeLookup(input.lookup());
        for (MeUpgradeType type : MeUpgradeType.values()) {
            int count = legacy.getIntOr(type.getSerializedName(), 0);
            var upgrade = lookup.get(MeMekanismUpgrades.forType(type)).orElse(null);
            if (count > 0 && upgrade != null && !upgrades.containsKey(upgrade)) {
                upgrades.put(upgrade, Math.min(count, upgrade.value().max()));
            }
        }
    }

    @Inject(method = "deserialize", at = @At("RETURN"))
    @SuppressWarnings("deprecation")
    private void mekenergistics$restoreTierState(ValueInput input, CallbackInfo ci) {
        CompoundTag state = input.read(TRANSFER_TAG, CompoundTag.CODEC).orElse(null);
        if (state != null && input.lookup() instanceof HolderLookup.Provider registries) {
            MePatternSlotTransfer.loadMeState(this.tile, registries, state);
            MePatternSlotTransfer.load(this.tile, registries, state);
        }
    }

    // Direct use and the timed upgrade slot both consult this method before consuming the item.
    @Inject(method = "getUpgradesToAdd", at = @At("HEAD"), cancellable = true)
    private void mekenergistics$rejectConflictingMeUpgrade(Holder<Upgrade> upgrade, int installed, int maxAvailable,
            CallbackInfoReturnable<Integer> cir) {
        var type = MeMekanismUpgrades.toType(upgrade);
        if (type == null) {
            return;
        }
        if (!(this.tile instanceof MeUpgradeableMachine machine) || !machine.isMeUpgradeTarget()) {
            cir.setReturnValue(0);
            return;
        }
        if (this.tile instanceof MeUpgradeStateOwner owner
                && MeUpgradeConflictPolicy.blocksNativeInstall(type, owner)) {
            cir.setReturnValue(0);
        }
    }

    @Inject(method = "setUpgrades", at = @At("RETURN"))
    private void mekenergistics$upgradeInstalled(HolderLookup.Provider registries, Holder<Upgrade> upgrade,
            int installed, CallbackInfo ci) {
        mekenergistics$notifyMeUpgradeChange(upgrade);
    }

    @Inject(method = "removeUpgrade", at = @At("RETURN"))
    private void mekenergistics$upgradeRemoved(HolderLookup.Provider registries, Holder<Upgrade> upgrade,
            boolean removeAll, CallbackInfo ci) {
        // Only notify when something was actually removed; every notification invalidates
        // capabilities and wakes the AE ticker.
        if (getUpgrades(upgrade) != this.mekenergistics$countBeforeRemove) {
            mekenergistics$notifyMeUpgradeChange(upgrade);
        }
    }

    /** PacketRemoveUpgrade calls the component directly, before any output-slot transaction. */
    @Inject(method = "removeUpgrade", at = @At("HEAD"), cancellable = true)
    private void mekenergistics$guardRemoval(HolderLookup.Provider registries, Holder<Upgrade> upgrade,
            boolean removeAll, CallbackInfo ci) {
        this.mekenergistics$countBeforeRemove = getUpgrades(upgrade);
        MeUpgradeType type = MeMekanismUpgrades.toType(upgrade);
        if (type != null && this.tile instanceof MeUpgradeStateOwner owner
                && !owner.getMeUpgradeContainer().canUninstall(type)) {
            ci.cancel();
        }
    }

    @Unique
    private void mekenergistics$notifyMeUpgradeChange(Holder<Upgrade> upgrade) {
        if (MeMekanismUpgrades.toType(upgrade) != null && this.tile instanceof MeUpgradeStateOwner owner) {
            owner.onMeUpgradeStateChanged();
        }
    }
}
