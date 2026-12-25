package com.beipuo.mekenergistics.mixin;

import appeng.api.crafting.PatternDetailsHelper;
import mekanism.api.AutomationType;
import mekanism.common.component.containers.item.ComponentBackedInventorySlot;
import mekanism.common.component.containers.type.AbstractContainerType;
import mekanism.common.component.containers.type.ContainerType;
import net.neoforged.neoforge.transfer.access.ItemAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Supplies the ME pattern attachment slot for item stacks whose attached item containers exceed the
 * number of vanilla container creators. The tile-side pattern slot can end up copied into an item's
 * ATTACHED_ITEMS component when an upgraded machine is broken, so any factory/machine family with
 * fewer creators than attached containers must be able to fabricate the trailing slot.
 */
@Mixin(value = AbstractContainerType.class, remap = false)
public abstract class EnrichmentChamberItemContainerCreatorMixin {
    @Inject(method = "createContainer", at = @At("HEAD"), cancellable = true)
    private void mekenergistics$createPatternSlot(ItemAccess access, int index,
            CallbackInfoReturnable<ComponentBackedInventorySlot> cir) {
        if ((Object) this == ContainerType.ITEM
                && index >= ContainerType.ITEM.getContainerCount(access.getResource().getItem())) {
            // These trailing slots only ever hold encoded patterns carried over from a machine. Keep
            // external automation (other mods' item handlers on the stack) out, and only accept
            // encoded patterns, so the fabricated slot cannot become a free general-purpose slot.
            cir.setReturnValue(new ComponentBackedInventorySlot(
                    access, index,
                    (ignored, automation) -> automation != AutomationType.EXTERNAL,
                    (ignored, automation) -> automation != AutomationType.EXTERNAL,
                    resource -> PatternDetailsHelper.isEncodedPattern(resource.toStack())));
        }
    }
}
