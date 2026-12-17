package com.beipuo.mekenergistics.upgrade;

/** Which pattern the ME passive crafting upgrade tries first. Ordinals are saved and synchronized. */
public enum MePassiveOrder {
    /** Every pattern gets its turn. */
    ROUND_ROBIN,
    /** Slot order; a later pattern runs only while no earlier one can. */
    IN_ORDER,
    /** The pattern whose main output the network holds least of. */
    LOWEST_STOCK;

    private static final MePassiveOrder[] VALUES = values();

    public static MePassiveOrder byId(int id) {
        return id >= 0 && id < VALUES.length ? VALUES[id] : ROUND_ROBIN;
    }

    public MePassiveOrder next() {
        return VALUES[(ordinal() + 1) % VALUES.length];
    }
}
