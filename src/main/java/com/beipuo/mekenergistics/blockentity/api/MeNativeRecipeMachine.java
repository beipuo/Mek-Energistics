package com.beipuo.mekenergistics.blockentity.api;

import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.networking.security.IActionHost;
import com.beipuo.mekenergistics.blockentity.support.MeRecipeMachineAeSupport;
import mekanism.common.inventory.container.MekanismContainer;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;

/** A standalone ME machine that keeps its output mode in the tile. */
public interface MeNativeRecipeMachine extends MeNativeMachine, ICraftingProvider, MeSmartCableConnection, IActionHost {
    @Override
    MeRecipeMachineAeSupport<?> getRecipeAeSupport();

    /** Assigns the output mode without marking the tile as changed. */
    void restoreAeOutputMode(AeOutputMode mode);

    @Override
    default void trackNativeMeState(MekanismContainer container) {
        getRecipeAeSupport().addAeTrackers(container, this::getAeOutputMode, this::restoreAeOutputMode);
    }

    @Override
    default void saveNativeMeState(CompoundTag tag, HolderLookup.Provider registries) {
        getRecipeAeSupport().saveAeState(tag, registries, getAeOutputMode());
    }

    @Override
    default void loadNativeMeState(CompoundTag tag, HolderLookup.Provider registries) {
        AeOutputMode saved = getRecipeAeSupport().loadAeState(tag, registries);
        if (tag.contains("AeOutputMode")) {
            restoreAeOutputMode(saved);
        }
    }
}
