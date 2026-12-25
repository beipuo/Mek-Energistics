package com.beipuo.mekenergistics.upgrade;

import java.util.Objects;
import mekanism.api.upgrade.Upgrade;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.component.TileComponentUpgrade;
import net.minecraft.core.Holder;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Single source of truth for one machine's ME upgrade state. Handles queries, install, uninstall,
 * count limits, prerequisites, conflicts and change notifications.
 *
 * <p>All mutations go through this container; the owning machine reacts through
 * {@link MeUpgradeStateOwner#onMeUpgradeStateChanged()}.</p>
 */
public final class MeUpgradeContainer {
    private MeUpgradeData data;
    private final MeUpgradeStateOwner owner;
    private final Runnable changeNotifier;
    private final @Nullable TileEntityMekanism tile;

    public MeUpgradeContainer(@NotNull MeUpgradeStateOwner owner, @NotNull Runnable changeNotifier) {
        this(owner, changeNotifier, null);
    }

    public MeUpgradeContainer(@NotNull MeUpgradeStateOwner owner, @NotNull Runnable changeNotifier,
            @Nullable TileEntityMekanism tile) {
        this.owner = Objects.requireNonNull(owner, "owner");
        this.changeNotifier = Objects.requireNonNull(changeNotifier, "changeNotifier");
        this.tile = tile;
        this.data = MeUpgradeData.EMPTY;
    }

    public MeUpgradeData data() {
        return this.data;
    }

    public int count(MeUpgradeType type) {
        TileComponentUpgrade component = nativeComponent();
        if (component != null) {
            Holder<Upgrade> upgrade = nativeUpgrade(type);
            return upgrade == null ? 0 : component.getUpgrades(upgrade);
        }
        return this.data.count(type);
    }

    public boolean isInstalled(MeUpgradeType type) {
        return count(type) > 0;
    }

    public boolean isEmpty() {
        for (MeUpgradeType type : MeUpgradeType.values()) {
            if (isInstalled(type)) {
                return false;
            }
        }
        return this.data.preserved().isEmpty();
    }

    /** Derives the machine running mode from the installed upgrades. */
    public MeMachineMode mode() {
        return MeMachineMode.of(isInstalled(MeUpgradeType.PATTERN_PROVIDER),
                isInstalled(MeUpgradeType.OUTPUT_INTERFACE));
    }

    /** Installs one unit of {@code type} after validating support, prerequisites, limits and
     * conflicts. Never partially modifies state. */
    public MeUpgradeConflictPolicy.Result install(MeUpgradeType type) {
        return install(type, 1);
    }

    public MeUpgradeConflictPolicy.Result install(MeUpgradeType type, int amount) {
        if (type == null || amount <= 0) {
            return MeUpgradeConflictPolicy.Result.blocked();
        }
        MeUpgradeConflictPolicy.Result precheck = canInstall(type, amount);
        if (!precheck.successful()) {
            return precheck;
        }
        TileComponentUpgrade component = nativeComponent();
        if (component != null) {
            Holder<Upgrade> upgrade = nativeUpgrade(type);
            if (upgrade == null || tile.getLevel() == null || !component.supports(upgrade)
                    || amount > upgrade.value().max() - component.getUpgrades(upgrade)) {
                return MeUpgradeConflictPolicy.Result.blocked();
            }
            int added = component.addUpgrades(tile.getLevel().registryAccess(), upgrade, amount);
            return added == amount ? MeUpgradeConflictPolicy.Result.ok()
                    : MeUpgradeConflictPolicy.Result.blocked();
        }
        this.data = this.data.with(type, this.data.count(type) + amount);
        notifyChanged();
        return MeUpgradeConflictPolicy.Result.ok();
    }

    /** Validates an install without modifying state. */
    public MeUpgradeConflictPolicy.Result canInstall(MeUpgradeType type, int amount) {
        if (type == null || amount <= 0) {
            return MeUpgradeConflictPolicy.Result.blocked();
        }
        if (!this.owner.supportsUpgrade(type)) {
            return MeUpgradeConflictPolicy.Result.unsupported();
        }
        if (amount > type.getMaxCount() - count(type)) {
            return MeUpgradeConflictPolicy.Result.limitReached();
        }
        MeUpgradeType conflict = MeUpgradeConflictPolicy.conflictWith(type, this::isInstalled).orElse(null);
        if (conflict != null) {
            return MeUpgradeConflictPolicy.Result.conflict(conflict);
        }
        if (type == MeUpgradeType.PASSIVE_CRAFTING && !isInstalled(MeUpgradeType.PATTERN_PROVIDER)) {
            return MeUpgradeConflictPolicy.Result.missingPrerequisite();
        }
        return MeUpgradeConflictPolicy.Result.ok();
    }

    /** Removes one unit of {@code type} after machine-specific uninstall guards. */
    public boolean uninstall(MeUpgradeType type) {
        return uninstall(type, 1);
    }

    /** Shared by programmatic removal and the native Mekanism upgrade window. */
    public boolean canUninstall(MeUpgradeType type) {
        if (type == null || !isInstalled(type)) return false;
        return switch (type) {
            case PATTERN_PROVIDER -> this.owner.isPatternInventoryEmpty()
                    && !isInstalled(MeUpgradeType.PASSIVE_CRAFTING);
            case OUTPUT_INTERFACE -> this.owner.isInterfaceInventoryEmpty();
            case PASSIVE_CRAFTING -> true;
        };
    }

    public boolean uninstall(MeUpgradeType type, int amount) {
        if (amount <= 0 || !canUninstall(type)) {
            return false;
        }
        TileComponentUpgrade component = nativeComponent();
        if (component != null) {
            Holder<Upgrade> upgrade = nativeUpgrade(type);
            if (upgrade == null || tile.getLevel() == null) return false;
            int before = component.getUpgrades(upgrade);
            for (int i = 0; i < Math.min(amount, before); i++) {
                component.removeUpgrade(tile.getLevel().registryAccess(), upgrade, false);
            }
            return component.getUpgrades(upgrade) < before;
        }
        this.data = this.data.with(type, this.data.count(type) - amount);
        notifyChanged();
        return true;
    }

    /** Replaces state wholesale (load, migration, reset). Normalizes via {@link MeUpgradeData}. */
    public void setData(MeUpgradeData newData) {
        MeUpgradeData next = newData == null ? MeUpgradeData.EMPTY : newData;
        if (next.equals(this.data)) {
            return;
        }
        this.data = next;
        notifyChanged();
    }

    public void markChanged() {
        notifyChanged();
    }

    public void refreshOnWorldLoad() {
        this.owner.onMeUpgradeStateChanged();
    }

    /** Moves pre-native save data into Mekanism's component once, then clears the legacy counts. */
    public void migrateToNativeComponent() {
        TileComponentUpgrade component = nativeComponent();
        if (component == null || tile.getLevel() == null || this.data.counts().isEmpty()) {
            return;
        }
        java.util.Map<MeUpgradeType, Integer> unmigrated = new java.util.EnumMap<>(MeUpgradeType.class);
        for (MeUpgradeType type : MeUpgradeType.values()) {
            int legacy = this.data.count(type);
            if (legacy <= 0) {
                continue;
            }
            Holder<Upgrade> upgrade = nativeUpgrade(type);
            int missing = legacy - count(type);
            if (missing > 0 && upgrade != null && component.supports(upgrade)) {
                component.addUpgrades(tile.getLevel().registryAccess(), upgrade, missing);
                missing = legacy - component.getUpgrades(upgrade);
            }
            if (missing > 0) {
                unmigrated.put(type, missing);
            }
        }
        if (!unmigrated.isEmpty()) {
            // The native component refused some legacy cards (unsupported block, conflict, full).
            // Legacy counts are not written back on save, so make the loss visible instead of
            // silent; server owners can then restore the cards by hand.
            com.beipuo.mekenergistics.MekEnergistics.LOGGER.warn(
                    "Could not migrate legacy ME upgrades {} into the native upgrade component; they were dropped",
                    unmigrated);
        }
        this.data = new MeUpgradeData(java.util.Map.of(), this.data.preserved());
        notifyChanged();
    }

    private TileComponentUpgrade nativeComponent() {
        return tile != null && tile.supportsUpgrades() ? tile.getComponent() : null;
    }

    private @Nullable Holder<Upgrade> nativeUpgrade(MeUpgradeType type) {
        var registry = tile.getUpgradeRegistry();
        return registry == null ? null : registry.get(MeMekanismUpgrades.forType(type)).orElse(null);
    }

    private void notifyChanged() {
        this.changeNotifier.run();
        this.owner.onMeUpgradeStateChanged();
    }
}




