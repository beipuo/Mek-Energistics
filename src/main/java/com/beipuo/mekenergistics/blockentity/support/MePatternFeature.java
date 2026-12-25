package com.beipuo.mekenergistics.blockentity.support;

import appeng.api.crafting.IPatternDetails;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

final class MePatternFeature {
    interface Context {
        Level level();
        void setRebuild(boolean value);
        void deferUpdate();
        List<IPatternDetails> published();
        int patternSlotCount();
        ItemStack encodedPattern(int slot);
        BlockPos position();
        String patternOwnerName();
        void requestCraftingUpdate();
        void refreshDispatch();
        void dirty();
        void resetPatterns();
        void invalidateSupply();
        void registerPattern(IPatternDetails pattern);
    }

    private final Context host;

    MePatternFeature(Context host) {
        this.host = host;
    }

    final Set<AEKey> patternInputKeys = new HashSet<>();
    final Set<AEItemKey> patternDefinitions = new HashSet<>();
    final Set<IPatternDetails> patternLookup = new HashSet<>();

    void rebuildPatternCache(boolean saveChanges) {
        if (host.level() == null) {
            host.setRebuild(true);
            host.deferUpdate();
            return;
        }
        host.setRebuild(false);
        // Reuse the exact objects published by AE2. Only decode locally before node creation
        // or on the client, where no native grid service exists.
        var published = host.published();
        clearPatterns();
        if (published != null) {
            published.forEach(this::addPattern);
        } else {
            for (int slot = 0; slot < host.patternSlotCount(); slot++) {
                ItemStack stack = host.encodedPattern(slot);
                if (stack.isEmpty()) continue;
                IPatternDetails pattern = MePatternDecodeHelper.safeDecode(stack, host.level(),
                        host.position(), host.patternOwnerName());
                if (pattern != null) addPattern(pattern);
            }
            host.requestCraftingUpdate();
        }
        host.refreshDispatch();
        if (saveChanges) {
            host.dirty();
        }
    }

    void clearPatterns() {
        host.resetPatterns();
        patternLookup.clear();
        patternDefinitions.clear();
        patternInputKeys.clear();
        host.invalidateSupply();
    }

    void addPattern(IPatternDetails pattern) {
        host.registerPattern(pattern);
        patternLookup.add(pattern);
        if (pattern.getDefinition() != null) {
            patternDefinitions.add(pattern.getDefinition());
        }
        for (IPatternDetails.IInput input : pattern.getInputs()) {
            for (GenericStack possible : input.getPossibleInputs()) {
                patternInputKeys.add(possible.what());
            }
        }
        host.invalidateSupply();
    }
}
