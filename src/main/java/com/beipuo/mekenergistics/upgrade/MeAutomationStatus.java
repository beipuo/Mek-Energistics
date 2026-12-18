package com.beipuo.mekenergistics.upgrade;

import appeng.api.stacks.AEKey;
import appeng.api.stacks.AmountFormat;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

/** What an ME upgrade is doing or waiting for, as shown in its window and in Jade. */
public record MeAutomationStatus(Kind kind, @Nullable AEKey key, long amount) {
    /** For the passive crafting kinds a later constant outranks an earlier one within one run. */
    public enum Kind {
        OFFLINE(ChatFormatting.DARK_RED),
        REDSTONE(ChatFormatting.DARK_GRAY),
        NO_PATTERNS(ChatFormatting.DARK_GRAY),
        STOCKED(ChatFormatting.DARK_GREEN),
        RESERVED(ChatFormatting.DARK_AQUA),
        MISSING(ChatFormatting.DARK_RED),
        NO_POWER(ChatFormatting.DARK_RED),
        MACHINE_FULL(ChatFormatting.DARK_AQUA),
        WORKING(ChatFormatting.DARK_GREEN),
        OUTPUT_BLOCKED(ChatFormatting.DARK_RED),
        NOT_CONFIGURED(ChatFormatting.DARK_GRAY),
        SUPPLIED(ChatFormatting.DARK_GREEN),
        ORDERING(ChatFormatting.DARK_AQUA),
        NO_PATTERN_FOR(ChatFormatting.DARK_RED),
        ORDER_FAILED(ChatFormatting.DARK_RED);

        private final ChatFormatting color;

        Kind(ChatFormatting color) {
            this.color = color;
        }

        /** Whether the player has to do something about it. */
        public boolean isProblem() {
            return this.color == ChatFormatting.DARK_RED;
        }
    }

    public static MeAutomationStatus of(Kind kind) {
        return new MeAutomationStatus(kind, null, 0);
    }

    public static MeAutomationStatus of(Kind kind, AEKey key, long amount) {
        return new MeAutomationStatus(kind, key, amount);
    }

    public Component text() {
        String id = "status.mekenergistics." + this.kind.name().toLowerCase(Locale.ROOT);
        return (this.key == null ? Component.translatable(id)
                : Component.translatable(id, this.key.getDisplayName(), this.key.formatAmount(this.amount, AmountFormat.FULL)))
                .withStyle(this.kind.color);
    }
}
