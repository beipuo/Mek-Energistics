package com.beipuo.mekenergistics.blockentity.support;

import appeng.api.config.Actionable;
import appeng.api.crafting.IPatternDetails;
import appeng.api.implementations.blockentities.ICraftingMachine;
import appeng.api.implementations.blockentities.PatternContainerGroup;
import appeng.api.inventories.InternalInventory;
import appeng.api.networking.IManagedGridNode;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.helpers.patternprovider.PatternProviderLogic;
import appeng.helpers.patternprovider.PatternProviderLogicHost;
import appeng.helpers.patternprovider.PatternProviderTarget;
import com.beipuo.mekenergistics.blockentity.api.MeAeMachine;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

/** The grid service is AE2's own logic. This host is its only crafting destination. */
public final class MeMachinePatternProvider implements PatternProviderLogicHost, ICraftingMachine, PatternProviderTarget {
    private final MeAeMachine machine;
    private final PatternProviderLogic logic;

    MeMachinePatternProvider(IManagedGridNode node, MeAeMachine machine) {
        this.machine = machine;
        // The inventory is already owned and persisted by the Mekanism slots.
        this.logic = new PatternProviderLogic(node, this, 0);
    }

    @Override public PatternProviderLogic getLogic() { return logic; }
    @Override public BlockEntity getBlockEntity() { return machine.getAeOwnerTile(); }
    @Override public void saveChanges() { machine.saveChanges(); }
    @Override public ItemStack getMainMenuIcon() { return machine.getTerminalIconStack(); }
    @Override public AEItemKey getTerminalIcon() { return AEItemKey.of(machine.getTerminalIconStack()); }
    @Override public boolean isVisibleInTerminal() { return machine.isVisibleInTerminal(); }
    @Override public InternalInventory getTerminalPatternInventory() { return machine.getTerminalPatternInventory(); }
    @Override public PatternContainerGroup getTerminalGroup() { return machine.getTerminalGroup(); }
    @Override public PatternContainerGroup getCraftingMachineInfo() { return machine.getTerminalGroup(); }
    @Override public long getTerminalSortOrder() { return machine.getTerminalSortOrder(); }
    @Override public boolean acceptsPlans() { return true; }

    public boolean unavailable() { return machine.isBusy(); }
    public boolean publishesPatterns() { return !MeAeMachine.modeOf(machine).isInterfaceOnly(); }

    @Override
    public EnumSet<Direction> getTargets() {
        // Inventory probes use a direction as a route identifier. Never advertise a neighboring
        // machine as our destination. Direct crafting also works when every face is occupied.
        var tile = getBlockEntity();
        var level = tile.getLevel();
        if (level != null && !unavailable()) {
            for (Direction side : Direction.values()) {
                var pos = tile.getBlockPos().relative(side);
                if (level.isLoaded(pos) && level.getBlockEntity(pos) == null
                        && ICraftingMachine.of(level, pos, side.getOpposite()) == null) {
                    return EnumSet.of(side);
                }
            }
        }
        return EnumSet.noneOf(Direction.class);
    }

    @Override
    public boolean pushPattern(IPatternDetails pattern, KeyCounter[] inputs, Direction side) {
        return machine.pushPattern(pattern, inputs);
    }

    @Override
    public long insert(AEKey key, long amount, Actionable mode) {
        return unavailable() ? 0 : machine.getRecipeAeSupport().insertProviderInput(key, amount, mode);
    }

    @Override
    public boolean containsPatternInput(Set<AEKey> keys) {
        return machine.getRecipeAeSupport().containsProviderInput(keys);
    }

    public boolean deliver(List<GenericStack> stacks) {
        return !unavailable() && machine.getRecipeAeSupport().deliverProviderInputs(stacks);
    }
}
