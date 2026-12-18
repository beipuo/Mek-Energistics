package com.beipuo.mekenergistics.upgrade;

import com.beipuo.mekenergistics.api.upgrade.MePatternAutomation;
import com.beipuo.mekenergistics.compat.OptionalCompatClasses;
import com.beipuo.mekenergistics.compat.catalog.CompatMachineCatalog;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import mekanism.api.Upgrade;
import mekanism.common.block.attribute.AttributeUpgradeSupport;
import mekanism.common.block.interfaces.ITypeBlock;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;

/** Adds the ME cards to native I/O machines and existing compatibility hosts. */
public final class MeUpgradeSupportRegistrar {
    private static final String MEKANISM_MAGIC_MOD_ID = "mekanism_magic";
    /** Dimensional miner publishes the automation API but rejects pattern automation. */
    private static final String MEKANISM_MAGIC_NO_PATTERN_BLOCK = "dimension_miner";

    private MeUpgradeSupportRegistrar() {
    }

    public static void onCommonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(MeUpgradeSupportRegistrar::registerSupportedBlocks);
    }

    /**
     * External blocks that accept ME pattern cards: SPI-registered hosts plus discovered Magic
     * machines. Shared with AE capability registration so cables can discover the same hosts
     * NeoForge AE2 finds only through {@code AECapabilities.IN_WORLD_GRID_NODE_HOST}.
     */
    public static List<Block> externalPatternUpgradeBlocks() {
        LinkedHashSet<Block> blocks = new LinkedHashSet<>();
        blocks.addAll(MePatternAutomation.resolveRegisteredBlocks());
        blocks.addAll(magicPatternUpgradeBlocks());
        return List.copyOf(blocks);
    }

    public static List<Block> nativeUpgradeBlocks() {
        List<Block> blocks = new ArrayList<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            if (NativeMachineIoProfiles.supportsBlock(block)) {
                blocks.add(block);
            }
        }
        return List.copyOf(blocks);
    }

    /**
     * Magic blocks that accept ME pattern cards. Dimensional miner is excluded because it reports
     * {@code supportsPatternAutomation = false}.
     */
    public static List<Block> magicPatternUpgradeBlocks() {
        if (!OptionalCompatClasses.hasMekanismMagic()) {
            return List.of();
        }
        List<Block> blocks = new ArrayList<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
            if (MEKANISM_MAGIC_MOD_ID.equals(id.getNamespace())
                    && !MEKANISM_MAGIC_NO_PATTERN_BLOCK.equals(id.getPath())
                    && block instanceof ITypeBlock) {
                blocks.add(block);
            }
        }
        return List.copyOf(blocks);
    }

    static void registerSupportedBlocks() {
        List<Block> targets = new ArrayList<>();
        CompatMachineCatalog.available().forEach(spec -> {
            Block source = BuiltInRegistries.BLOCK.get(spec.sourceBlockId());
            if (BuiltInRegistries.BLOCK.getKey(source).equals(spec.sourceBlockId())) {
                targets.add(source);
            }
        });
        targets.addAll(externalPatternUpgradeBlocks());
        targets.addAll(nativeUpgradeBlocks());
        targets.forEach(MeUpgradeSupportRegistrar::addMeUpgrades);
    }

    private static void addMeUpgrades(Block block) {
        if (!(block instanceof ITypeBlock typeBlock)) {
            return;
        }
        AttributeUpgradeSupport current = typeBlock.getType().get(AttributeUpgradeSupport.class);
        Set<Upgrade> supported = new LinkedHashSet<>();
        if (current != null) {
            supported.addAll(current.supportedUpgrades());
        }
        supported.add(MeMekanismUpgrades.patternProvider());
        supported.add(MeMekanismUpgrades.passiveCrafting());
        supported.add(MeMekanismUpgrades.outputInterface());
        typeBlock.getType().add(AttributeUpgradeSupport.create(supported.toArray(Upgrade[]::new)));
    }
}
