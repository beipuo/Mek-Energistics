package com.beipuo.mekenergistics.upgrade;

import com.beipuo.mekenergistics.blockentity.api.MeAeMachine;

/**
 * A machine that holds ME upgrade state through a single {@link MeUpgradeContainer}. Install,
 * uninstall, migration and runtime activation all read and write this container; no other
 * subsystem may keep its own copy of ME upgrade state.
 */
public interface MeUpgradeStateOwner {
    MeUpgradeContainer getMeUpgradeContainer();

    /** Defaults to the container-derived mode. */
    default MeMachineMode getMeMachineMode() {
        MeUpgradeContainer container = getMeUpgradeContainer();
        return container == null ? MeMachineMode.NONE : container.mode();
    }

    /** Whether this machine supports installing the given ME upgrade. Defaults to true for all
     * machines that expose a container. */
    default boolean supportsUpgrade(MeUpgradeType type) {
        return true;
    }

    /** True when the machine has no pattern inventory contents that would be orphaned by
     * uninstalling the pattern provider upgrade. */
    default boolean isPatternInventoryEmpty() {
        return true;
    }

    /** True when removing the interface upgrade cannot orphan stocked ME items. */
    default boolean isInterfaceInventoryEmpty() {
        return !(this instanceof MeAeMachine machine)
                || machine.getRecipeAeSupport().canRemoveInterfaceUpgrade();
    }

    /** Called after any container mutation that changed the effective machine mode. */
    default void onMeUpgradeStateChanged() {
    }
}

