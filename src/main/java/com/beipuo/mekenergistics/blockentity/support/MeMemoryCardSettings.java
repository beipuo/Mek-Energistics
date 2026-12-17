package com.beipuo.mekenergistics.blockentity.support;

import appeng.api.stacks.GenericStack;
import com.beipuo.mekenergistics.upgrade.MeInterfaceConfig;
import com.beipuo.mekenergistics.upgrade.MePassiveCraftingSettings;
import com.beipuo.mekenergistics.upgrade.MePassiveOrder;
import java.util.List;
import mekanism.api.security.IBlockSecurityUtils;
import appeng.api.ids.AEComponents;
import appeng.api.implementations.items.IMemoryCard;
import appeng.api.implementations.items.MemoryCardMessages;
import appeng.api.inventories.InternalInventory;
import appeng.core.definitions.AEItems;
import appeng.core.localization.PlayerMessages;
import appeng.helpers.patternprovider.PatternContainer;
import appeng.items.tools.MemoryCardItem;
import appeng.util.InteractionUtil;
import appeng.util.inv.AppEngInternalInventory;
import appeng.util.inv.PlayerInternalInventory;
import com.beipuo.mekenergistics.blockentity.api.AeOutputMode;
import com.beipuo.mekenergistics.blockentity.api.MeAeMachine;
import com.beipuo.mekenergistics.blockentity.api.MeFactoryAeMachine;
import com.beipuo.mekenergistics.common.machine.MeMekanismMachine;
import com.beipuo.mekenergistics.registry.ModBlocks;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.network.chat.Component;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;

public final class MeMemoryCardSettings {
    static final String OUTPUT_MODE = "mekenergistics.output_mode";
    static final String TERMINAL_NAME = "mekenergistics.pattern_terminal_name";
    static final String TERMINAL_VISIBLE = "mekenergistics.pattern_terminal_visible";
    static final String SMART_MULTIPLICATION = "mekenergistics.smart_multiplication";
    static final String PASSIVE_INTERVAL = "mekenergistics.passive_interval";
    static final String PASSIVE_MULTIPLIER = "mekenergistics.passive_multiplier";
    static final String PASSIVE_STOCK_LOW = "mekenergistics.passive_stock_low";
    static final String PASSIVE_STOCK_HIGH = "mekenergistics.passive_stock_high";
    static final String PASSIVE_RESERVE = "mekenergistics.passive_reserve";
    static final String PASSIVE_ORDER = "mekenergistics.passive_order";
    static final String INTERFACE_AUTO_CRAFTING = "mekenergistics.interface_auto_crafting";

    private MeMemoryCardSettings() {
    }

    public static ItemInteractionResult use(ItemStack heldItem, Level level, Player player, BlockEntity blockEntity) {
        if (!(heldItem.getItem() instanceof IMemoryCard memoryCard) || !(blockEntity instanceof PatternContainer patternContainer)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!isMePatternContainer(patternContainer)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide) {
            // Exporting copies every encoded pattern and importing overwrites them, so a memory
            // card must respect Mekanism's private/trusted machine security like the GUI does.
            if (!IBlockSecurityUtils.INSTANCE.canAccessOrDisplayError(player, level, blockEntity.getBlockPos(), blockEntity)) {
                return ItemInteractionResult.FAIL;
            }
            if (InteractionUtil.isInAlternateUseMode(player)) {
                DataComponentMap settings = exportSettings(patternContainer);
                if (!settings.isEmpty()) {
                    MemoryCardItem.clearCard(heldItem);
                    heldItem.applyComponents(settings);
                    memoryCard.notifyUser(player, MemoryCardMessages.SETTINGS_SAVED);
                }
            } else {
                Component source = heldItem.get(AEComponents.EXPORTED_SETTINGS_SOURCE);
                if (source != null && source.equals(sourceName(patternContainer))) {
                    importSettings(patternContainer, heldItem.getComponents(), player);
                    memoryCard.notifyUser(player, MemoryCardMessages.SETTINGS_LOADED);
                } else {
                    memoryCard.notifyUser(player, MemoryCardMessages.INVALID_MACHINE);
                }
            }
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    private static DataComponentMap exportSettings(PatternContainer patternContainer) {
        DataComponentMap.Builder builder = DataComponentMap.builder();
        builder.set(AEComponents.EXPORTED_SETTINGS_SOURCE, sourceName(patternContainer));
        Map<String, String> settings = new HashMap<>(exportMeSettings(patternContainer));
        AbstractMeAeSupport<?> support = supportOf(patternContainer);
        if (support != null && support.isInterfaceMode()) {
            // Without patterns the machine is always hidden; the card carries the player's own choice.
            settings.put(TERMINAL_VISIBLE, Boolean.toString(support.isVisibleInPatternAccessTerminal()));
            settings.put(INTERFACE_AUTO_CRAFTING, Boolean.toString(support.isInterfaceAutoCrafting()));
            builder.set(AEComponents.EXPORTED_CONFIG_INV, support.getInterfaceConfig().toList());
        }
        if (support == null || !support.isInterfaceOnly()) {
            builder.set(AEComponents.EXPORTED_PATTERNS, toPatternContents(patternContainer.getTerminalPatternInventory()));
            if (support != null) {
                putPatternModeSettings(settings, support, ((MeAeMachine) patternContainer).hasPassiveCraftingUpgrade());
            }
        }
        builder.set(AEComponents.EXPORTED_SETTINGS, Map.copyOf(settings));
        return builder.build();
    }

    private static void importSettings(PatternContainer patternContainer, DataComponentMap input, Player player) {
        Map<String, String> settings = input.get(AEComponents.EXPORTED_SETTINGS);
        AbstractMeAeSupport<?> support = supportOf(patternContainer);
        List<GenericStack> interfaceConfig = input.get(AEComponents.EXPORTED_CONFIG_INV);
        // Only what both machines have is copied: a card without patterns or without an interface
        // configuration must not wipe those of this machine.
        if ((support == null || !support.isInterfaceOnly()) && input.has(AEComponents.EXPORTED_PATTERNS)) {
            importPatterns(patternContainer, input, player);
            if (support != null && settings != null) {
                applyPatternModeSettings(settings, support);
            }
        }
        if (support != null && support.isInterfaceMode() && interfaceConfig != null) {
            MeInterfaceConfig config = support.getInterfaceConfig();
            for (int slot = 0; slot < config.size(); slot++) {
                config.setStack(slot, slot < interfaceConfig.size() ? interfaceConfig.get(slot) : null);
            }
            Boolean autoCrafting = settings == null ? null : parseBoolean(settings.get(INTERFACE_AUTO_CRAFTING));
            if (autoCrafting != null) {
                support.setInterfaceAutoCrafting(autoCrafting);
            }
        }
        importMeSettings(patternContainer, settings);
        if (patternContainer instanceof BlockEntity blockEntity) {
            blockEntity.setChanged();
        }
    }

    private static AbstractMeAeSupport<?> supportOf(PatternContainer patternContainer) {
        return patternContainer instanceof MeAeMachine machine ? machine.getRecipeAeSupport() : null;
    }

    private static void putPatternModeSettings(Map<String, String> settings, AbstractMeAeSupport<?> support,
            boolean passiveCrafting) {
        if (!passiveCrafting) {
            // Passive crafting forces this switch off, so its state says nothing about the choice.
            settings.put(SMART_MULTIPLICATION, Boolean.toString(support.isSmartPatternMultiplicationEnabled()));
            return;
        }
        MePassiveCraftingSettings passive = support.getPassiveCraftingSettings();
        settings.put(PASSIVE_INTERVAL, Integer.toString(passive.intervalTicks()));
        settings.put(PASSIVE_MULTIPLIER, Long.toString(passive.multiplier()));
        settings.put(PASSIVE_STOCK_LOW, Long.toString(passive.stockLow()));
        settings.put(PASSIVE_STOCK_HIGH, Long.toString(passive.stockHigh()));
        settings.put(PASSIVE_RESERVE, Long.toString(passive.reserve()));
        settings.put(PASSIVE_ORDER, Integer.toString(passive.order().ordinal()));
    }

    private static void applyPatternModeSettings(Map<String, String> settings, AbstractMeAeSupport<?> support) {
        Boolean smartMultiplication = parseBoolean(settings.get(SMART_MULTIPLICATION));
        if (smartMultiplication != null) {
            support.setSmartPatternMultiplicationEnabled(smartMultiplication);
        }
        MePassiveCraftingSettings passive = support.getPassiveCraftingSettings();
        if (settings.containsKey(PASSIVE_INTERVAL) || settings.containsKey(PASSIVE_MULTIPLIER)) {
            long interval = parseLong(settings.get(PASSIVE_INTERVAL), passive.intervalTicks());
            support.setPassiveCraftingSettings((int) Math.clamp(interval, MePassiveCraftingSettings.MIN_INTERVAL_TICKS,
                    MePassiveCraftingSettings.MAX_INTERVAL_TICKS),
                    parseLong(settings.get(PASSIVE_MULTIPLIER), passive.multiplier()));
        }
        if (settings.containsKey(PASSIVE_STOCK_LOW) || settings.containsKey(PASSIVE_STOCK_HIGH)) {
            support.setPassiveStockTarget(parseLong(settings.get(PASSIVE_STOCK_LOW), passive.stockLow()),
                    parseLong(settings.get(PASSIVE_STOCK_HIGH), passive.stockHigh()));
        }
        if (settings.containsKey(PASSIVE_RESERVE) || settings.containsKey(PASSIVE_ORDER)) {
            support.setPassiveReserve(parseLong(settings.get(PASSIVE_RESERVE), passive.reserve()),
                    MePassiveOrder.byId((int) parseLong(settings.get(PASSIVE_ORDER), passive.order().ordinal())));
        }
    }

    static long parseLong(String value, long fallback) {
        try {
            return value == null ? fallback : Long.parseLong(value);
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    static Map<String, String> exportMeSettings(PatternContainer patternContainer) {
        Map<String, String> settings = new HashMap<>();
        if (patternContainer instanceof MeAeMachine machine) {
            putMeSettings(settings, machine.getAeOutputMode(), machine.getCustomPatternTerminalName(),
                    machine.isVisibleInTerminal());
        } else if (patternContainer instanceof MeFactoryAeMachine machine) {
            putMeSettings(settings, machine.getAeOutputMode(), machine.getCustomPatternTerminalName(),
                    machine.isVisibleInTerminal());
        }
        return Map.copyOf(settings);
    }

    private static void putMeSettings(Map<String, String> settings, AeOutputMode outputMode, String terminalName,
            boolean terminalVisible) {
        settings.put(OUTPUT_MODE, outputMode.name());
        settings.put(TERMINAL_NAME, terminalName);
        settings.put(TERMINAL_VISIBLE, Boolean.toString(terminalVisible));
    }

    static void importMeSettings(PatternContainer patternContainer, Map<String, String> settings) {
        if (settings == null) {
            return;
        }
        AeOutputMode outputMode = parseOutputMode(settings.get(OUTPUT_MODE));
        String terminalName = settings.get(TERMINAL_NAME);
        Boolean terminalVisible = parseBoolean(settings.get(TERMINAL_VISIBLE));
        if (patternContainer instanceof MeAeMachine machine) {
            applyMeSettings(machine, outputMode, terminalName, terminalVisible);
        } else if (patternContainer instanceof MeFactoryAeMachine machine) {
            applyMeSettings(machine, outputMode, terminalName, terminalVisible);
        }
    }

    private static void applyMeSettings(MeAeMachine machine, AeOutputMode outputMode, String terminalName,
            Boolean terminalVisible) {
        if (outputMode != null) {
            machine.setAeOutputMode(outputMode);
        }
        if (terminalName != null) {
            machine.setCustomPatternTerminalName(terminalName);
        }
        if (terminalVisible != null) {
            machine.setVisibleInPatternAccessTerminal(terminalVisible);
        }
    }

    private static void applyMeSettings(MeFactoryAeMachine machine, AeOutputMode outputMode, String terminalName,
            Boolean terminalVisible) {
        if (outputMode != null) {
            machine.setAeOutputMode(outputMode);
        }
        if (terminalName != null) {
            machine.setCustomPatternTerminalName(terminalName);
        }
        if (terminalVisible != null) {
            machine.setVisibleInPatternAccessTerminal(terminalVisible);
        }
    }

    static AeOutputMode parseOutputMode(String value) {
        if (value == null) {
            return null;
        }
        try {
            return AeOutputMode.valueOf(value);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    static Boolean parseBoolean(String value) {
        return "true".equalsIgnoreCase(value) ? Boolean.TRUE
                : "false".equalsIgnoreCase(value) ? Boolean.FALSE : null;
    }

    private static ItemContainerContents toPatternContents(InternalInventory inventory) {
        AppEngInternalInventory exported = new AppEngInternalInventory(inventory.size());
        for (int slot = 0; slot < inventory.size(); slot++) {
            exported.setItemDirect(slot, inventory.getStackInSlot(slot).copy());
        }
        return exported.toItemContainerContents();
    }

    private static void importPatterns(PatternContainer patternContainer, DataComponentMap input, Player player) {
        InternalInventory patternInventory = patternContainer.getTerminalPatternInventory();
        ItemContainerContents patterns = input.getOrDefault(AEComponents.EXPORTED_PATTERNS, ItemContainerContents.EMPTY);
        clearPatternInventory(patternInventory, player);

        AppEngInternalInventory desiredPatterns = new AppEngInternalInventory(patternInventory.size());
        desiredPatterns.fromItemContainerContents(patterns);

        int blankPatternsAvailable = player.getAbilities().instabuild ? Integer.MAX_VALUE : player.getInventory().countItem(AEItems.BLANK_PATTERN.asItem());
        int blankPatternsUsed = 0;
        for (int slot = 0; slot < desiredPatterns.size(); slot++) {
            ItemStack desired = desiredPatterns.getStackInSlot(slot);
            if (desired.isEmpty()) {
                continue;
            }
            var pattern = MePatternDecodeHelper.safeDecode(desired, player.level(), "memory card import");
            if (pattern == null) {
                continue;
            }
            blankPatternsUsed++;
            if (blankPatternsAvailable >= blankPatternsUsed) {
                ItemStack remainder = patternInventory.addItems(pattern.getDefinition().toStack());
                if (!remainder.isEmpty()) {
                    blankPatternsUsed--;
                }
            }
        }

        if (blankPatternsUsed > 0 && !player.getAbilities().instabuild) {
            new PlayerInternalInventory(player.getInventory()).removeItems(blankPatternsUsed, AEItems.BLANK_PATTERN.stack(), null);
        }
        if (blankPatternsUsed > blankPatternsAvailable) {
            player.sendSystemMessage(PlayerMessages.MissingBlankPatterns.text(blankPatternsUsed - blankPatternsAvailable));
        }
    }

    private static void clearPatternInventory(InternalInventory patternInventory, Player player) {
        if (player.getAbilities().instabuild) {
            patternInventory.clear();
            return;
        }
        int blankPatternCount = 0;
        for (int slot = 0; slot < patternInventory.size(); slot++) {
            ItemStack pattern = patternInventory.getStackInSlot(slot);
            if (pattern.isEmpty()) {
                continue;
            }
            if (pattern.is(AEItems.CRAFTING_PATTERN.asItem())
                    || pattern.is(AEItems.PROCESSING_PATTERN.asItem())
                    || pattern.is(AEItems.SMITHING_TABLE_PATTERN.asItem())
                    || pattern.is(AEItems.STONECUTTING_PATTERN.asItem())
                    || pattern.is(AEItems.BLANK_PATTERN.asItem())) {
                blankPatternCount += pattern.getCount();
            } else {
                player.getInventory().placeItemBackInInventory(pattern);
            }
            patternInventory.setItemDirect(slot, ItemStack.EMPTY);
        }
        if (blankPatternCount > 0) {
            player.getInventory().placeItemBackInInventory(AEItems.BLANK_PATTERN.stack(blankPatternCount), false);
        }
    }

    private static Component sourceName(PatternContainer patternContainer) {
        // All machines of the automation API share one identity although their recipes differ.
        if (patternContainer instanceof MeAeMachine machine && patternContainer instanceof BlockEntity blockEntity
                && machine.getMachine() == MeMekanismMachine.MEKANISM_MAGIC_AUTOMATION) {
            return blockEntity.getBlockState().getBlock().getName();
        }
        if (patternContainer instanceof MeAeMachine meAeMachine) {
            return Component.translatable(meAeMachine.getMachine().translationKey());
        }
        if (patternContainer instanceof MeFactoryAeMachine factoryAeMachine) {
            return Component.translatable(factoryAeMachine.getMachine().translationKey());
        }
        if (patternContainer instanceof BlockEntity blockEntity) {
            MeMekanismMachine machine = ModBlocks.getMachine(blockEntity.getBlockState().getBlock());
            return machine == null ? blockEntity.getBlockState().getBlock().asItem().getDescription() : Component.translatable(machine.translationKey());
        }
        return Component.empty();
    }

    private static boolean isMePatternContainer(PatternContainer patternContainer) {
        return patternContainer instanceof MeAeMachine || patternContainer instanceof MeFactoryAeMachine;
    }
}
