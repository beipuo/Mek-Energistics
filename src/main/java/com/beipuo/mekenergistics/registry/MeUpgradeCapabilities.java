package com.beipuo.mekenergistics.registry;

import appeng.api.AECapabilities;
import appeng.api.networking.IInWorldGridNodeHost;
import appeng.api.networking.IGridNode;
import appeng.api.util.AECableType;
import com.beipuo.mekenergistics.blockentity.api.MeUpgradeableMachine;
import com.beipuo.mekenergistics.compat.catalog.CompatMachineCatalog;
import com.beipuo.mekenergistics.upgrade.MeUpgradeSupportRegistrar;
import java.util.ArrayList;
import java.util.List;
import mekanism.common.registries.MekanismBlocks;
import mekanism.common.tile.TileEntityBoundingBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

public final class MeUpgradeCapabilities {
    private MeUpgradeCapabilities() {
    }

    public static void register(IEventBus eventBus) {
        eventBus.addListener(MeUpgradeCapabilities::registerCapabilities);
    }

    private static void registerCapabilities(RegisterCapabilitiesEvent event) {
        // NeoForge AE2 resolves cable hosts only via AECapabilities.IN_WORLD_GRID_NODE_HOST
        // (GridHelper.getNodeHost). Mixin-implemented IInWorldGridNodeHost is not enough.
        List<Block> upgradeTargetList = new ArrayList<>();
        CompatMachineCatalog.available()
                .map(spec -> BuiltInRegistries.BLOCK.get(spec.sourceBlockId()))
                .filter(block -> block != null && block != net.minecraft.world.level.block.Blocks.AIR)
                .forEach(upgradeTargetList::add);
        upgradeTargetList.addAll(MeUpgradeSupportRegistrar.externalPatternUpgradeBlocks());
        upgradeTargetList.addAll(MeUpgradeSupportRegistrar.nativeUpgradeBlocks());
        Block[] upgradeTargets = upgradeTargetList.stream().distinct().toArray(Block[]::new);
        if (upgradeTargets.length > 0) {
            event.registerBlock(AECapabilities.IN_WORLD_GRID_NODE_HOST,
                    (level, pos, state, blockEntity, context) ->
                            blockEntity instanceof MeUpgradeableMachine machine
                                    && machine.isMeUpgradeActive() ? machine : null,
                    upgradeTargets);
        }
        if (CompatMachineCatalog.available().anyMatch(spec -> spec.machine().isMekmmLargeMachine())) {
            event.registerBlock(AECapabilities.IN_WORLD_GRID_NODE_HOST,
                    (level, pos, state, blockEntity, context) -> {
                        if (!(blockEntity instanceof TileEntityBoundingBlock bounding)) {
                            return null;
                        }
                        if (bounding.getMainTile(pos) instanceof MeUpgradeableMachine machine
                                && machine.isMeUpgradeActive()
                                && machine.getMachine().isMekmmLargeMachine()) {
                            // Callers may hold on to the host, and the position they hand us is often a
                            // shared mutable one that the caller re-targets between sides.
                            BlockPos nodePos = pos.immutable();
                            return new IInWorldGridNodeHost() {
                                @Override
                                public IGridNode getGridNode(Direction side) {
                                    return machine.getRecipeAeSupport().getLargeMachineGridNode(nodePos, side);
                                }

                                @Override
                                public AECableType getCableConnectionType(Direction side) {
                                    IGridNode node = getGridNode(side);
                                    return node == null ? AECableType.NONE : machine.getCableConnectionType(side);
                                }
                            };
                        }
                        return null;
                    }, MekanismBlocks.BOUNDING_BLOCK.value());
        }
    }

}
