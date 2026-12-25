package com.beipuo.mekenergistics.mixin;

import appeng.api.crafting.PatternDetailsHelper;
import com.beipuo.mekenergistics.blockentity.api.MeAeMachine;
import com.beipuo.mekenergistics.blockentity.api.MeUpgradeableMachine;
import com.beipuo.mekenergistics.menu.MePatternQuickMoveContainer;
import mekanism.common.inventory.container.MekanismContainer;
import mekanism.common.inventory.container.slot.InventoryContainerSlot;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = MekanismContainer.class, remap = false)
public abstract class MekanismContainerPatternQuickMoveMixin {
    @Shadow
    protected abstract ItemStack transferSuccess(@NotNull Slot currentSlot, @NotNull Player player,
            int amountInserted);

    @Inject(method = "quickMoveStack", at = @At("HEAD"), cancellable = true)
    private void mekenergistics$quickMovePattern(Player player, int slotId,
            CallbackInfoReturnable<ItemStack> cir) {
        MekanismContainer container = (MekanismContainer) (Object) this;
        if (!(container instanceof MekanismTileContainer<?> tileContainer)
                || !(tileContainer.getTileEntity() instanceof MeUpgradeableMachine machine)
                || !machine.isMeUpgradeActive()
                // The pattern window is hidden in this mode, so the pattern would seem to vanish.
                || MeAeMachine.modeOf(machine).isInterfaceOnly()
                || slotId < 0 || slotId >= container.slots.size()) {
            return;
        }
        Slot currentSlot = container.slots.get(slotId);
        if (currentSlot instanceof InventoryContainerSlot || !currentSlot.hasItem() || !currentSlot.mayPickup(player)) {
            return;
        }
        ItemStack slotStack = currentSlot.getItem();
        if (!PatternDetailsHelper.isEncodedPattern(slotStack)) {
            return;
        }
        ItemStack remaining = MePatternQuickMoveContainer.insertIntoPatternSlots(
                slotStack, machine.getPatternSlots());
        int inserted = slotStack.count() - remaining.count();
        if (inserted > 0) {
            cir.setReturnValue(transferSuccess(currentSlot, player, inserted));
        }
    }
}
