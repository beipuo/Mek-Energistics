package com.beipuo.mekenergistics.blockentity.slot;

import java.util.function.Predicate;
import mekanism.api.AutomationType;
import mekanism.api.IContentsListener;
import mekanism.common.inventory.container.SelectedWindowData;
import mekanism.common.inventory.container.slot.VirtualInventoryContainerSlot;
import mekanism.common.inventory.slot.BasicInventorySlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class MePatternInventorySlot extends BasicInventorySlot {
    public static MePatternInventorySlot create(Predicate<@NotNull ItemStack> validator, @Nullable IContentsListener listener) {
        return new MePatternInventorySlot(validator, listener);
    }

    private MePatternInventorySlot(Predicate<@NotNull ItemStack> validator, @Nullable IContentsListener listener) {
        super(1, (stack, automationType) -> allowsExtraction(automationType),
                (stack, automationType) -> allowsInsertion(automationType), resource -> validator.test(resource.toStack(1)),
                null, null, listener, 0, 0, Slot.Section.INPUT);
    }

    static boolean allowsInsertion(AutomationType automationType) {
        return automationType == AutomationType.MANUAL;
    }

    /**
     * Pattern slots are appended to the machine's sided item handler on every face so menus and
     * pattern routing address one list. That handler is also what hoppers, pipes and AE import
     * buses see, so external automation must never be able to pull encoded patterns out.
     * Players (MANUAL) and the mod's own transfers (INTERNAL) may still extract.
     */
    static boolean allowsExtraction(AutomationType automationType) {
        return automationType != AutomationType.EXTERNAL;
    }

    @NotNull
    @Override
    public VirtualInventoryContainerSlot createContainerSlot(Player player) {
        return new VirtualInventoryContainerSlot(this, SelectedWindowData.UNSPECIFIED, getSlotOverlay());
    }
}
