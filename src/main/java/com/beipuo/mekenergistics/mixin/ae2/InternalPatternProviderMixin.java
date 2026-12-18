package com.beipuo.mekenergistics.mixin.ae2;

import appeng.api.crafting.IPatternDetails;
import appeng.api.implementations.blockentities.ICraftingMachine;
import appeng.api.inventories.InternalInventory;
import appeng.api.stacks.GenericStack;
import appeng.helpers.patternprovider.PatternProviderLogic;
import appeng.helpers.patternprovider.PatternProviderLogicHost;
import appeng.helpers.patternprovider.PatternProviderTarget;
import appeng.util.inv.AppEngInternalInventory;
import com.beipuo.mekenergistics.blockentity.support.MeMachinePatternProvider;
import com.beipuo.mekenergistics.blockentity.support.MePatternDecodeHelper;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Keep AE2's dispatch, locking and accounting intact. Only change the source slots and endpoint. */
@Mixin(value = PatternProviderLogic.class, remap = false)
public abstract class InternalPatternProviderMixin {
    @Shadow @Final private PatternProviderLogicHost host;
    @Shadow @Final private List<GenericStack> sendList;
    @Shadow private Direction sendDirection;

    @Inject(method = "getPatternInv", at = @At("HEAD"), cancellable = true)
    private void mekenergistics$inventory(CallbackInfoReturnable<InternalInventory> cir) {
        if (host instanceof MeMachinePatternProvider local) cir.setReturnValue(local.getTerminalPatternInventory());
    }

    @WrapOperation(method = "updatePatterns", at = @At(value = "INVOKE",
            target = "Lappeng/util/inv/AppEngInternalInventory;iterator()Ljava/util/Iterator;"))
    private Iterator<ItemStack> mekenergistics$slots(AppEngInternalInventory inventory,
            Operation<Iterator<ItemStack>> original) {
        if (host instanceof MeMachinePatternProvider local) {
            return local.publishesPatterns() ? local.getTerminalPatternInventory().iterator() : Collections.emptyIterator();
        }
        return original.call(inventory);
    }

    @WrapOperation(method = "updatePatterns", at = @At(value = "INVOKE",
            target = "Lappeng/api/crafting/PatternDetailsHelper;decodePattern(Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/level/Level;)Lappeng/api/crafting/IPatternDetails;"))
    private IPatternDetails mekenergistics$decode(ItemStack stack, Level level, Operation<IPatternDetails> original) {
        if (host instanceof MeMachinePatternProvider local) {
            return MePatternDecodeHelper.safeDecode(stack, level, local.getBlockEntity().getBlockPos(), "ME upgrade");
        }
        return original.call(stack, level);
    }

    @Inject(method = "isBusy", at = @At("HEAD"), cancellable = true)
    private void mekenergistics$busy(CallbackInfoReturnable<Boolean> cir) {
        if (host instanceof MeMachinePatternProvider local && local.unavailable()) cir.setReturnValue(true);
    }

    // AE2 iterates directions before asking for an ICraftingMachine. Use exactly one internal
    // route even on enclosed machines. The direction is never used to look up another block.
    @WrapOperation(method = "pushPattern", at = @At(value = "INVOKE",
            target = "Lappeng/helpers/patternprovider/PatternProviderLogic;getActiveSides()Ljava/util/Set;"))
    private Set<Direction> mekenergistics$internalRoute(PatternProviderLogic logic, Operation<Set<Direction>> original) {
        return host instanceof MeMachinePatternProvider ? Set.of(Direction.DOWN) : original.call(logic);
    }

    @WrapOperation(method = "pushPattern", at = @At(value = "INVOKE",
            target = "Lappeng/api/implementations/blockentities/ICraftingMachine;of(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;)Lappeng/api/implementations/blockentities/ICraftingMachine;"))
    private ICraftingMachine mekenergistics$machine(Level level, BlockPos pos, Direction side,
            Operation<ICraftingMachine> original) {
        return host instanceof MeMachinePatternProvider local ? local : original.call(level, pos, side);
    }

    @Inject(method = "findAdapter", at = @At("HEAD"), cancellable = true)
    private void mekenergistics$target(Direction side, CallbackInfoReturnable<PatternProviderTarget> cir) {
        if (host instanceof MeMachinePatternProvider local) cir.setReturnValue(local);
    }

    @Inject(method = "sendStacksOut", at = @At("HEAD"), cancellable = true)
    private void mekenergistics$deliverTogether(CallbackInfoReturnable<Boolean> cir) {
        if (host instanceof MeMachinePatternProvider local && !sendList.isEmpty() && local.deliver(sendList)) {
            sendList.clear();
            sendDirection = null;
            local.saveChanges();
            cir.setReturnValue(true);
        }
    }
}
