package com.beipuo.mekenergistics.upgrade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
import org.junit.jupiter.api.Test;

class MeUpgradeConflictPolicyTest {
    @Test
    void onlyInterfaceAndPassiveCraftingNeedThePatternProviderBetweenThem() {
        for (MeUpgradeType first : MeUpgradeType.values()) {
            for (MeUpgradeType second : MeUpgradeType.values()) {
                boolean passiveBesideInterface = first != second && first != MeUpgradeType.PATTERN_PROVIDER
                        && second != MeUpgradeType.PATTERN_PROVIDER;
                MeUpgradeData installed = MeUpgradeData.EMPTY.with(first, 1);
                assertEquals(passiveBesideInterface ? Optional.of(first) : Optional.empty(),
                        MeUpgradeConflictPolicy.conflictWith(second, installed), second + " beside " + first);
                assertTrue(MeUpgradeConflictPolicy.allows(second, installed.with(MeUpgradeType.PATTERN_PROVIDER, 1)));
            }
        }
    }

    @Test
    void blocksNativeInstallReadsTheOwnersContainer() {
        TestOwner owner = new TestOwner();
        assertFalse(MeUpgradeConflictPolicy.blocksNativeInstall(MeUpgradeType.OUTPUT_INTERFACE, owner));

        assertTrue(owner.container.install(MeUpgradeType.OUTPUT_INTERFACE).successful());
        assertTrue(MeUpgradeConflictPolicy.blocksNativeInstall(MeUpgradeType.PASSIVE_CRAFTING, owner));
        assertFalse(MeUpgradeConflictPolicy.blocksNativeInstall(MeUpgradeType.PATTERN_PROVIDER, owner));
        assertTrue(owner.container.install(MeUpgradeType.PATTERN_PROVIDER).successful());
        assertFalse(MeUpgradeConflictPolicy.blocksNativeInstall(MeUpgradeType.PASSIVE_CRAFTING, owner));
        assertFalse(MeUpgradeConflictPolicy.blocksNativeInstall(null, owner));
        assertFalse(MeUpgradeConflictPolicy.blocksNativeInstall(MeUpgradeType.PATTERN_PROVIDER, null));
    }

    private static final class TestOwner implements MeUpgradeStateOwner {
        private final MeUpgradeContainer container = new MeUpgradeContainer(this, () -> {
        });

        @Override
        public MeUpgradeContainer getMeUpgradeContainer() {
            return this.container;
        }
    }
}
