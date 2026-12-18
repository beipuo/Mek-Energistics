package com.beipuo.mekenergistics.blockentity.api;

/**
 * Implemented by tiles whose pattern inputs and outputs swap at runtime, such as a rotary
 * condensentrator. The cached I/O structure is rebuilt whenever the reported value changes, so
 * every way of switching is covered: GUI, configuration card, computer or NBT.
 */
public interface MePatternIoVariant {
    /** A value identifying the current layout, or {@code null} when the layout never changes. */
    Object getPatternIoVariant();
}
