package com.beipuo.mekenergistics.config;

import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;

public final class MekEnergisticsConfig {
    public static final int PATTERN_SLOT_COLUMNS = 9;
    public static final int PATTERN_SLOT_ROWS = 4;
    public static final int PATTERN_SLOTS_PER_PAGE = PATTERN_SLOT_COLUMNS * PATTERN_SLOT_ROWS;

    private static final int DEFAULT_PATTERN_PAGES = 2;
    private static final int MIN_PATTERN_PAGES = 1;
    private static final int MAX_PATTERN_PAGES = 16;
    public static final int MAX_PATTERN_CACHE_BYTES = (MAX_PATTERN_PAGES * PATTERN_SLOTS_PER_PAGE + 7) / 8;

    private static ModConfigSpec.IntValue patternPages;
    private static ModConfigSpec.BooleanValue passiveCraftingUsesEnergy;
    private static ModConfigSpec.BooleanValue preferNetworkEnergy;
    private static ModConfigSpec serverSpec;

    private MekEnergisticsConfig() {
    }

    public static void register(ModContainer container) {
        container.registerConfig(ModConfig.Type.SYNCED, buildServerSpec());
    }

    /**
     * Values that decide machine container structure and energy routing. These must be identical on
     * both sides of a connection: {@link #patternSlots()} feeds inventory slot indices, so a client
     * disagreeing with the server would mis-index every slot interaction. SYNCED configs are sent
     * to connected clients when they join.
     */
    private static ModConfigSpec buildServerSpec() {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
        patternPages = builder
                .comment("Number of 4x9 encoded pattern pages available in each ME machine.",
                        "Default: 2 pages, 72 pattern slots.",
                        "Reducing this value hides higher slots, but their saved NBT remains on the machine.",
                        "Requires a world restart: the slot layout of loaded machines cannot change while they exist.")
                .worldRestart()
                .defineInRange("patternPages", DEFAULT_PATTERN_PAGES, MIN_PATTERN_PAGES, MAX_PATTERN_PAGES);
        preferNetworkEnergy = builder
                .comment("Prefer network energy when an ME machine is connected to an AE network.",
                        "When enabled, refill the local FE buffer from AE below 50% capacity.",
                        "When disabled, wait until below 25% and refill to 50%.")
                .define("preferNetworkEnergy", true);
        passiveCraftingUsesEnergy = builder
                .comment("Make the ME Passive Crafting upgrade pay AE power for the inputs it takes from the network,",
                        "like an ME Interface does.")
                .define("passiveCraftingUsesEnergy", false);
        serverSpec = builder.build();
        return serverSpec;
    }

    private static boolean serverReady() {
        return serverSpec != null && serverSpec.isLoaded();
    }

    public static int patternPages() {
        return serverReady() ? patternPages.get() : DEFAULT_PATTERN_PAGES;
    }

    public static int patternSlots() {
        return patternPages() * PATTERN_SLOTS_PER_PAGE;
    }

    public static boolean preferNetworkEnergy() {
        return !serverReady() || preferNetworkEnergy.get();
    }

    public static boolean passiveCraftingUsesEnergy() {
        return serverReady() && passiveCraftingUsesEnergy.get();
    }
}
