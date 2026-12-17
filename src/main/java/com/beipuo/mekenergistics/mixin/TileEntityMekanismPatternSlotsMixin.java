package com.beipuo.mekenergistics.mixin;

import com.beipuo.mekenergistics.blockentity.support.MePatternSlotTransfer;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import java.util.List;
import mekanism.api.inventory.IInventorySlot;
import mekanism.common.attachments.containers.item.AttachedItems;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keeps Mekanism's whole-inventory logic correct while pattern slots are appended to it. */
@Mixin(value = TileEntityMekanism.class, remap = false)
public abstract class TileEntityMekanismPatternSlotsMixin {
    /** Empty pattern slots would otherwise dilute the comparator signal towards zero. */
    @ModifyExpressionValue(method = "getRedstoneLevel", at = @At(value = "INVOKE",
            target = "Lmekanism/common/tile/base/TileEntityMekanism;getInventorySlots(Lnet/minecraft/core/Direction;)Ljava/util/List;"))
    private List<IInventorySlot> mekenergistics$ignorePatternSlots(List<IInventorySlot> slots) {
        return MePatternSlotTransfer.machineSlots((BlockEntity) (Object) this, slots);
    }

    /** Mekanism drops the whole stored inventory when the number of slots changed. */
    @Inject(method = "applyInventorySlots", at = @At("HEAD"))
    private void mekenergistics$restoreResizedInventory(@Coerce Object input,
            List<IInventorySlot> slots, AttachedItems attachedItems, CallbackInfo ci) {
        MePatternSlotTransfer.restoreResizedInventory((BlockEntity) (Object) this, slots, attachedItems.containers());
    }
}
