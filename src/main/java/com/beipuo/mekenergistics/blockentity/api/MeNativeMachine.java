package com.beipuo.mekenergistics.blockentity.api;

import mekanism.common.inventory.container.MekanismContainer;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;

/**
 * A machine that is an ME block itself, as opposed to a plain machine carrying an ME upgrade.
 *
 * <p>The lifecycle mixins call these methods for every such tile, so machine classes do not repeat
 * the hooks. They use names no other interface shares: the third-party base classes receive
 * concrete methods from the upgrade mixins, and those would win over a default of the same name.
 */
public interface MeNativeMachine extends MeAeMachine {
    default void attachNativeMeNode() {
        getRecipeAeSupport().createOnFirstTick();
    }

    /** Also covers chunk unloading: a chunk removes every block entity right after notifying it. */
    default void detachNativeMeNode() {
        getRecipeAeSupport().destroyNode();
    }

    void trackNativeMeState(MekanismContainer container);

    void saveNativeMeState(CompoundTag tag, HolderLookup.Provider registries);

    void loadNativeMeState(CompoundTag tag, HolderLookup.Provider registries);
}
