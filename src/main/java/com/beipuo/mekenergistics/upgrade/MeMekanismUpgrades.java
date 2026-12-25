package com.beipuo.mekenergistics.upgrade;

import com.beipuo.mekenergistics.MekEnergistics;
import mekanism.api.MekanismRegistries;
import mekanism.api.upgrade.IUpgradeHelper;
import mekanism.api.upgrade.Upgrade;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/** Only keys are global. Upgrade holders belong to the current world's data pack registry. */
public final class MeMekanismUpgrades {
    private MeMekanismUpgrades() {
    }

    private static ResourceKey<Upgrade> key(MeUpgradeType type) {
        return ResourceKey.create(MekanismRegistries.Keys.UPGRADES,
                Identifier.fromNamespaceAndPath(MekEnergistics.MODID, type.getSerializedName()));
    }

    private static final ResourceKey<Upgrade> PATTERN_PROVIDER = key(MeUpgradeType.PATTERN_PROVIDER);
    private static final ResourceKey<Upgrade> PASSIVE_CRAFTING = key(MeUpgradeType.PASSIVE_CRAFTING);
    private static final ResourceKey<Upgrade> OUTPUT_INTERFACE = key(MeUpgradeType.OUTPUT_INTERFACE);

    public static ResourceKey<Upgrade> forType(MeUpgradeType type) {
        return switch (type) {
            case PATTERN_PROVIDER -> PATTERN_PROVIDER;
            case PASSIVE_CRAFTING -> PASSIVE_CRAFTING;
            case OUTPUT_INTERFACE -> OUTPUT_INTERFACE;
        };
    }

    public static @Nullable MeUpgradeType toType(@Nullable Holder<Upgrade> upgrade) {
        if (upgrade == null) return null;
        if (upgrade.is(PATTERN_PROVIDER)) return MeUpgradeType.PATTERN_PROVIDER;
        if (upgrade.is(PASSIVE_CRAFTING)) return MeUpgradeType.PASSIVE_CRAFTING;
        if (upgrade.is(OUTPUT_INTERFACE)) return MeUpgradeType.OUTPUT_INTERFACE;
        return null;
    }

    public static ItemStack stack(HolderLookup.Provider registries, MeUpgradeType type) {
        var upgrade = registries.lookupOrThrow(MekanismRegistries.Keys.UPGRADES).getOrThrow(forType(type));
        return IUpgradeHelper.INSTANCE.asStack(upgrade);
    }
}
