package com.beipuo.mekenergistics.upgrade;

import com.beipuo.mekenergistics.MekEnergistics;
import com.beipuo.mekenergistics.api.upgrade.MePatternAutomation;
import com.beipuo.mekenergistics.compat.catalog.CompatMachineCatalog;
import java.util.LinkedHashSet;
import java.util.List;
import mekanism.api.MekanismRegistries;
import mekanism.api.upgrade.Upgrade;
import mekanism.common.block.attribute.AttributeUpgradeSupport;
import mekanism.common.block.interfaces.ITypeBlock;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

/** Adds the ME cards to native I/O machines and existing compatibility hosts. */
public final class MeUpgradeSupportRegistrar {
    private MeUpgradeSupportRegistrar() {
    }

    public static void onCommonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(MeUpgradeSupportRegistrar::registerSupportedBlocks);
    }

    /** Use the same set for Mekanism upgrade support and AE2 cable discovery. */
    public static List<Block> upgradeBlocks() {
        var targets = new LinkedHashSet<>(MePatternAutomation.resolveRegisteredBlocks());
        CompatMachineCatalog.available().forEach(spec -> {
            Block source = BuiltInRegistries.BLOCK.getValue(spec.sourceBlockId());
            if (source != null && spec.sourceBlockId().equals(BuiltInRegistries.BLOCK.getKey(source))) {
                targets.add(source);
            }
        });
        return List.copyOf(targets);
    }

    static void registerSupportedBlocks() {
        upgradeBlocks().forEach(MeUpgradeSupportRegistrar::addMeUpgrades);
    }

    private static void addMeUpgrades(Block block) {
        if (!(block instanceof ITypeBlock typeBlock)) {
            return;
        }
        AttributeUpgradeSupport current = typeBlock.getType().get(AttributeUpgradeSupport.class);
        // Wrap the machine's original tag, without granting ME upgrades to every block
        // that happens to share it. Never replace unknown third-party support tags.
        Identifier tag = Identifier.fromNamespaceAndPath(MekEnergistics.MODID, "me");
        if (current != null) {
            Identifier original = current.supportedUpgrades().location();
            if (!original.getNamespace().equals("mekanism") || !original.getPath().startsWith("upgrade_support/")) {
                return;
            }
            tag = Identifier.fromNamespaceAndPath(MekEnergistics.MODID, original.getPath());
        }
        TagKey<Upgrade> supported = TagKey.create(MekanismRegistries.Keys.UPGRADES, tag);
        typeBlock.getType().add(new AttributeUpgradeSupport(supported));
    }
}
