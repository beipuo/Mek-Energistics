package com.beipuo.mekenergistics.registry;

import com.beipuo.mekenergistics.MekEnergistics;
import com.beipuo.mekenergistics.item.MeUpgradeItem;
import com.beipuo.mekenergistics.upgrade.MeUpgradeType;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModItems {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(MekEnergistics.MODID);
    public static final DeferredItem<MeUpgradeItem> ME_PATTERN_PROVIDER_UPGRADE =
            registerUpgrade("upgrade_me_pattern_provider", MeUpgradeType.PATTERN_PROVIDER);
    public static final DeferredItem<MeUpgradeItem> ME_PASSIVE_CRAFTING_UPGRADE =
            registerUpgrade("upgrade_me_passive_crafting", MeUpgradeType.PASSIVE_CRAFTING);
    public static final DeferredItem<MeUpgradeItem> ME_OUTPUT_INTERFACE_UPGRADE =
            registerUpgrade("upgrade_me_output_interface", MeUpgradeType.OUTPUT_INTERFACE);

    private ModItems() {
    }

    private static DeferredItem<MeUpgradeItem> registerUpgrade(String name, MeUpgradeType type) {
        return ITEMS.register(name, () -> new MeUpgradeItem(type, new Item.Properties()));
    }

    public static void register(IEventBus eventBus) {
        ITEMS.register(eventBus);
    }
}
