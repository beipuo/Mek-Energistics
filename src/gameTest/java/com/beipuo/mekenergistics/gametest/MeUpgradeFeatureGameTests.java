package com.beipuo.mekenergistics.gametest;

import appeng.api.config.Actionable;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.networking.crafting.ICraftingRequester;
import appeng.api.networking.security.IActionHost;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.blockentity.storage.MEChestBlockEntity;
import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import com.beipuo.mekenergistics.MekEnergistics;
import com.beipuo.mekenergistics.blockentity.api.AeOutputMode;
import com.beipuo.mekenergistics.blockentity.api.MeAeMachine;
import com.beipuo.mekenergistics.blockentity.support.AbstractMeAeSupport;
import com.beipuo.mekenergistics.upgrade.MeAutomationStatus;
import com.beipuo.mekenergistics.upgrade.MeMekanismUpgrades;
import com.beipuo.mekenergistics.upgrade.MePassiveCraftingSettings;
import com.beipuo.mekenergistics.upgrade.MePassiveOrder;
import com.beipuo.mekenergistics.upgrade.MeUpgradeStateOwner;
import com.beipuo.mekenergistics.upgrade.MeUpgradeType;
import java.util.List;
import me.ramidzkh.mekae2.ae2.MekanismKey;
import mekanism.api.Upgrade;
import mekanism.common.inventory.slot.InputInventorySlot;
import mekanism.common.registries.MekanismChemicals;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.interfaces.IRedstoneControl.RedstoneControl;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Stock targets, redstone control, fluid and chemical supply, and memory cards. */
@GameTestHolder(MekEnergistics.MODID)
@PrefixGameTestTemplate(false)
public final class MeUpgradeFeatureGameTests {
    private static final BlockPos MACHINE = new BlockPos(1, 1, 1);
    private static final BlockPos SECOND = new BlockPos(1, 2, 1);

    private MeUpgradeFeatureGameTests() {
    }

    @GameTest(template = "empty_3x3x3", timeoutTicks = 100)
    public static void interfaceSuppliesChemicals(GameTestHelper helper) {
        AEKey redstone = MekanismKey.of(MekanismChemicals.REDSTONE.asStack(1));
        setup(helper, "mekanism:metallurgic_infuser", item("appmek:chemical_storage_cell_1k"));
        helper.startSequence().thenExecuteAfter(1, () -> install(helper, MACHINE, MeUpgradeType.OUTPUT_INTERFACE))
                .thenExecuteAfter(30, () -> {
                    seed(helper, redstone, 10_000);
                    support(helper, MACHINE).getInterfaceConfig().setStack(0, new GenericStack(redstone, 2_000));
                })
                .thenExecuteAfter(40, () -> {
                    long tank = tile(helper, MACHINE).getChemicalTanks(null).getFirst().getStored();
                    long stock = stock(helper);
                    helper.assertTrue(tank > 0, "the chemical tank was not fed");
                    helper.assertTrue(stock == 2_000, "stock is " + stock);
                    helper.assertTrue(tank + stock + network(helper, redstone) == 10_000, "chemical was lost or made");
                    support(helper, MACHINE).getInterfaceConfig().setStack(0, null);
                })
                .thenExecuteAfter(20, () -> helper.assertTrue(stock(helper) == 0
                        && support(helper, MACHINE).canRemoveInterfaceUpgrade(), "stock did not return")).thenSucceed();
    }

    @GameTest(template = "empty_3x3x3", timeoutTicks = 100)
    public static void interfaceSuppliesFluids(GameTestHelper helper) {
        AEKey water = AEFluidKey.of(Fluids.WATER);
        setup(helper, "mekanism:electrolytic_separator", AEItems.FLUID_CELL_1K.asItem());
        helper.startSequence().thenExecuteAfter(1, () -> install(helper, MACHINE, MeUpgradeType.OUTPUT_INTERFACE))
                .thenExecuteAfter(30, () -> {
                    seed(helper, water, 50_000);
                    support(helper, MACHINE).getInterfaceConfig().setStack(3, new GenericStack(water, 1_000));
                })
                .thenExecuteAfter(40, () -> {
                    long tank = tile(helper, MACHINE).getFluidTanks(null).getFirst().getFluidAmount();
                    var stock = support(helper, MACHINE).getInterfaceInventory().getStack(3);
                    helper.assertTrue(tank > 0, "the fluid tank was not fed");
                    helper.assertTrue(stock != null && stock.amount() == 1_000, "stock is " + stock);
                    var registries = helper.getLevel().registryAccess();
                    var saved = tile(helper, MACHINE).saveWithFullMetadata(registries);
                    tile(helper, MACHINE).loadWithComponents(saved, registries);
                    helper.assertTrue(stock.equals(support(helper, MACHINE).getInterfaceInventory().getStack(3))
                            && support(helper, MACHINE).getInterfaceConfig().getStack(3) != null, "lost by saving");
                }).thenSucceed();
    }

    @GameTest(template = "empty_3x3x3", timeoutTicks = 140)
    public static void redstonePausesTheInterface(GameTestHelper helper) {
        AEKey ore = AEItemKey.of(Items.IRON_ORE);
        setup(helper, "mekanism:enrichment_chamber", AEItems.ITEM_CELL_1K.asItem());
        helper.startSequence().thenExecuteAfter(1, () -> {
                    install(helper, MACHINE, MeUpgradeType.OUTPUT_INTERFACE);
                    tile(helper, MACHINE).setControlType(RedstoneControl.HIGH);
                })
                .thenExecuteAfter(30, () -> {
                    seed(helper, ore, 100);
                    support(helper, MACHINE).getInterfaceConfig().setStack(0, new GenericStack(ore, 16));
                })
                .thenExecuteAfter(40, () -> {
                    helper.assertTrue(network(helper, ore) == 100, "supplied while switched off");
                    helper.setBlock(SECOND, Blocks.REDSTONE_BLOCK);
                })
                .thenExecuteAfter(40, () -> helper.assertTrue(stock(helper) == 16, "did not resume")).thenSucceed();
    }

    /** Each empty tank accepts hydrogen, but the second refuses it once the first holds it. */
    @GameTest(template = "empty_3x3x3", timeoutTicks = 100)
    public static void interfaceFeedsTwoInputMachinesBeyondOneTank(GameTestHelper helper) {
        AEKey hydrogen = MekanismKey.of(MekanismChemicals.HYDROGEN.asStack(1));
        setup(helper, "mekanism:chemical_infuser", item("appmek:chemical_storage_cell_1k"));
        helper.startSequence().thenExecuteAfter(1, () -> install(helper, MACHINE, MeUpgradeType.OUTPUT_INTERFACE))
                .thenExecuteAfter(30, () -> {
                    seed(helper, hydrogen, 60_000);
                    support(helper, MACHINE).getInterfaceConfig().setStack(0, new GenericStack(hydrogen, 25_000));
                })
                .thenExecuteAfter(40, () -> {
                    long held = tile(helper, MACHINE).getChemicalTanks(null).stream().mapToLong(tank -> tank.getStored()).sum();
                    helper.assertTrue(held == 10_000, "the tanks hold " + held);
                    helper.assertTrue(held + stock(helper) + network(helper, hydrogen) == 60_000, "chemical was lost or made");
                }).thenSucceed();
    }

    @GameTest(template = "empty_3x3x3", timeoutTicks = 140)
    public static void pulseModeKeepsSupplying(GameTestHelper helper) {
        AEKey ore = AEItemKey.of(Items.IRON_ORE);
        setup(helper, "mekanism:formulaic_assemblicator", AEItems.ITEM_CELL_1K.asItem());
        helper.startSequence().thenExecuteAfter(1, () -> {
                    install(helper, MACHINE, MeUpgradeType.OUTPUT_INTERFACE);
                    tile(helper, MACHINE).setControlType(RedstoneControl.PULSE);
                })
                .thenExecuteAfter(30, () -> {
                    seed(helper, ore, 100);
                    support(helper, MACHINE).getInterfaceConfig().setStack(0, new GenericStack(ore, 16));
                })
                .thenExecuteAfter(40, () -> helper.assertTrue(network(helper, ore) < 100,
                        "pulse mode stopped the interface")).thenSucceed();
    }

    /** The dust becomes a chemical at once, so the pattern's own key is gone while the work goes on. */
    @GameTest(template = "empty_3x3x3", timeoutTicks = 900)
    public static void stockTargetFollowsIngredientsThatBecomeChemicals(GameTestHelper helper) {
        AEKey copper = AEItemKey.of(Items.COPPER_INGOT);
        AEKey alloy = AEItemKey.of(item("mekanism:alloy_infused"));
        setup(helper, "mekanism:metallurgic_infuser", AEItems.ITEM_CELL_1K.asItem());
        helper.startSequence().thenExecuteAfter(1, () -> {
                    preparePassive(helper);
                    machine(helper, MACHINE).getPatternSlots().getFirst().setStack(PatternDetailsHelper.encodeProcessingPattern(
                            List.of(new GenericStack(copper, 1), new GenericStack(AEItemKey.of(Items.REDSTONE), 1)),
                            List.of(new GenericStack(alloy, 1))));
                    support(helper, MACHINE).setPassiveStockTarget(0, 5);
                })
                .thenExecuteAfter(30, () -> {
                    seed(helper, copper, 40);
                    seed(helper, AEItemKey.of(Items.REDSTONE), 40);
                })
                .thenExecuteAfter(800, () -> helper.assertTrue(network(helper, alloy) == 5 && network(helper, copper) == 35,
                        "alloy " + network(helper, alloy) + ", copper left " + network(helper, copper))).thenSucceed();
    }

    /** The slow machine is fed many times before its first output arrives; none may exceed the target. */
    @GameTest(template = "empty_3x3x3", timeoutTicks = 700)
    public static void passiveCraftingStopsAtTheStockTarget(GameTestHelper helper) {
        AEKey ore = AEItemKey.of(Items.IRON_ORE);
        AEKey dust = AEItemKey.of(item("mekanism:dust_iron"));
        setup(helper, "mekanism:enrichment_chamber", AEItems.ITEM_CELL_1K.asItem());
        helper.startSequence().thenExecuteAfter(1, () -> {
                    preparePassive(helper);
                    support(helper, MACHINE).setPassiveStockTarget(0, 8);
                    tile(helper, MACHINE).setControlType(RedstoneControl.HIGH);
                })
                .thenExecuteAfter(30, () -> seed(helper, ore, 63))
                .thenExecuteAfter(40, () -> {
                    helper.assertTrue(network(helper, ore) == 63, "passive crafting ignored the redstone setting");
                    helper.setBlock(SECOND, Blocks.REDSTONE_BLOCK);
                })
                .thenExecuteAfter(550, () -> {
                    helper.assertTrue(network(helper, dust) == 8, "stored dust: " + network(helper, dust));
                    helper.assertTrue(network(helper, ore) == 59, "stored ore: " + network(helper, ore));
                }).thenSucceed();
    }

    @GameTest(template = "empty_3x3x3", timeoutTicks = 100)
    public static void passiveCraftingUsesAPartialBatch(GameTestHelper helper) {
        AEKey ore = AEItemKey.of(Items.IRON_ORE);
        setup(helper, "mekanism:enrichment_chamber", AEItems.ITEM_CELL_1K.asItem());
        helper.startSequence().thenExecuteAfter(1, () -> {
                    preparePassive(helper);
                })
                .thenExecuteAfter(30, () -> seed(helper, ore, 10))
                .thenExecuteAfter(40, () -> helper.assertTrue(network(helper, ore) == 0,
                        "10 ore waited for a batch of 64: " + network(helper, ore))).thenSucceed();
    }

    @GameTest(template = "empty_3x3x3", timeoutTicks = 60)
    public static void memoryCardCopiesPassiveSettingsBetweenUpgradedMachines(GameTestHelper helper) {
        setup(helper, "mekanism:enrichment_chamber", AEItems.ITEM_CELL_1K.asItem());
        helper.setBlock(SECOND, block("mekanism:enrichment_chamber"));
        helper.startSequence().thenExecuteAfter(1, () -> {
            preparePassive(helper);
            install(helper, SECOND, MeUpgradeType.PATTERN_PROVIDER);
            install(helper, SECOND, MeUpgradeType.PASSIVE_CRAFTING);
            support(helper, MACHINE).setPassiveCraftingSettings(45, 7);
            support(helper, MACHINE).setPassiveStockTarget(100, 400);
            support(helper, MACHINE).setPassiveReserve(32, MePassiveOrder.LOWEST_STOCK);
            copy(helper, MACHINE, SECOND);
            MePassiveCraftingSettings copied = support(helper, SECOND).getPassiveCraftingSettings();
            helper.assertTrue(copied.intervalTicks() == 45 && copied.multiplier() == 7
                    && copied.stockLow() == 100 && copied.stockHigh() == 400
                    && copied.reserve() == 32 && copied.order() == MePassiveOrder.LOWEST_STOCK, "passive settings were not copied");
            helper.assertTrue(!machine(helper, SECOND).getPatternSlots().getFirst().isEmpty(), "pattern was not copied");
        }).thenSucceed();
    }

    @GameTest(template = "empty_3x3x3", timeoutTicks = 60)
    public static void memoryCardCopiesInterfaceConfigAndSparesOtherModes(GameTestHelper helper) {
        setup(helper, "mekanism:enrichment_chamber", AEItems.ITEM_CELL_1K.asItem());
        helper.setBlock(SECOND, block("mekanism:enrichment_chamber"));
        helper.startSequence().thenExecuteAfter(1, () -> {
            install(helper, MACHINE, MeUpgradeType.OUTPUT_INTERFACE);
            install(helper, SECOND, MeUpgradeType.OUTPUT_INTERFACE);
            GenericStack water = new GenericStack(AEFluidKey.of(Fluids.WATER), 3_000);
            support(helper, MACHINE).getInterfaceConfig().setStack(5, water);
            support(helper, SECOND).getInterfaceConfig().setStack(0, new GenericStack(AEItemKey.of(Items.DIRT), 1));
            support(helper, MACHINE).setInterfaceAutoCrafting(true);
            copy(helper, MACHINE, SECOND);
            helper.assertTrue(support(helper, SECOND).isInterfaceAutoCrafting(), "auto-crafting was not copied");
            helper.assertTrue(water.equals(support(helper, SECOND).getInterfaceConfig().getStack(5)), "not copied");
            helper.assertTrue(support(helper, SECOND).getInterfaceConfig().getStack(0) == null, "old config stayed");

            helper.setBlock(SECOND, Blocks.AIR);
            helper.setBlock(SECOND, block("mekanism:enrichment_chamber"));
            install(helper, SECOND, MeUpgradeType.PATTERN_PROVIDER);
            machine(helper, SECOND).getPatternSlots().getFirst().setStack(pattern());
            copy(helper, MACHINE, SECOND);
            helper.assertTrue(!machine(helper, SECOND).getPatternSlots().getFirst().isEmpty(),
                    "a card from an interface wiped the patterns");
            helper.assertTrue(machine(helper, SECOND).isVisibleInTerminal(), "a card from an interface hid the machine");
        }).thenSucceed();
    }

    /** Ore to dust in one machine, dust to ingots in the next, with nothing but orders between them. */
    @GameTest(template = "empty_3x3x3", timeoutTicks = 1_000)
    public static void interfaceOrdersWhatTheNetworkLacks(GameTestHelper helper) {
        AEKey ore = AEItemKey.of(Items.IRON_ORE);
        AEKey ingot = AEItemKey.of(Items.IRON_INGOT);
        productionLine(helper, 8);
        helper.startSequence()
                .thenExecuteAfter(60, () -> {
                    assertStatus(helper, MeAutomationStatus.Kind.MISSING);
                    support(helper, MACHINE).setInterfaceAutoCrafting(true);
                })
                .thenExecuteAfter(30, () -> {
                    assertStatus(helper, MeAutomationStatus.Kind.ORDER_FAILED);
                    seed(helper, ore, 10);
                })
                .thenWaitUntil(() -> helper.assertTrue(network(helper, ingot) == 20 && network(helper, ore) == 0,
                        "ingots " + network(helper, ingot) + ", ore " + network(helper, ore)))
                .thenExecuteAfter(20, () -> helper.assertTrue(!cpuBusy(helper) && jobs(helper) == 0, "an order is left over"))
                .thenSucceed();
    }

    @GameTest(template = "empty_3x3x3", timeoutTicks = 200)
    public static void interfaceCancelsItsOrders(GameTestHelper helper) {
        AEKey dust = AEItemKey.of(item("mekanism:dust_iron"));
        productionLine(helper, 0);
        helper.startSequence()
                .thenExecuteAfter(60, () -> {
                    seed(helper, AEItemKey.of(Items.IRON_ORE), 10);
                    support(helper, MACHINE).setInterfaceAutoCrafting(true);
                })
                .thenExecuteAfter(30, () -> {
                    assertStatus(helper, MeAutomationStatus.Kind.ORDERING);
                    helper.assertTrue(cpuBusy(helper) && jobs(helper) == 1, "nothing was ordered");
                    support(helper, MACHINE).setInterfaceAutoCrafting(false);
                })
                .thenExecuteAfter(5, () -> {
                    helper.assertTrue(!cpuBusy(helper) && jobs(helper) == 0, "switching off did not cancel the order");
                    support(helper, MACHINE).setInterfaceAutoCrafting(true);
                })
                .thenExecuteAfter(30, () -> {
                    helper.assertTrue(cpuBusy(helper) && jobs(helper) == 1, "nothing was ordered again");
                    support(helper, MACHINE).getInterfaceConfig().setStack(0, new GenericStack(dust, 8));
                })
                .thenExecuteAfter(10, () -> {
                    helper.assertTrue(jobs(helper) == 1, "a new amount must keep the order");
                    support(helper, MACHINE).getInterfaceConfig().setStack(0, null);
                })
                .thenExecuteAfter(25, () -> helper.assertTrue(!cpuBusy(helper) && jobs(helper) == 0,
                        "clearing the slot did not cancel the order")).thenSucceed();
    }

    @GameTest(template = "empty_3x3x3", timeoutTicks = 700)
    public static void interfaceOrderSurvivesReloading(GameTestHelper helper) {
        productionLine(helper, 0);
        helper.startSequence()
                .thenExecuteAfter(60, () -> {
                    seed(helper, AEItemKey.of(Items.IRON_ORE), 2);
                    support(helper, MACHINE).setInterfaceAutoCrafting(true);
                })
                .thenExecuteAfter(30, () -> {
                    helper.assertTrue(jobs(helper) == 1, "nothing was ordered");
                    var registries = helper.getLevel().registryAccess();
                    var saved = tile(helper, MACHINE).saveWithFullMetadata(registries);
                    BlockPos pos = helper.absolutePos(MACHINE);
                    var state = helper.getLevel().getBlockState(pos);
                    helper.getLevel().removeBlockEntity(pos);
                    var reloaded = net.minecraft.world.level.block.entity.BlockEntity.loadStatic(pos, state, saved, registries);
                    helper.getLevel().setBlockEntity(reloaded);
                })
                .thenExecuteAfter(45, () -> helper.assertTrue(jobs(helper) == 1 && cpuBusy(helper), "the order was lost"))
                .thenWaitUntil(() -> helper.assertTrue(machine(helper, MACHINE).getGrid() != null
                        && network(helper, AEItemKey.of(Items.IRON_INGOT)) == 4
                        && jobs(helper) == 0, "the order did not finish"))
                .thenSucceed();
    }

    @GameTest(template = "empty_3x3x3", timeoutTicks = 100)
    public static void passiveCraftingKeepsTheReserve(GameTestHelper helper) {
        AEKey ore = AEItemKey.of(Items.IRON_ORE);
        setup(helper, "mekanism:enrichment_chamber", AEItems.ITEM_CELL_1K.asItem());
        helper.startSequence().thenExecuteAfter(1, () -> {
                    preparePassive(helper);
                    support(helper, MACHINE).setPassiveReserve(12, MePassiveOrder.ROUND_ROBIN);
                })
                .thenExecuteAfter(30, () -> {
                    assertStatus(helper, MeAutomationStatus.Kind.MISSING);
                    seed(helper, ore, 30);
                })
                .thenExecuteAfter(40, () -> {
                    helper.assertTrue(network(helper, ore) == 12, "ore left: " + network(helper, ore));
                    assertStatus(helper, MeAutomationStatus.Kind.RESERVED);
                }).thenSucceed();
    }

    @GameTest(template = "empty_3x3x3", timeoutTicks = 100)
    public static void passiveCraftingFollowsTheOrder(GameTestHelper helper) {
        AEKey iron = AEItemKey.of(Items.IRON_ORE);
        AEKey gold = AEItemKey.of(Items.GOLD_ORE);
        setup(helper, "mekanism:enrichment_chamber", AEItems.ITEM_CELL_1K.asItem());
        helper.startSequence().thenExecuteAfter(1, () -> {
                    preparePassive(helper);
                    machine(helper, MACHINE).getPatternSlots().get(1).setStack(PatternDetailsHelper.encodeProcessingPattern(
                            List.of(new GenericStack(gold, 1)),
                            List.of(new GenericStack(AEItemKey.of(item("mekanism:dust_gold")), 2))));
                    support(helper, MACHINE).setPassiveCraftingSettings(1, 1);
                    support(helper, MACHINE).setPassiveReserve(0, MePassiveOrder.LOWEST_STOCK);
                })
                .thenExecuteAfter(30, () -> {
                    seed(helper, AEItemKey.of(item("mekanism:dust_iron")), 64);
                    seed(helper, iron, 100);
                    seed(helper, gold, 100);
                })
                .thenExecuteAfter(30, () -> helper.assertTrue(network(helper, iron) == 100 && network(helper, gold) < 100,
                        "iron " + network(helper, iron) + ", gold " + network(helper, gold))).thenSucceed();
    }

    @GameTest(template = "empty_3x3x3", timeoutTicks = 100)
    public static void statusTellsThatTheNetworkIsFull(GameTestHelper helper) {
        setup(helper, "mekanism:enrichment_chamber", AEItems.FLUID_CELL_1K.asItem());
        helper.startSequence().thenExecuteAfter(1, () -> preparePassive(helper))
                .thenExecuteAfter(30, () -> tile(helper, MACHINE).getInventorySlots(null).stream()
                        .filter(slot -> slot instanceof mekanism.common.inventory.slot.OutputInventorySlot)
                        .findFirst().orElseThrow().setStack(new ItemStack(item("mekanism:dust_iron"), 5)))
                .thenExecuteAfter(20, () -> assertStatus(helper, MeAutomationStatus.Kind.OUTPUT_BLOCKED)).thenSucceed();
    }

    /** A smelter that wants iron dust, above it an enrichment chamber with the pattern, and a CPU. */
    private static void productionLine(GameTestHelper helper, int speed) {
        setup(helper, "mekanism:energized_smelter", AEItems.ITEM_CELL_1K.asItem());
        helper.setBlock(SECOND, block("mekanism:enrichment_chamber"));
        helper.setBlock(new BlockPos(2, 1, 1), AEBlocks.CRAFTING_STORAGE_1K.block());
        // Machines with the interface upgrade do not run on network power.
        helper.onEachTick(() -> {
            if (helper.getBlockEntity(MACHINE) instanceof TileEntityMekanism smelter) {
                smelter.getEnergyContainers(null).forEach(energy -> energy.setEnergy(energy.getMaxEnergy()));
            }
        });
        helper.runAfterDelay(1, () -> {
            install(helper, MACHINE, MeUpgradeType.OUTPUT_INTERFACE);
            install(helper, SECOND, MeUpgradeType.PATTERN_PROVIDER);
            tile(helper, MACHINE).getComponent().addUpgrades(Upgrade.SPEED, 8);
            if (speed > 0) {
                tile(helper, SECOND).getComponent().addUpgrades(Upgrade.SPEED, speed);
            }
            machine(helper, SECOND).setAeOutputMode(AeOutputMode.ALL);
            machine(helper, SECOND).getPatternSlots().getFirst().setStack(pattern());
            support(helper, MACHINE).getInterfaceConfig().setStack(0,
                    new GenericStack(AEItemKey.of(item("mekanism:dust_iron")), 4));
        });
    }

    /** Patterns hold the metal only; the interface keeps the redstone, which becomes a chemical inside. */
    @GameTest(template = "empty_3x3x3", timeoutTicks = 500)
    public static void patternsLeaveOutWhatTheInterfaceSupplies(GameTestHelper helper) {
        AEKey copper = AEItemKey.of(Items.COPPER_INGOT);
        AEKey redstone = AEItemKey.of(Items.REDSTONE);
        AEKey alloy = AEItemKey.of(item("mekanism:alloy_infused"));
        setup(helper, "mekanism:metallurgic_infuser", AEItems.ITEM_CELL_1K.asItem());
        helper.startSequence().thenExecuteAfter(1, () -> {
                    preparePassive(helper);
                    install(helper, MACHINE, MeUpgradeType.OUTPUT_INTERFACE);
                    tile(helper, MACHINE).getComponent().addUpgrades(Upgrade.SPEED, 4);
                    machine(helper, MACHINE).setAeOutputMode(AeOutputMode.ITEMS);
                    machine(helper, MACHINE).getPatternSlots().getFirst().setStack(PatternDetailsHelper.encodeProcessingPattern(
                            List.of(new GenericStack(copper, 1)), List.of(new GenericStack(alloy, 1))));
                    support(helper, MACHINE).getInterfaceConfig().setStack(0, new GenericStack(redstone, 4));
                })
                .thenExecuteAfter(30, () -> {
                    helper.assertTrue(machine(helper, MACHINE).isVisibleInTerminal()
                            && machine(helper, MACHINE).getAvailablePatterns().size() == 1, "the patterns are switched off");
                    seed(helper, copper, 4);
                    seed(helper, redstone, 200);
                })
                .thenWaitUntil(() -> helper.assertTrue(network(helper, alloy) == 4 && network(helper, copper) == 0,
                        "alloy " + network(helper, alloy) + ", copper " + network(helper, copper)))
                .thenExecuteAfter(20, () -> {
                    helper.assertTrue(stock(helper) == 4, "the interface stopped supplying: " + stock(helper));
                    helper.assertTrue(tile(helper, MACHINE).getChemicalTanks(null).getFirst().getStored() > 0,
                            "the supplied chemical was taken out again");
                }).thenSucceed();
    }

    /** A native combiner has one lane per input, and its own patterns rest beside the interface card alone. */
    @GameTest(template = "empty_3x3x3", timeoutTicks = 500)
    public static void patternProviderCardBringsBackNativePatternsBesideTheInterface(GameTestHelper helper) {
        AEKey flint = AEItemKey.of(Items.FLINT);
        AEKey cobblestone = AEItemKey.of(Items.COBBLESTONE);
        AEKey gravel = AEItemKey.of(Items.GRAVEL);
        setup(helper, "mekenergistics:me_combiner", AEItems.ITEM_CELL_1K.asItem());
        helper.startSequence().thenExecuteAfter(1, () -> {
                    machine(helper, MACHINE).getPatternSlots().getFirst().setStack(PatternDetailsHelper.encodeProcessingPattern(
                            List.of(new GenericStack(flint, 1)), List.of(new GenericStack(gravel, 1))));
                    install(helper, MACHINE, MeUpgradeType.OUTPUT_INTERFACE);
                    support(helper, MACHINE).getInterfaceConfig().setStack(0, new GenericStack(cobblestone, 8));
                })
                .thenExecuteAfter(40, () -> {
                    seed(helper, cobblestone, 100);
                    helper.assertTrue(!craftable(helper, gravel), "the interface alone offers patterns");
                    install(helper, MACHINE, MeUpgradeType.PATTERN_PROVIDER);
                })
                .thenExecuteAfter(40, () -> {
                    helper.assertTrue(craftable(helper, gravel), "the second card did not bring the pattern back");
                    var machine = machine(helper, MACHINE);
                    KeyCounter input = new KeyCounter();
                    input.add(flint, 1);
                    helper.assertTrue(machine.pushPattern(machine.getAvailablePatterns().getFirst(),
                            new KeyCounter[] {input}), "a pattern without the supplied input was refused");
                })
                .thenWaitUntil(() -> helper.assertTrue(network(helper, gravel) == 1, "no gravel was made"))
                .thenExecuteAfter(5, () -> {
                    tile(helper, MACHINE).getComponent().removeUpgrade(MeMekanismUpgrades.patternProvider(), false);
                    helper.assertTrue(support(helper, MACHINE).isInterfaceOnly(), "the card was not removed");
                })
                .thenExecuteAfter(10, () -> helper.assertTrue(!craftable(helper, gravel), "the pattern is still offered"))
                .thenSucceed();
    }

    /** The supplied chemical never runs out, so it must not count as leftovers worth waiting for. */
    @GameTest(template = "empty_3x3x3", timeoutTicks = 400)
    public static void impossibleCraftsReturnDespiteSuppliedInputs(GameTestHelper helper) {
        AEKey dirt = AEItemKey.of(Items.DIRT);
        AEKey redstone = AEItemKey.of(Items.REDSTONE);
        setup(helper, "mekanism:metallurgic_infuser", AEItems.ITEM_CELL_1K.asItem());
        helper.startSequence().thenExecuteAfter(1, () -> {
                    install(helper, MACHINE, MeUpgradeType.PATTERN_PROVIDER);
                    install(helper, MACHINE, MeUpgradeType.OUTPUT_INTERFACE);
                    support(helper, MACHINE).getInterfaceConfig().setStack(0, new GenericStack(redstone, 4));
                })
                .thenExecuteAfter(30, () -> seed(helper, redstone, 200))
                .thenExecuteAfter(40, () -> {
                    var registries = helper.getLevel().registryAccess();
                    CompoundTag input = new CompoundTag();
                    input.put("Input", GenericStack.writeTag(registries, new GenericStack(dirt, 1)));
                    ListTag inputs = new ListTag();
                    inputs.add(input);
                    CompoundTag entry = new CompoundTag();
                    entry.putLong("Remaining", 3);
                    entry.put("Definition", GenericStack.writeTag(registries, new GenericStack(dirt, 1)));
                    entry.put("Inputs", inputs);
                    ListTag pending = new ListTag();
                    pending.add(entry);
                    CompoundTag saved = new CompoundTag();
                    support(helper, MACHINE).saveSlots(saved, registries);
                    saved.put("SmartPatternMultiplicationPending", pending);
                    support(helper, MACHINE).loadSlots(saved, registries);
                    helper.assertTrue(support(helper, MACHINE).isPatternBusy(), "the craft was not queued");
                    helper.assertTrue(tile(helper, MACHINE).getChemicalTanks(null).getFirst().getStored() > 0, "nothing supplied");
                })
                .thenExecuteAfter(250, () -> helper.assertTrue(network(helper, dirt) == 3
                        && !support(helper, MACHINE).isPatternBusy(), "the machine is blocked for good")).thenSucceed();
    }

    /** Green dye fits both slots of a combiner and blue dye only the first, so the interface must use the second. */
    @GameTest(template = "empty_3x3x3", timeoutTicks = 500)
    public static void interfaceKeepsTheOnlySlotOfThePatternFree(GameTestHelper helper) {
        suppliedCombiner(helper, "mekanism:combiner", Items.GREEN_DYE, List.of(Items.BLUE_DYE), Items.CYAN_DYE, 4, true);
    }

    /** The other way round: red dye arrives first and must not take the only slot of blue dye. */
    @GameTest(template = "empty_3x3x3", timeoutTicks = 500)
    public static void patternsKeepTheOnlySlotOfTheSupplyFree(GameTestHelper helper) {
        suppliedCombiner(helper, "mekanism:combiner", Items.BLUE_DYE, List.of(Items.RED_DYE), Items.PURPLE_DYE, 4, false);
    }

    @GameTest(template = "empty_3x3x3", timeoutTicks = 500)
    public static void completePatternsStillFitBesideTheSupply(GameTestHelper helper) {
        suppliedCombiner(helper, "mekanism:combiner", Items.COBBLESTONE, List.of(Items.FLINT, Items.COBBLESTONE), Items.GRAVEL, 1, true);
    }

    @GameTest(template = "empty_3x3x3", timeoutTicks = 500)
    public static void suppliedFactoryOfMekanism(GameTestHelper helper) {
        suppliedCombiner(helper, "mekanism:ultimate_combining_factory", Items.GREEN_DYE, List.of(Items.BLUE_DYE), Items.CYAN_DYE, 4, true);
    }

    @GameTest(template = "empty_3x3x3", timeoutTicks = 500)
    public static void suppliedFactoryOfMekanismExtras(GameTestHelper helper) {
        suppliedCombiner(helper, "mekanism_extras:absolute_combining_factory", Items.GREEN_DYE, List.of(Items.BLUE_DYE), Items.CYAN_DYE, 4, true);
    }

    @GameTest(template = "empty_3x3x3", timeoutTicks = 500)
    public static void suppliedFactoryOfEvolvedMekanism(GameTestHelper helper) {
        suppliedCombiner(helper, "evolvedmekanism:overclocked_combining_factory", Items.BLUE_DYE, List.of(Items.RED_DYE), Items.PURPLE_DYE, 4, false);
    }

    @GameTest(template = "empty_3x3x3", timeoutTicks = 500)
    public static void suppliedNativeFactory(GameTestHelper helper) {
        suppliedCombiner(helper, "mekenergistics:me_ultimate_combining_factory", Items.COBBLESTONE, List.of(Items.FLINT), Items.GRAVEL, 1, true);
    }

    /** Every block that takes all three upgrades runs with them, and its state survives saving. */
    @GameTest(template = "empty_3x3x3", timeoutTicks = 4_000)
    public static void everyMachineRunsWithAllUpgrades(GameTestHelper helper) {
        setup(helper, "mekanism:combiner", AEItems.ITEM_CELL_1K.asItem());
        var blocks = BuiltInRegistries.BLOCK.stream().filter(net.minecraft.world.level.block.EntityBlock.class::isInstance).iterator();
        var tested = new java.util.TreeMap<String, Integer>();
        ResourceLocation[] current = new ResourceLocation[1];
        helper.onEachTick(() -> {
            if (helper.getTick() % 3 != 0) {
                return;
            }
            if (current[0] != null) {
                var saved = tile(helper, MACHINE).saveWithFullMetadata(helper.getLevel().registryAccess());
                tile(helper, MACHINE).loadWithComponents(saved, helper.getLevel().registryAccess());
                helper.assertTrue(support(helper, MACHINE).isInterfaceMode() && !support(helper, MACHINE).isInterfaceOnly()
                        && machine(helper, MACHINE).getPassiveCraftingCards() == 4
                        && support(helper, MACHINE).getInterfaceConfig().getStack(0) != null, current[0] + " lost its state");
                tested.merge(current[0].getNamespace(), 1, Integer::sum);
                current[0] = null;
            }
            while (blocks.hasNext()) {
                var block = blocks.next();
                var entity = ((net.minecraft.world.level.block.EntityBlock) block).newBlockEntity(
                        helper.absolutePos(MACHINE), block.defaultBlockState());
                if (!(entity instanceof TileEntityMekanism) || !(entity instanceof MeAeMachine)
                        || !(entity instanceof MeUpgradeStateOwner)) {
                    continue;
                }
                helper.setBlock(MACHINE, Blocks.AIR);
                helper.setBlock(MACHINE, block);
                if (!(helper.getBlockEntity(MACHINE) instanceof MeUpgradeStateOwner owner)
                        || !owner.getMeUpgradeContainer().install(MeUpgradeType.PATTERN_PROVIDER).successful()
                        || !owner.getMeUpgradeContainer().install(MeUpgradeType.OUTPUT_INTERFACE).successful()
                        || !owner.getMeUpgradeContainer().install(MeUpgradeType.PASSIVE_CRAFTING, 4).successful()) {
                    continue;
                }
                current[0] = BuiltInRegistries.BLOCK.getKey(block);
                machine(helper, MACHINE).getPatternSlots().getFirst().setStack(pattern());
                support(helper, MACHINE).getInterfaceConfig().setStack(0, new GenericStack(AEItemKey.of(Items.COBBLESTONE), 8));
                return;
            }
            MekEnergistics.LOGGER.info("Machines tested with all upgrades: {}", tested);
            helper.assertTrue(tested.size() >= 4, "only tested " + tested);
            helper.succeed();
        });
    }

    private static void suppliedCombiner(GameTestHelper helper, String machine, Item supplied, List<Item> inputs,
            Item output, int perCraft, boolean supplyFirst) {
        setup(helper, machine, AEItems.ITEM_CELL_1K.asItem());
        Runnable seedSupply = () -> seed(helper, AEItemKey.of(supplied), 200);
        Runnable seedInput = () -> seed(helper, AEItemKey.of(inputs.getFirst()), 4);
        helper.startSequence().thenExecuteAfter(1, () -> {
                    preparePassive(helper);
                    install(helper, MACHINE, MeUpgradeType.OUTPUT_INTERFACE);
                    tile(helper, MACHINE).getComponent().addUpgrades(Upgrade.SPEED, 8);
                    machine(helper, MACHINE).setAeOutputMode(AeOutputMode.ITEMS);
                    machine(helper, MACHINE).getPatternSlots().getFirst().setStack(PatternDetailsHelper.encodeProcessingPattern(
                            inputs.stream().map(item -> new GenericStack(AEItemKey.of(item), 1)).toList(),
                            List.of(new GenericStack(AEItemKey.of(output), perCraft))));
                    support(helper, MACHINE).getInterfaceConfig().setStack(0, new GenericStack(AEItemKey.of(supplied), 64));
                })
                .thenExecuteAfter(40, supplyFirst ? seedSupply : seedInput)
                .thenExecuteAfter(60, supplyFirst ? seedInput : seedSupply)
                .thenWaitUntil(() -> helper.assertTrue(network(helper, AEItemKey.of(output)) == 4L * perCraft,
                        "products " + network(helper, AEItemKey.of(output)))).thenSucceed();
    }

    /** The cobblestone left in the machine is of no use to the flint once nothing supplies more of it. */
    @GameTest(template = "empty_3x3x3", timeoutTicks = 600)
    public static void queuedCraftsReturnWhenTheSupplyIsCleared(GameTestHelper helper) {
        AEKey flint = AEItemKey.of(Items.FLINT);
        AEKey cobblestone = AEItemKey.of(Items.COBBLESTONE);
        setup(helper, "mekenergistics:me_combiner", AEItems.ITEM_CELL_1K.asItem());
        helper.startSequence().thenExecuteAfter(1, () -> {
                    install(helper, MACHINE, MeUpgradeType.OUTPUT_INTERFACE);
                    install(helper, MACHINE, MeUpgradeType.PATTERN_PROVIDER);
                    tile(helper, MACHINE).setControlType(RedstoneControl.HIGH);
                    machine(helper, MACHINE).getPatternSlots().getFirst().setStack(PatternDetailsHelper.encodeProcessingPattern(
                            List.of(new GenericStack(flint, 1)), List.of(new GenericStack(AEItemKey.of(Items.GRAVEL), 1))));
                    support(helper, MACHINE).getInterfaceConfig().setStack(0, new GenericStack(cobblestone, 8));
                    machine(helper, MACHINE).setSmartPatternMultiplicationEnabled(true);
                    tile(helper, MACHINE).getInventorySlots(null).stream().filter(InputInventorySlot.class::isInstance)
                            .skip(1).findFirst().orElseThrow().setStack(new ItemStack(Items.COBBLESTONE, 8));
                })
                .thenExecuteAfter(40, () -> {
                    var machine = machine(helper, MACHINE);
                    KeyCounter input = new KeyCounter();
                    input.add(flint, 100);
                    helper.assertTrue(support(helper, MACHINE).enqueueSmartPattern(machine.getAvailablePatterns().getFirst(),
                            new KeyCounter[] {input}), "the crafts were not queued");
                })
                .thenExecuteAfter(40, () -> {
                    helper.assertTrue(support(helper, MACHINE).isPatternBusy(), "nothing waits");
                    support(helper, MACHINE).getInterfaceConfig().setStack(0, null);
                })
                .thenExecuteAfter(100, () -> helper.assertTrue(support(helper, MACHINE).isPatternBusy(),
                        "there is no time left to set up the interface again"))
                .thenExecuteAfter(200, () -> helper.assertTrue(!support(helper, MACHINE).isPatternBusy()
                        && network(helper, flint) == 36, "flint returned: " + network(helper, flint))).thenSucceed();
    }

    @GameTest(template = "empty_3x3x3", timeoutTicks = 200)
    public static void furtherPassiveCardsRaiseTheLimit(GameTestHelper helper) {
        AEKey ore = AEItemKey.of(Items.IRON_ORE);
        setup(helper, "mekanism:ultimate_enriching_factory", AEItems.ITEM_CELL_1K.asItem());
        long[] left = new long[1];
        helper.startSequence().thenExecuteAfter(1, () -> {
                    preparePassive(helper);
                    support(helper, MACHINE).setPassiveCraftingSettings(40, 1_000);
                })
                .thenExecuteAfter(30, () -> seed(helper, ore, 1_000))
                .thenExecuteAfter(40, () -> {
                    helper.assertTrue(network(helper, ore) == 936, "one card took " + (1_000 - network(helper, ore)));
                    for (int card = 2; card <= 4; card++) {
                        install(helper, MACHINE, MeUpgradeType.PASSIVE_CRAFTING);
                    }
                    helper.assertTrue(tile(helper, MACHINE).getComponent().addUpgrades(MeMekanismUpgrades.passiveCrafting(), 1) == 0,
                            "a fifth card was accepted");
                    var registries = helper.getLevel().registryAccess();
                    tile(helper, MACHINE).getInventorySlots(null).forEach(slot -> {
                        if (slot instanceof InputInventorySlot) {
                            slot.setEmpty();
                        }
                    });
                    support(helper, MACHINE).setPassiveCraftingSettings(40, 1_000);
                    var saved = tile(helper, MACHINE).saveWithFullMetadata(registries);
                    helper.assertTrue(saved.toString().contains("me_passive_crafting:4"), "the cards are not saved");
                    left[0] = network(helper, ore);
                })
                .thenExecuteAfter(60, () -> helper.assertTrue(left[0] - network(helper, ore) == 512,
                        "four cards took " + (left[0] - network(helper, ore)))).thenSucceed();
    }

    @GameTest(template = "empty_3x3x3", timeoutTicks = 60)
    public static void memoryCardCopiesPatternsAndInterfaceTogether(GameTestHelper helper) {
        setup(helper, "mekanism:enrichment_chamber", AEItems.ITEM_CELL_1K.asItem());
        helper.setBlock(SECOND, block("mekanism:enrichment_chamber"));
        helper.startSequence().thenExecuteAfter(1, () -> {
            GenericStack ore = new GenericStack(AEItemKey.of(Items.GOLD_ORE), 5);
            preparePassive(helper);
            install(helper, MACHINE, MeUpgradeType.OUTPUT_INTERFACE);
            support(helper, MACHINE).getInterfaceConfig().setStack(2, ore);
            support(helper, MACHINE).setPassiveReserve(9, MePassiveOrder.IN_ORDER);
            for (MeUpgradeType type : List.of(MeUpgradeType.PATTERN_PROVIDER, MeUpgradeType.OUTPUT_INTERFACE, MeUpgradeType.PASSIVE_CRAFTING)) {
                install(helper, SECOND, type);
            }
            copy(helper, MACHINE, SECOND);
            helper.assertTrue(ore.equals(support(helper, SECOND).getInterfaceConfig().getStack(2)), "interface not copied");
            helper.assertTrue(!machine(helper, SECOND).getPatternSlots().getFirst().isEmpty(), "pattern not copied");
            helper.assertTrue(support(helper, SECOND).getPassiveCraftingSettings().reserve() == 9, "settings not copied");
        }).thenSucceed();
    }

    private static boolean craftable(GameTestHelper helper, AEKey key) {
        return machine(helper, MACHINE).getMainNode().getNode().getGrid().getCraftingService().isCraftable(key);
    }

    private static boolean cpuBusy(GameTestHelper helper) {
        return machine(helper, MACHINE).getMainNode().getNode().getGrid().getCraftingService().getCpus().stream().anyMatch(cpu -> cpu.isBusy());
    }

    private static int jobs(GameTestHelper helper) {
        return machine(helper, MACHINE).getMainNode().getNode().getService(ICraftingRequester.class).getRequestedJobs().size();
    }

    private static void assertStatus(GameTestHelper helper, MeAutomationStatus.Kind kind) {
        MeAutomationStatus status = support(helper, MACHINE).automationStatus();
        helper.assertTrue(status != null && status.kind() == kind, "expected " + kind + " but the status is " + status);
    }

    /** Sneak-clicks one machine with a memory card and clicks the other, as a player would. */
    private static void copy(GameTestHelper helper, BlockPos from, BlockPos to) {
        Player player = helper.makeMockPlayer(GameType.CREATIVE);
        // The mock game mode does not set the abilities; without them blank patterns are needed.
        player.getAbilities().instabuild = true;
        player.setItemInHand(InteractionHand.MAIN_HAND, AEItems.MEMORY_CARD.stack());
        player.setShiftKeyDown(true);
        click(helper, player, from);
        player.setShiftKeyDown(false);
        click(helper, player, to);
    }

    private static void click(GameTestHelper helper, Player player, BlockPos pos) {
        BlockPos target = helper.absolutePos(pos);
        var event = CommonHooks.onRightClickBlock(player, InteractionHand.MAIN_HAND, target,
                new BlockHitResult(Vec3.atCenterOf(target), Direction.UP, target, false));
        helper.assertTrue(event.isCanceled(), "the memory card was not handled");
    }

    private static void preparePassive(GameTestHelper helper) {
        install(helper, MACHINE, MeUpgradeType.PATTERN_PROVIDER);
        install(helper, MACHINE, MeUpgradeType.PASSIVE_CRAFTING);
        var component = tile(helper, MACHINE).getComponent();
        component.addUpgrades(Upgrade.SPEED, 4);
        machine(helper, MACHINE).setAeOutputMode(AeOutputMode.ALL);
        machine(helper, MACHINE).getPatternSlots().getFirst().setStack(pattern());
        support(helper, MACHINE).setPassiveCraftingSettings(5, 64);
    }

    private static ItemStack pattern() {
        return PatternDetailsHelper.encodeProcessingPattern(
                List.of(new GenericStack(AEItemKey.of(Items.IRON_ORE), 1)),
                List.of(new GenericStack(AEItemKey.of(item("mekanism:dust_iron")), 2)));
    }

    private static void setup(GameTestHelper helper, String machine, Item cell) {
        helper.setBlock(MACHINE, block(machine));
        helper.setBlock(new BlockPos(1, 1, 0), AEBlocks.CREATIVE_ENERGY_CELL.block());
        BlockPos chest = new BlockPos(0, 1, 1);
        helper.setBlock(chest, AEBlocks.ME_CHEST.block());
        ((MEChestBlockEntity) helper.getBlockEntity(chest)).setCell(new ItemStack(cell));
    }

    private static void install(GameTestHelper helper, BlockPos pos, MeUpgradeType type) {
        helper.assertTrue(((MeUpgradeStateOwner) tile(helper, pos)).getMeUpgradeContainer().install(type).successful(),
                "could not install " + type);
    }

    private static void seed(GameTestHelper helper, AEKey key, long amount) {
        long inserted = machine(helper, MACHINE).getGrid().getStorageService().getInventory().insert(key, amount,
                Actionable.MODULATE, source(helper));
        helper.assertTrue(inserted == amount, "seeded " + inserted + " of " + amount);
    }

    private static long network(GameTestHelper helper, AEKey key) {
        return machine(helper, MACHINE).getGrid().getStorageService().getInventory().extract(key, Long.MAX_VALUE,
                Actionable.SIMULATE, source(helper));
    }

    private static IActionSource source(GameTestHelper helper) {
        return IActionSource.ofMachine((IActionHost) machine(helper, MACHINE));
    }

    private static long stock(GameTestHelper helper) {
        GenericStack stack = support(helper, MACHINE).getInterfaceInventory().getStack(0);
        return stack == null ? 0 : stack.amount();
    }

    private static AbstractMeAeSupport<?> support(GameTestHelper helper, BlockPos pos) {
        return machine(helper, pos).getRecipeAeSupport();
    }

    private static MeAeMachine machine(GameTestHelper helper, BlockPos pos) {
        return (MeAeMachine) tile(helper, pos);
    }

    private static TileEntityMekanism tile(GameTestHelper helper, BlockPos pos) {
        return (TileEntityMekanism) helper.getBlockEntity(pos);
    }

    private static net.minecraft.world.level.block.Block block(String id) {
        return BuiltInRegistries.BLOCK.getOptional(ResourceLocation.parse(id)).orElseThrow();
    }

    private static Item item(String id) {
        return BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).orElseThrow();
    }
}
