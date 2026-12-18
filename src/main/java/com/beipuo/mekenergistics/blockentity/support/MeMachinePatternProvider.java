package com.beipuo.mekenergistics.blockentity.support;

import appeng.api.crafting.IPatternDetails;
import appeng.api.implementations.blockentities.PatternContainerGroup;
import appeng.api.inventories.InternalInventory;
import appeng.api.networking.IManagedGridNode;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.KeyCounter;
import appeng.helpers.patternprovider.PatternProviderLogic;
import appeng.helpers.patternprovider.PatternProviderLogicHost;
import com.beipuo.mekenergistics.blockentity.api.MeAeMachine;
import java.util.EnumSet;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.entity.BlockEntity;

/** AE2 provider whose only destination is the host machine's own input slots. */
public final class MeMachinePatternProvider implements PatternProviderLogicHost, ICraftingProvider {
    private final MeAeMachine machine;
    private final PatternProviderLogic logic;

    MeMachinePatternProvider(IManagedGridNode node, MeAeMachine machine) {
        this.machine = machine;
        this.logic = new MachineLogic(node, this);
    }

    @Override public PatternProviderLogic getLogic() { return logic; }
    @Override public BlockEntity getBlockEntity() { return machine.getAeOwnerTile(); }
    @Override public EnumSet<Direction> getTargets() { return EnumSet.noneOf(Direction.class); }
    @Override public void saveChanges() { machine.saveChanges(); }
    @Override public ItemStack getMainMenuIcon() { return machine.getTerminalIconStack(); }
    @Override public AEItemKey getTerminalIcon() { return AEItemKey.of(machine.getTerminalIconStack()); }
    @Override public boolean isVisibleInTerminal() { return machine.isVisibleInTerminal(); }
    @Override public List<IPatternDetails> getAvailablePatterns() { return logic.getAvailablePatterns(); }
    @Override public int getPatternPriority() { return logic.getPatternPriority(); }
    @Override public boolean isBusy() { return logic.isBusy(); }

    @Override
    public boolean pushPattern(IPatternDetails pattern, KeyCounter[] inputs) {
        return logic.pushPattern(pattern, inputs);
    }

    private static final class MachineLogic extends PatternProviderLogic {
        private final MeAeMachine machine;

        MachineLogic(IManagedGridNode node, MeMachinePatternProvider host) {
            // Pattern slots are persisted by the machine. There is no second AE2 inventory.
            super(node, host, 0);
            machine = host.machine;
        }

        @Override public InternalInventory getPatternInv() { return machine.getTerminalPatternInventory(); }
        @Override public PatternContainerGroup getTerminalGroup() { return machine.getTerminalGroup(); }
        @Override public long getSortValue() { return machine.getTerminalSortOrder(); }
        @Override public List<IPatternDetails> getAvailablePatterns() { return machine.getAvailablePatterns(); }
        @Override public void updatePatterns() { machine.getRecipeAeSupport().updatePatterns(); }
        @Override public int getPriority() { return machine.getPatternPriority(); }
        @Override public int getPatternPriority() { return getPriority(); }
        @Override public void setPriority(int priority) { machine.getRecipeAeSupport().setPatternPriority(priority); }
        @Override public boolean isBusy() { return machine.isBusy(); }

        @Override
        public boolean pushPattern(IPatternDetails pattern, KeyCounter[] inputs) {
            // Accept the complete AE2 submission or reject it. Never buffer overflow or send it
            // to a neighbor, so the native send list accurately remains empty after success.
            return machine.pushPattern(pattern, inputs);
        }
    }
}
