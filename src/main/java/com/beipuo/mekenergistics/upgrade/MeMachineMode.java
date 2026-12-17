package com.beipuo.mekenergistics.upgrade;

/**
 * Unified machine running mode derived from the installed ME upgrades. Passive crafting is an
 * additive capability of the modes that run patterns, never a mode of its own.
 */
public enum MeMachineMode {
    /** Neither card installed; native ME machines still run their built-in patterns. */
    NONE,
    /** ME pattern provider upgrade installed (optionally with passive crafting). */
    PATTERN_PROVIDER,
    /** ME supply interface upgrade alone; it also suspends the patterns of native ME machines. */
    OUTPUT_INTERFACE,
    /** Both cards: the interface keeps some inputs stocked and patterns deliver the others. */
    COMBINED;

    private static final MeMachineMode[] VALUES = values();

    public static MeMachineMode of(boolean patternProvider, boolean supplyInterface) {
        if (supplyInterface) {
            return patternProvider ? COMBINED : OUTPUT_INTERFACE;
        }
        return patternProvider ? PATTERN_PROVIDER : NONE;
    }

    public static MeMachineMode byId(int id) {
        return id >= 0 && id < VALUES.length ? VALUES[id] : NONE;
    }

    public boolean isPatternProvider() {
        return this == PATTERN_PROVIDER || this == COMBINED;
    }

    public boolean isOutputInterface() {
        return this == OUTPUT_INTERFACE || this == COMBINED;
    }

    /** The interface has the machine to itself: no patterns, passive crafting or network power. */
    public boolean isInterfaceOnly() {
        return this == OUTPUT_INTERFACE;
    }
}
