package com.beipuo.mekenergistics.upgrade;

import java.util.Optional;
import java.util.function.Predicate;
import org.jetbrains.annotations.Nullable;

/**
 * Which ME upgrades cannot work together. Conflicting installs are rejected before any state
 * changes; install, uninstall and migration never delete an existing upgrade.
 */
public final class MeUpgradeConflictPolicy {
    private MeUpgradeConflictPolicy() {
    }

    /**
     * Returns the already-installed upgrade that blocks installing {@code toInstall}, or empty.
     *
     * <p>The supply interface suspends patterns unless the pattern provider card is installed too.
     * Without that card it and passive crafting exclude each other: passive crafting would have
     * nothing to submit. Every other combination works.</p>
     */
    public static Optional<MeUpgradeType> conflictWith(MeUpgradeType toInstall, MeUpgradeData current) {
        return conflictWith(toInstall, current == null ? type -> false : current::isInstalled);
    }

    public static Optional<MeUpgradeType> conflictWith(MeUpgradeType toInstall,
            Predicate<MeUpgradeType> installed) {
        if (toInstall == null || installed == null) {
            return Optional.empty();
        }
        MeUpgradeType other = switch (toInstall) {
            case OUTPUT_INTERFACE -> MeUpgradeType.PASSIVE_CRAFTING;
            case PASSIVE_CRAFTING -> MeUpgradeType.OUTPUT_INTERFACE;
            case PATTERN_PROVIDER -> null;
        };
        return other != null && installed.test(other) && !installed.test(MeUpgradeType.PATTERN_PROVIDER)
                ? Optional.of(other) : Optional.empty();
    }

    /**
     * True when Mekanism's native {@code addUpgrades} must return 0 so the item is not consumed.
     */
    public static boolean blocksNativeInstall(MeUpgradeType toInstall, MeUpgradeStateOwner owner) {
        if (toInstall == null || owner == null || owner.getMeUpgradeContainer() == null) {
            return false;
        }
        return conflictWith(toInstall, owner.getMeUpgradeContainer()::isInstalled).isPresent();
    }

    /** True when {@code toInstall} may coexist with every installed upgrade. */
    public static boolean allows(MeUpgradeType toInstall, MeUpgradeData current) {
        return conflictWith(toInstall, current).isEmpty();
    }

    /** Result of an install attempt; failures never modify state or consume items. */
    public record Result(boolean successful, @Nullable MeUpgradeType conflicting, Reason reason) {
        public static Result ok() {
            return new Result(true, null, Reason.NONE);
        }

        public static Result conflict(MeUpgradeType conflicting) {
            return new Result(false, conflicting, Reason.CONFLICT);
        }

        public static Result unsupported() {
            return new Result(false, null, Reason.UNSUPPORTED);
        }

        public static Result missingPrerequisite() {
            return new Result(false, null, Reason.MISSING_PREREQUISITE);
        }

        public static Result limitReached() {
            return new Result(false, null, Reason.LIMIT_REACHED);
        }

        public static Result blocked() {
            return new Result(false, null, Reason.BLOCKED);
        }
    }

    public enum Reason {
        NONE,
        CONFLICT,
        UNSUPPORTED,
        MISSING_PREREQUISITE,
        LIMIT_REACHED,
        BLOCKED
    }
}


