package com.beipuo.mekenergistics.menu;

import appeng.api.crafting.PatternDetailsHelper;
import com.beipuo.mekenergistics.blockentity.api.MeAeMachine;
import java.util.List;
import mekanism.api.AutomationType;
import mekanism.common.inventory.container.slot.InventoryContainerSlot;
import mekanism.common.inventory.slot.BasicInventorySlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.item.ItemResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.jetbrains.annotations.NotNull;

public interface MePatternQuickMoveContainer {
    @NotNull
    default ItemStack tryQuickMovePattern(@NotNull Slot currentSlot, @NotNull Object tile, @NotNull ItemStack stack) {
        if (currentSlot instanceof InventoryContainerSlot || !PatternDetailsHelper.isEncodedPattern(stack)) {
            return stack;
        }
        List<BasicInventorySlot> patternSlots;
        if (tile instanceof MeAeMachine aeMachine) {
            if (!(aeMachine instanceof com.beipuo.mekenergistics.blockentity.api.MeUpgradeableMachine upgradeable)
                    || !upgradeable.isMeUpgradeActive() || MeAeMachine.modeOf(aeMachine).isInterfaceOnly()) {
                return stack;
            }
            patternSlots = aeMachine.getPatternSlots();
        } else {
            return stack;
        }
        return insertIntoPatternSlots(stack, patternSlots);
    }

    static ItemStack insertIntoPatternSlots(ItemStack stack, List<BasicInventorySlot> patternSlots) {
        if (stack.isEmpty()) return ItemStack.EMPTY;
        ItemResource item = ItemResource.of(stack);
        int remaining = stack.count();
        try (Transaction transaction = Transaction.openRoot()) {
            for (BasicInventorySlot slot : patternSlots) {
                remaining -= slot.insert(item, remaining, transaction, AutomationType.MANUAL);
                if (remaining == 0) break;
            }
            transaction.commit();
        }
        return remaining == 0 ? ItemStack.EMPTY : stack.copyWithCount(remaining);
    }
}
