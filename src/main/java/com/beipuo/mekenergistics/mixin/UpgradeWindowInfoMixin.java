package com.beipuo.mekenergistics.mixin;

import com.beipuo.mekenergistics.upgrade.MeMekanismUpgrades;
import com.beipuo.mekenergistics.upgrade.MePassiveCraftingSettings;
import com.beipuo.mekenergistics.upgrade.MeUpgradeType;
import java.util.List;
import mekanism.api.upgrade.Upgrade;
import mekanism.common.tile.interfaces.IUpgradeTile;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Show the passive crafting limit in place of the default speed multiplier. */
@Mixin(value = IUpgradeTile.class, remap = false)
public interface UpgradeWindowInfoMixin {
    @Inject(method = "getUpgradeWindowInfo", at = @At("HEAD"), cancellable = true)
    private void mekenergistics$getCopyLimitInfo(Holder<Upgrade> upgrade,
            CallbackInfoReturnable<List<Component>> cir) {
        if (MeMekanismUpgrades.toType(upgrade) == MeUpgradeType.PASSIVE_CRAFTING) {
            IUpgradeTile tile = (IUpgradeTile) this;
            cir.setReturnValue(tile.supportsUpgrade(upgrade) ? List.of(Component.translatable(
                    "upgrade.mekenergistics.me_passive_crafting.limit",
                    MePassiveCraftingSettings.copyLimit(tile.getUpgrades(upgrade)))) : List.of());
        }
    }
}
