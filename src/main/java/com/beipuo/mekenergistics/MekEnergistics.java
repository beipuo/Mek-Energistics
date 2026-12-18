package com.beipuo.mekenergistics;

import com.beipuo.mekenergistics.registry.MeUpgradeCapabilities;
import com.beipuo.mekenergistics.registry.ModDataComponents;
import com.beipuo.mekenergistics.registry.ModCreativeTabs;
import com.beipuo.mekenergistics.registry.ModItems;
import com.beipuo.mekenergistics.registry.ModLootModifiers;
import com.beipuo.mekenergistics.config.MekEnergisticsConfig;
import com.beipuo.mekenergistics.network.ModNetwork;
import com.beipuo.mekenergistics.upgrade.MeUpgradeSupportRegistrar;
import com.mojang.logging.LogUtils;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import org.slf4j.Logger;

@Mod(MekEnergistics.MODID)
public final class MekEnergistics {
    public static final String MODID = "mekenergistics";
    public static final Logger LOGGER = LogUtils.getLogger();

    public MekEnergistics(IEventBus modEventBus, ModContainer modContainer) {
        MekEnergisticsConfig.register(modContainer);
        ModItems.register(modEventBus);
        ModCreativeTabs.register(modEventBus);
        MeUpgradeCapabilities.register(modEventBus);
        ModDataComponents.register(modEventBus);
        ModLootModifiers.register(modEventBus);
        modEventBus.addListener(ModNetwork::register);
        modEventBus.addListener(MeUpgradeSupportRegistrar::onCommonSetup);

        LOGGER.info("Loading Mek Energistics");
    }
}

