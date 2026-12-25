package com.beipuo.mekenergistics.blockentity.slot;

import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.inventories.InternalInventory;
import com.beipuo.mekenergistics.blockentity.api.MeAeMachine;
import java.util.List;
import java.util.function.Supplier;
import mekanism.api.resource.IMekanismResourceHandler;
import mekanism.common.capabilities.proxy.AutomatedResourceHandler;
import mekanism.common.inventory.slot.BasicInventorySlot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.item.ItemResource;

public final class PatternSlotInternalInventory implements InternalInventory {
    private final Supplier<List<BasicInventorySlot>> slots;
    private final ResourceHandler<ItemResource> handler = AutomatedResourceHandler.manual(
            (IMekanismResourceHandler<ItemResource, BasicInventorySlot>) this::getSlots);

    public PatternSlotInternalInventory(MeAeMachine machine) {
        this(machine::getPatternSlots);
    }

    public PatternSlotInternalInventory(Supplier<List<BasicInventorySlot>> slots) {
        this.slots = slots;
    }

    @Override
    public ResourceHandler<ItemResource> toResourceHandler() {
        return this.handler;
    }

    @Override
    public int size() {
        return getSlots().size();
    }

    @Override
    public int getSlotLimit(int slot) {
        var pattern = getSlot(slot);
        return pattern.capacityAsInt(pattern.resource());
    }

    @Override
    public ItemStack getStackInSlot(int slotIndex) {
        return getSlot(slotIndex).asItemStack();
    }

    @Override
    public void setItemDirect(int slotIndex, ItemStack stack) {
        getSlot(slotIndex).setContents(ItemResource.of(stack), stack.getCount(), null);
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return !stack.isEmpty() && PatternDetailsHelper.isEncodedPattern(stack);
    }

    private BasicInventorySlot getSlot(int slot) {
        List<BasicInventorySlot> slots = getSlots();
        if (slot < 0 || slot >= slots.size()) {
            throw new IndexOutOfBoundsException("Pattern slot out of range: " + slot);
        }
        return slots.get(slot);
    }

    private List<BasicInventorySlot> getSlots() {
        return this.slots.get();
    }
}
