package com.beipuo.mekenergistics.registry;

import appeng.api.AECapabilities;
import com.beipuo.mekenergistics.blockentity.api.MeUpgradeableMachine;
import com.beipuo.mekenergistics.upgrade.MeUpgradeSupportRegistrar;
import net.minecraft.world.level.block.Block;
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
        Block[] upgradeTargets = MeUpgradeSupportRegistrar.upgradeBlocks().toArray(Block[]::new);
        if (upgradeTargets.length > 0) {
            event.registerBlock(AECapabilities.IN_WORLD_GRID_NODE_HOST,
                    (level, pos, state, blockEntity, context) ->
                            blockEntity instanceof MeUpgradeableMachine machine
                                    && machine.isMeUpgradeActive() ? machine : null,
                    upgradeTargets);
        }
    }
}
