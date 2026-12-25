package com.beipuo.mekenergistics.upgrade;

import java.util.List;
import mekanism.common.tile.component.ITileComponent;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;

/** Snapshot carried only by tier-upgrade data, not by ordinary component saves. */
public interface MeUpgradeComponentState {
    String TRANSFER_TAG = "mekenergistics:tier_upgrade_state";

    CompoundTag mekenergistics$captureTierState(HolderLookup.Provider registries);

    static void captureTierState(CompoundTag components, HolderLookup.Provider registries,
            List<ITileComponent> sourceComponents) {
        for (ITileComponent component : sourceComponents) {
            if (component instanceof MeUpgradeComponentState state) {
                CompoundTag snapshot = state.mekenergistics$captureTierState(registries);
                if (!snapshot.isEmpty()) {
                    String key = component.getComponentKey();
                    CompoundTag componentTag = components.getCompoundOrEmpty(key);
                    componentTag.put(TRANSFER_TAG, snapshot);
                    components.put(key, componentTag);
                }
            }
        }
    }
}
