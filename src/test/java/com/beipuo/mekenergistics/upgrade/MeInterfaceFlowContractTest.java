package com.beipuo.mekenergistics.upgrade;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class MeInterfaceFlowContractTest {
    private static final Path SUPPORT = Path.of(
            "src/main/java/com/beipuo/mekenergistics/blockentity/support/AbstractMeAeSupport.java");
    private static final Path STOCK = Path.of(
            "src/main/java/com/beipuo/mekenergistics/blockentity/support/MeInterfaceStock.java");
    private static final Path SYNC = Path.of(
            "src/main/java/com/beipuo/mekenergistics/network/packet/InterfaceConfigSyncPacket.java");
    private static final Path REQUEST = Path.of(
            "src/main/java/com/beipuo/mekenergistics/network/packet/RequestInterfaceConfigPacket.java");
    private static final Path NETWORK = Path.of(
            "src/main/java/com/beipuo/mekenergistics/network/ModNetwork.java");
    private static final Path FACTORY_MACHINE = Path.of(
            "src/main/java/com/beipuo/mekenergistics/blockentity/api/MeFactoryAeMachine.java");

    @Test
    void interfaceInventoryIsPersistedAndProcessedBeforeRestocking() throws IOException {
        String stock = Files.readString(STOCK);

        assertTrue(stock.contains("private final MeInterfaceInventory inventory;"));
        assertTrue(stock.contains("this.inventory.save(tag, registries);"));
        assertTrue(stock.contains("this.inventory.load(tag, registries);"));
        assertTrue(stock.contains("layout.supply(key, extracted, configured.amount(), beside, Action.EXECUTE)"));
        assertTrue(stock.contains("layout.supply(key, stocked.amount(), configured.amount(), beside, Action.SIMULATE)"));
        int flush = stock.indexOf("flushRecovery(network)");
        int move = stock.indexOf("moveToMachine(slot, network, layout, supplying, beside)");
        int restock = stock.indexOf("restock(slot, grid, network, supplying)");
        assertTrue(flush >= 0 && flush < move && move < restock, "flush, then feed the machine, then restock");
    }

    @Test
    void changedOrClearedColumnsReturnOldStockToTheNetwork() throws IOException {
        String stock = Files.readString(STOCK);

        assertTrue(stock.contains("configured == null || !configured.what().equals(key)"));
        assertTrue(stock.contains("stocked != null && !stocked.what().equals(key)"));
        assertTrue(stock.contains("returnToNetwork(stocked.what(), removed, network);"));
    }

    @Test
    void serverSynchronizesBothConfigurationAndReadOnlyInventoryRows() throws IOException {
        String sync = Files.readString(SYNC);
        String request = Files.readString(REQUEST);
        String network = Files.readString(NETWORK);

        assertTrue(sync.contains("List<GenericStack> config, List<GenericStack> inventory"));
        assertTrue(request.contains("support.getInterfaceConfig().toList(), support.getInterfaceInventory().toList()"));
        assertTrue(network.contains("registrar.playToClient(InterfaceConfigSyncPacket.TYPE"));
    }

    @Test
    void factoriesSynchronizeTheMachineMode() throws IOException {
        String machine = Files.readString(FACTORY_MACHINE);

        assertTrue(machine.contains("getAeSupport()::machineModeId"));
        assertTrue(machine.contains("getAeSupport()::setClientMachineMode"));
    }

    @Test
    void onlyTheAeTickRunsInterfaceIo() throws IOException {
        String support = Files.readString(SUPPORT);
        String machineTick = body(support, "boolean processPatternModeTick(");
        String aeTick = body(support, "boolean processOutputTick(");

        assertTrue(machineTick.contains("isInterfaceMode()"));
        assertFalse(machineTick.contains("processInterfaceMode"));
        assertTrue(aeTick.contains("changed = processInterfaceMode();"));
        for (String family : new String[] {"MeRecipeMachineAeSupport", "MeFactoryAeSupport"}) {
            String source = Files.readString(SUPPORT.resolveSibling(family + ".java"));
            assertTrue(source.contains("return processPatternModeTick("), family);
            assertTrue(source.contains("return processOutputTick("), family);
        }
    }

    private static String body(String source, String signature) {
        int start = source.indexOf(signature);
        assertTrue(start >= 0, signature);
        return source.substring(start, source.indexOf("\n    }\n", start));
    }

    @Test
    void configAndInventoryAllowOverstackedItemAmounts() throws IOException {
        String config = Files.readString(Path.of(
                "src/main/java/com/beipuo/mekenergistics/upgrade/MeInterfaceConfig.java"));
        String inventory = Files.readString(Path.of(
                "src/main/java/com/beipuo/mekenergistics/upgrade/MeInterfaceInventory.java"));
        assertTrue(config.contains(".allowOverstacking(true)"));
        assertTrue(inventory.contains(".allowOverstacking(true)"));
        assertFalse(config.contains("useRegisteredCapacities()"));
        assertFalse(inventory.contains("useRegisteredCapacities()"));
    }

    @Test
    void partialRecoveryFlushesPersistTheReducedBuffer() throws IOException {
        String flush = body(Files.readString(STOCK), "private boolean flushRecovery(");

        assertTrue(flush.contains("entry.amount() - inserted"));
        assertTrue(flush.contains("this.onChange.run();"));
    }

    @Test
    void installerUpgradePreservesMeRuntimeState() throws IOException {
        String installer = Files.readString(Path.of(
                "src/main/java/com/beipuo/mekenergistics/item/MeInstallerUpgradeHandler.java"));
        String tierInstaller = Files.readString(Path.of(
                "src/main/java/com/beipuo/mekenergistics/item/MeTierInstallerItem.java"));
        assertTrue(installer.contains("MePatternSlotTransfer.saveMeState"));
        assertTrue(installer.contains("MePatternSlotTransfer.loadMeState"));
        // The tier installer replaces machines through the shared handler checked above.
        assertTrue(tierInstaller.contains("MeInstallerUpgradeHandler.upgrade("));
    }
}
