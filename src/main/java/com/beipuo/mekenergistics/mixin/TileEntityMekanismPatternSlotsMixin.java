package com.beipuo.mekenergistics.mixin;

import com.beipuo.mekenergistics.blockentity.support.MePatternSlotTransfer;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.List;
import mekanism.api.inventory.IInventorySlot;
import mekanism.common.component.containers.type.ContainerType;
import mekanism.common.component.containers.type.IContainerType;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.core.component.DataComponentGetter;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.ValueOutput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Keeps Mekanism's whole-inventory logic correct while pattern slots are appended to it. */
@Mixin(value = TileEntityMekanism.class, remap = false)
public abstract class TileEntityMekanismPatternSlotsMixin {
    /** Empty pattern slots would otherwise dilute the comparator signal towards zero. */
    @ModifyExpressionValue(method = "getRedstoneLevel", at = @At(value = "INVOKE",
            target = "Lmekanism/common/tile/base/TileEntityMekanism;getInventorySlots()Ljava/util/List;"))
    private List<IInventorySlot> mekenergistics$ignorePatternSlots(List<IInventorySlot> slots) {
        return MePatternSlotTransfer.machineSlots((BlockEntity) (Object) this, slots);
    }

    /** IListContainerType numbers slots with signed bytes. ME saves its pattern slots separately. */
    @WrapOperation(method = "saveAdditional", at = @At(value = "INVOKE",
            target = "Lmekanism/common/component/containers/type/IContainerType;saveTo(Lnet/minecraft/world/level/storage/ValueOutput;Lmekanism/common/tile/base/TileEntityMekanism;)V"))
    private void mekenergistics$saveMachineSlots(IContainerType<?, ?> type, ValueOutput output,
            TileEntityMekanism tile, Operation<Void> original) {
        if (type == ContainerType.ITEM && tile.getLevel() != null) {
            var slots = tile.getInventorySlots();
            var machineSlots = MePatternSlotTransfer.machineSlots(tile, slots);
            if (slots.size() != machineSlots.size()) {
                ContainerType.ITEM.saveTo(output, machineSlots);
                return;
            }
        }
        original.call(type, output, tile);
    }

    /** ResourceContainerType skips the whole inventory when the saved slot count differs. */
    @Inject(method = "applyImplicitComponents", at = @At("RETURN"))
    private void mekenergistics$restoreResizedInventory(DataComponentGetter input, CallbackInfo ci) {
        TileEntityMekanism tile = (TileEntityMekanism) (Object) this;
        var stored = ContainerType.ITEM.getAttachedContents(input);
        if (!stored.isEmpty() && tile.persistsToItem(ContainerType.ITEM)) {
            MePatternSlotTransfer.restoreResizedInventory(tile, tile.getInventorySlots(), stored);
        }
    }
}
