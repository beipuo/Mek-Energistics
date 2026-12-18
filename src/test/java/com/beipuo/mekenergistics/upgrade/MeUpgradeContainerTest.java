package com.beipuo.mekenergistics.upgrade;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class MeUpgradeContainerTest {
    private static final class TestOwner implements MeUpgradeStateOwner {
        private final MeUpgradeContainer container;
        private final AtomicInteger changes = new AtomicInteger();
        private boolean nativePatternProvider;

        TestOwner() {
            this.container = new MeUpgradeContainer(this, this.changes::incrementAndGet);
        }

        @Override
        public MeUpgradeContainer getMeUpgradeContainer() {
            return this.container;
        }

        @Override
        public boolean supportsNativePatternProvider() {
            return this.nativePatternProvider;
        }
    }

    @Test
    void installsPatternProviderAndPassiveCraftingTogether() {
        TestOwner owner = new TestOwner();
        assertTrue(owner.container.install(MeUpgradeType.PATTERN_PROVIDER).successful());
        assertTrue(owner.container.install(MeUpgradeType.PASSIVE_CRAFTING).successful());
        assertTrue(owner.container.isInstalled(MeUpgradeType.PATTERN_PROVIDER));
        assertTrue(owner.container.isInstalled(MeUpgradeType.PASSIVE_CRAFTING));
    }

    @Test
    void passiveCraftingRequiresPatternProviderOnOrdinaryMachines() {
        TestOwner owner = new TestOwner();
        MeUpgradeConflictPolicy.Result result = owner.container.install(MeUpgradeType.PASSIVE_CRAFTING);
        assertFalse(result.successful());
        assertEquals(MeUpgradeConflictPolicy.Reason.MISSING_PREREQUISITE, result.reason());
        assertFalse(owner.container.isInstalled(MeUpgradeType.PASSIVE_CRAFTING));
    }

    @Test
    void nativePatternMachinesInstallPassiveCraftingDirectly() {
        TestOwner owner = new TestOwner();
        owner.nativePatternProvider = true;
        assertTrue(owner.container.install(MeUpgradeType.PASSIVE_CRAFTING).successful());
    }

    @Test
    void everyCardFitsBesideThePatternProvider() {
        TestOwner owner = new TestOwner();
        assertTrue(owner.container.install(MeUpgradeType.OUTPUT_INTERFACE).successful());
        assertTrue(owner.container.install(MeUpgradeType.PATTERN_PROVIDER).successful());
        assertTrue(owner.container.install(MeUpgradeType.PASSIVE_CRAFTING).successful());
        assertEquals(MeMachineMode.COMBINED, owner.container.mode());
    }

    @Test
    void conflictsDoNotChangeStateOrConsumeAnything() {
        TestOwner owner = new TestOwner();
        owner.nativePatternProvider = true;
        owner.container.install(MeUpgradeType.PASSIVE_CRAFTING);
        int changesBefore = owner.changes.get();
        MeUpgradeConflictPolicy.Result result = owner.container.install(MeUpgradeType.OUTPUT_INTERFACE);
        assertFalse(result.successful());
        assertEquals(MeUpgradeConflictPolicy.Reason.CONFLICT, result.reason());
        assertEquals(MeUpgradeType.PASSIVE_CRAFTING, result.conflicting());
        assertEquals(changesBefore, owner.changes.get());
        assertTrue(owner.container.isInstalled(MeUpgradeType.PASSIVE_CRAFTING));
        assertFalse(owner.container.isInstalled(MeUpgradeType.OUTPUT_INTERFACE));
    }

    @Test
    void passiveCraftingStacksUpToItsLimit() {
        TestOwner owner = new TestOwner();
        owner.container.install(MeUpgradeType.PATTERN_PROVIDER);
        assertTrue(owner.container.install(MeUpgradeType.PASSIVE_CRAFTING, 4).successful());
        assertEquals(MeUpgradeConflictPolicy.Reason.LIMIT_REACHED,
                owner.container.install(MeUpgradeType.PASSIVE_CRAFTING).reason());
        assertTrue(owner.container.uninstall(MeUpgradeType.PASSIVE_CRAFTING));
        assertEquals(3, owner.container.count(MeUpgradeType.PASSIVE_CRAFTING));
    }

    @Test
    void limitIsEnforced() {
        TestOwner owner = new TestOwner();
        assertTrue(owner.container.install(MeUpgradeType.PATTERN_PROVIDER).successful());
        MeUpgradeConflictPolicy.Result result = owner.container.install(MeUpgradeType.PATTERN_PROVIDER, 1);
        assertFalse(result.successful());
        assertEquals(MeUpgradeConflictPolicy.Reason.LIMIT_REACHED, result.reason());
    }

    @Test
    void patternProviderUninstallRequiresEmptyPatternsAndNoPassiveCrafting() {
        TestOwner owner = new TestOwner();
        owner.container.install(MeUpgradeType.PATTERN_PROVIDER);
        owner.container.install(MeUpgradeType.PASSIVE_CRAFTING);
        assertFalse(owner.container.uninstall(MeUpgradeType.PATTERN_PROVIDER));

        owner.container.uninstall(MeUpgradeType.PASSIVE_CRAFTING);
        assertTrue(owner.container.uninstall(MeUpgradeType.PATTERN_PROVIDER));
        assertFalse(owner.container.isInstalled(MeUpgradeType.PATTERN_PROVIDER));
    }

    @Test
    void modeDerivesFromInstalledUpgrades() {
        TestOwner owner = new TestOwner();
        assertEquals(MeMachineMode.NONE, owner.container.mode());
        assertTrue(owner.container.install(MeUpgradeType.PATTERN_PROVIDER).successful());
        assertEquals(MeMachineMode.PATTERN_PROVIDER, owner.container.mode());
        assertTrue(owner.container.install(MeUpgradeType.PASSIVE_CRAFTING).successful());
        assertEquals(MeMachineMode.PATTERN_PROVIDER, owner.container.mode());
    }

    @Test
    void interfaceAloneSuspendsPatternsAndThePatternProviderBringsThemBack() {
        TestOwner owner = new TestOwner();
        owner.container.install(MeUpgradeType.OUTPUT_INTERFACE);
        assertEquals(MeMachineMode.OUTPUT_INTERFACE, owner.container.mode());
        assertTrue(owner.container.mode().isInterfaceOnly());
        owner.container.install(MeUpgradeType.PATTERN_PROVIDER);
        assertTrue(owner.container.mode().isPatternProvider() && owner.container.mode().isOutputInterface());
        assertFalse(owner.container.mode().isInterfaceOnly());
        owner.container.uninstall(MeUpgradeType.OUTPUT_INTERFACE);
        assertEquals(MeMachineMode.PATTERN_PROVIDER, owner.container.mode());
    }

    @Test
    void setDataNotifiesOwnerAndChangeListener() {
        TestOwner owner = new TestOwner();
        owner.container.setData(MeUpgradeData.EMPTY.with(MeUpgradeType.OUTPUT_INTERFACE, 1));
        assertTrue(owner.container.isInstalled(MeUpgradeType.OUTPUT_INTERFACE));
        assertTrue(owner.changes.get() > 0);
    }
}



