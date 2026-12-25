package com.beipuo.mekenergistics.blockentity.api;

import mekanism.common.lib.transmitter.TransmissionType;

public enum AeOutputMode {
    ITEMS(1, true, false),
    NONE(3, false, false),
    ITEMS_FLUIDS(5, true, true),
    FLUIDS(7, false, true);

    private static final AeOutputMode[] VALUES = values();
    private final int id;
    private final boolean items;
    private final boolean fluids;

    AeOutputMode(int id, boolean items, boolean fluids) {
        this.id = id;
        this.items = items;
        this.fluids = fluids;
    }

    public int id() {
        return this.id;
    }

    public boolean items() {
        return this.items;
    }

    public boolean fluids() {
        return this.fluids;
    }

    public AeOutputMode next() {
        return VALUES[(ordinal() + 1) % VALUES.length];
    }

    public AeOutputMode toggle(TransmissionType type) {
        return switch (type) {
            case ITEM -> byFlags(!this.items, this.fluids);
            case FLUID -> byFlags(this.items, !this.fluids);
            default -> this;
        };
    }

    private static AeOutputMode byFlags(boolean items, boolean fluids) {
        if (items) return fluids ? ITEMS_FLUIDS : ITEMS;
        return fluids ? FLUIDS : NONE;
    }

    /** Keep original IDs in saves and packets. Ignore the old chemical flag without enabling new outputs. */
    public static AeOutputMode byId(int id) {
        return switch (id) {
            case 0, 1 -> ITEMS;
            case 2, 3 -> NONE;
            case 4, 5 -> ITEMS_FLUIDS;
            case 6, 7 -> FLUIDS;
            default -> ITEMS;
        };
    }
}
