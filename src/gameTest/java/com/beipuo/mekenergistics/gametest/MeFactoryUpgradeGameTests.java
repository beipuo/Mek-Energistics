package com.beipuo.mekenergistics.gametest;

import com.beipuo.mekenergistics.MekEnergistics;
import com.beipuo.mekenergistics.blockentity.api.MeAeMachine;
import com.beipuo.mekenergistics.blockentity.api.MeUpgradeableMachine;
import com.beipuo.mekenergistics.compat.catalog.CompatMachineCatalog;
import com.beipuo.mekenergistics.upgrade.MeUpgradeConflictPolicy;
import com.beipuo.mekenergistics.upgrade.MeUpgradeContainer;
import com.beipuo.mekenergistics.upgrade.MeUpgradeDataMigration;
import com.beipuo.mekenergistics.upgrade.MeUpgradeStateOwner;
import com.beipuo.mekenergistics.upgrade.MeUpgradeType;
import appeng.api.AECapabilities;
import appeng.api.networking.IInWorldGridNodeHost;
import java.util.List;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(MekEnergistics.MODID)
@PrefixGameTestTemplate(false)
public final class MeFactoryUpgradeGameTests {
    private static final List<String> FACTORY_ROOTS = List.of(
            "mekanism:basic_enriching_factory",
            "mekanism_extras:absolute_enriching_factory",
            "mekmm:basic_recycling_factory",
            "mekanism_extras:absolute_recycling_factory",
            "mekmm:basic_oxidizing_factory",
            "mekanism_extras:absolute_oxidizing_factory",
            "emextras:absolute_overclocked_enriching_factory",
            "emextras:absolute_overclocked_recycling_factory",
            "emextras:absolute_overclocked_oxidizing_factory");
    private static final List<String> EMEKE_MORE_MACHINE_FACTORIES = List.of(
            "emextras:absolute_overclocked_recycling_factory",
            "emextras:absolute_overclocked_planting_factory",
            "emextras:absolute_overclocked_stamping_factory",
            "emextras:absolute_overclocked_lathing_factory",
            "emextras:absolute_overclocked_rolling_mill_factory",
            "emextras:absolute_overclocked_replicating_factory");

    private MeFactoryUpgradeGameTests() {
    }

    @GameTest(template = "empty_3x3x3", timeoutTicks = 4 * SharedConstants.TICKS_PER_SECOND)
    public static void factoryRootsActivateFromMeUpgradeContainer(GameTestHelper helper) {
        for (int index = 0; index < FACTORY_ROOTS.size(); index++) {
            helper.setBlock(position(index), requiredBlock(FACTORY_ROOTS.get(index)));
        }

        helper.startSequence()
                .thenExecuteAfter(1, () -> FACTORY_ROOTS.forEach(id -> installUpgrade(helper, FACTORY_ROOTS, id)))
                .thenExecuteAfter(SharedConstants.TICKS_PER_SECOND + 2,
                        () -> FACTORY_ROOTS.forEach(id -> assertActiveFactory(helper, FACTORY_ROOTS, id)))
                .thenExecute(() -> FACTORY_ROOTS.forEach(id -> removeUpgrade(helper, FACTORY_ROOTS, id)))
                .thenExecuteAfter(2,
                        () -> FACTORY_ROOTS.forEach(id -> assertInactiveFactory(helper, FACTORY_ROOTS, id)))
                .thenSucceed();
    }

    @GameTest(template = "empty_3x3x3", timeoutTicks = 4 * SharedConstants.TICKS_PER_SECOND)
    public static void mekExtrasSupremeEnrichingFactoryResolvesPatternLayout(GameTestHelper helper) {
        List<String> roots = List.of("mekanism_extras:supreme_enriching_factory");
        helper.setBlock(position(0), requiredBlock(roots.getFirst()));

        helper.startSequence()
                .thenExecuteAfter(1, () -> installUpgrade(helper, roots, roots.getFirst()))
                .thenExecuteAfter(SharedConstants.TICKS_PER_SECOND + 2,
                        () -> assertActiveFactory(helper, roots, roots.getFirst()))
                .thenSucceed();
    }

    @GameTest(template = "empty_3x3x3", timeoutTicks = 4 * SharedConstants.TICKS_PER_SECOND)
    public static void mekExtrasPressingFactoryUsesThreePatternLanes(GameTestHelper helper) {
        List<String> roots = List.of("mekanism_extras:absolute_pressing_factory");
        helper.setBlock(position(0), requiredBlock(roots.getFirst()));

        helper.startSequence()
                .thenExecuteAfter(1, () -> installUpgrade(helper, roots, roots.getFirst()))
                .thenExecuteAfter(SharedConstants.TICKS_PER_SECOND + 2, () -> {
                    TileEntityMekanism tile = requiredTile(helper, roots, roots.getFirst());
                    MeUpgradeStateOwner owner = (MeUpgradeStateOwner) tile;
                    helper.assertTrue(owner.getMeUpgradeContainer().isInstalled(MeUpgradeType.PATTERN_PROVIDER),
                            "pressing factory did not retain the ME upgrade");
                    helper.assertTrue(((MeUpgradeableMachine) tile).getPatternInputLayout().lanes().size() == 3,
                            "pressing factory must route primary, secondary and tertiary inputs separately");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty_3x3x3", timeoutTicks = 4 * SharedConstants.TICKS_PER_SECOND)
    public static void combinedMoreMachineFactoriesActivateFromMeUpgradeContainer(GameTestHelper helper) {
        for (int index = 0; index < EMEKE_MORE_MACHINE_FACTORIES.size(); index++) {
            helper.setBlock(position(index), requiredBlock(EMEKE_MORE_MACHINE_FACTORIES.get(index)));
        }

        helper.startSequence()
                .thenExecuteAfter(1, () -> EMEKE_MORE_MACHINE_FACTORIES.forEach(
                        id -> installUpgrade(helper, EMEKE_MORE_MACHINE_FACTORIES, id)))
                .thenExecuteAfter(SharedConstants.TICKS_PER_SECOND + 2,
                        () -> EMEKE_MORE_MACHINE_FACTORIES.forEach(
                                id -> assertActiveFactory(helper, EMEKE_MORE_MACHINE_FACTORIES, id)))
                .thenSucceed();
    }

    @GameTest(template = "empty_3x3x3", timeoutTicks = 6 * SharedConstants.TICKS_PER_SECOND)
    public static void standaloneUpgradesSurviveBlockEntityReload(GameTestHelper helper) {
        BlockPos position = new BlockPos(1, 1, 1);
        helper.setBlock(position, requiredBlock("mekanism:enrichment_chamber"));

        helper.startSequence()
                .thenExecuteAfter(1, () -> {
                    MeUpgradeContainer container = upgradeContainer(helper, position);
                    helper.assertTrue(container.install(MeUpgradeType.PATTERN_PROVIDER).successful(),
                            "pattern provider upgrade was not installed");
                })
                .thenExecuteAfter(SharedConstants.TICKS_PER_SECOND + 2, () -> {
                    MeUpgradeContainer container = upgradeContainer(helper, position);
                    helper.assertTrue(container.isInstalled(MeUpgradeType.PATTERN_PROVIDER),
                            "ME upgrade was not installed before saving");
                    helper.assertTrue(container.install(MeUpgradeType.PASSIVE_CRAFTING).successful(),
                            "passive crafting upgrade was not installed");
                })
                .thenExecuteAfter(SharedConstants.TICKS_PER_SECOND + 2, () -> {
                    TileEntityMekanism tile = requiredTile(helper, position);
                    MeUpgradeContainer container = upgradeContainer(helper, position);
                    helper.assertTrue(container.isInstalled(MeUpgradeType.PASSIVE_CRAFTING),
                            "passive crafting upgrade was not installed before saving");
                    helper.assertTrue(container.isInstalled(MeUpgradeType.PATTERN_PROVIDER),
                            "saving removed the live ME upgrade");
                    CompoundTag saved = tile.saveWithFullMetadata(helper.getLevel().registryAccess());
                    CompoundTag nativeUpgrades = saved.getCompound(
                            mekanism.api.SerializationConstants.COMPONENT_UPGRADE)
                            .getCompound("mekenergistics:native_upgrades");
                    helper.assertTrue(nativeUpgrades.getInt("me_pattern_provider") == 1,
                            "native Mekanism component omitted the ME upgrade");
                    helper.assertTrue(nativeUpgrades.getInt("me_passive_crafting") == 1,
                            "native Mekanism component omitted the passive crafting upgrade");
                    BlockEntity loaded = BlockEntity.loadStatic(position, tile.getBlockState(), saved,
                            helper.getLevel().registryAccess());
                    helper.assertTrue(loaded instanceof TileEntityMekanism,
                            "saved NBT did not recreate a Mekanism block entity");
                    TileEntityMekanism loadedTile = (TileEntityMekanism) loaded;
                    MeUpgradeContainer loadedContainer = upgradeContainer(loadedTile);
                    helper.assertTrue(loadedContainer.isInstalled(MeUpgradeType.PATTERN_PROVIDER),
                            "reloaded block entity lost the ME upgrade");
                    helper.assertTrue(loadedContainer.isInstalled(MeUpgradeType.PASSIVE_CRAFTING),
                            "reloaded block entity lost the passive crafting upgrade");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty_3x3x3", timeoutTicks = 8 * SharedConstants.TICKS_PER_SECOND)
    public static void addonFactoryGridCapabilitySurvivesBlockEntityReload(GameTestHelper helper) {
        String id = "mekanism_extras:infinite_smelting_factory";
        BlockPos position = new BlockPos(1, 1, 1);
        helper.setBlock(position, requiredBlock(id));

        helper.startSequence()
                .thenExecuteAfter(1, () -> {
                    TileEntityMekanism tile = requiredTile(helper, position);
                    helper.assertTrue(tile instanceof MeUpgradeableMachine,
                            id + " is missing its ME upgrade adapter");
                    upgradeContainer(helper, position).install(MeUpgradeType.PATTERN_PROVIDER);
                })
                .thenExecuteAfter(SharedConstants.TICKS_PER_SECOND + 2, () -> {
                    TileEntityMekanism tile = requiredTile(helper, position);
                    helper.assertTrue(((MeUpgradeableMachine) tile).isMeUpgradeActive(),
                            id + " did not activate before the reload check");
                    helper.assertTrue(upgradeContainer(helper, position)
                                    .isInstalled(MeUpgradeType.PATTERN_PROVIDER),
                            id + " did not install the ME upgrade");
                    CompoundTag saved = tile.saveWithFullMetadata(helper.getLevel().registryAccess());
                    net.minecraft.world.level.block.state.BlockState state = helper.getBlockState(position);
                    helper.destroyBlock(position);
                    helper.setBlock(position, state);
                    BlockEntity loaded = BlockEntity.loadStatic(helper.absolutePos(position), state, saved,
                            helper.getLevel().registryAccess());
                    helper.assertTrue(loaded instanceof TileEntityMekanism,
                            id + " did not recreate a Mekanism block entity");
                    helper.getLevel().setBlockEntity(loaded);
                    loaded.clearRemoved();
                })
                .thenExecuteAfter(3, () -> {
                    TileEntityMekanism tile = requiredTile(helper, position);
                    helper.assertTrue(((MeUpgradeableMachine) tile).isMeUpgradeActive(),
                            id + " lost its active ME upgrade after reload");
                    IInWorldGridNodeHost host = helper.getLevel().getCapability(
                            AECapabilities.IN_WORLD_GRID_NODE_HOST, helper.absolutePos(position), null);
                    helper.assertTrue(host != null, id + " did not expose an AE capability after reload");
                    helper.assertTrue(host.getGridNode(Direction.NORTH) != null,
                            id + " exposed no AE grid node after reload");
                })
                .thenSucceed();
    }

    @GameTest(template = "empty_3x3x3", timeoutTicks = 4 * SharedConstants.TICKS_PER_SECOND)
    public static void machineUpgradePageOne(GameTestHelper helper) {
        runMachineUpgradePage(helper, 0);
    }

    @GameTest(template = "empty_3x3x3", timeoutTicks = 4 * SharedConstants.TICKS_PER_SECOND)
    public static void machineUpgradePageTwo(GameTestHelper helper) {
        runMachineUpgradePage(helper, 1);
    }

    @GameTest(template = "empty_3x3x3", timeoutTicks = 4 * SharedConstants.TICKS_PER_SECOND)
    public static void machineUpgradePageThree(GameTestHelper helper) {
        runMachineUpgradePage(helper, 2);
    }

    @GameTest(template = "empty_3x3x3", timeoutTicks = 4 * SharedConstants.TICKS_PER_SECOND)
    public static void machineUpgradePageFour(GameTestHelper helper) {
        runMachineUpgradePage(helper, 3);
    }

    @GameTest(template = "empty_3x3x3", timeoutTicks = 4 * SharedConstants.TICKS_PER_SECOND)
    public static void machineUpgradePageFive(GameTestHelper helper) {
        runMachineUpgradePage(helper, 4);
    }

    private static void runMachineUpgradePage(GameTestHelper helper, int page) {
        List<String> roots = CompatMachineCatalog.available()
                .filter(spec -> !spec.machine().isFactory()
                        && com.beipuo.mekenergistics.upgrade.NativeMachineIoProfiles.supportsBlock(
                                BuiltInRegistries.BLOCK.get(spec.sourceBlockId())))
                .map(spec -> spec.sourceBlockId().toString())
                .toList();
        int start = page * 9;
        if (start >= roots.size()) {
            helper.succeed();
            return;
        }
        List<String> pageRoots = roots.subList(start, Math.min(start + 9, roots.size()));
        for (int index = 0; index < pageRoots.size(); index++) {
            helper.setBlock(position(index), requiredBlock(pageRoots.get(index)));
        }
        helper.startSequence()
                .thenExecuteAfter(1, () -> pageRoots.forEach(id -> installUpgrade(helper, pageRoots, id)))
                .thenExecuteAfter(SharedConstants.TICKS_PER_SECOND + 2,
                        () -> pageRoots.forEach(id -> assertActiveFactory(helper, pageRoots, id)))
                .thenExecute(() -> pageRoots.forEach(id -> removeUpgrade(helper, pageRoots, id)))
                .thenExecuteAfter(2,
                        () -> pageRoots.forEach(id -> assertInactiveFactory(helper, pageRoots, id)))
                .thenSucceed();
    }

    private static void installUpgrade(GameTestHelper helper, List<String> roots, String id) {
        TileEntityMekanism tile = requiredTile(helper, roots, id);
        if (!(tile instanceof MeUpgradeableMachine machine)) {
            throw new GameTestAssertException(id + " is missing its ME upgrade adapter");
        }
        if (!(tile instanceof MeUpgradeStateOwner owner)) {
            throw new GameTestAssertException(id + " does not own ME upgrade state");
        }
        helper.assertTrue(machine.isMeUpgradeTarget(), id + " does not resolve to an upgrade profile");
        helper.assertTrue(!machine.isMeUpgradeActive(), id + " activated before the upgrade was installed");
        MeUpgradeConflictPolicy.Result result =
                owner.getMeUpgradeContainer().install(MeUpgradeType.PATTERN_PROVIDER);
        helper.assertTrue(result.successful(), id + " rejected the ME upgrade install: " + result.reason());
    }

    private static void assertActiveFactory(GameTestHelper helper, List<String> roots, String id) {
        TileEntityMekanism tile = requiredTile(helper, roots, id);
        MeUpgradeableMachine machine = (MeUpgradeableMachine) tile;
        MeUpgradeContainer container = ((MeUpgradeStateOwner) tile).getMeUpgradeContainer();
        helper.assertTrue(container.isInstalled(MeUpgradeType.PATTERN_PROVIDER),
                id + " did not install the ME upgrade in its container");
        helper.assertTrue(machine.isMeUpgradeActive(), id + " did not activate after upgrade installation");
        helper.assertTrue(!machine.getPatternSlots().isEmpty(), id + " has no pattern slots");
        helper.assertTrue(machine.getPatternInputLayout() != null, id + " has no pattern input layout");
        helper.assertTrue(!machine.getPatternOutputPorts().isEmpty(), id + " has no pattern output ports");
        helper.assertTrue(((MeAeMachine) machine).getMainNode().getNode() != null,
                id + " did not create its AE node");
    }

    private static void removeUpgrade(GameTestHelper helper, List<String> roots, String id) {
        MeUpgradeStateOwner owner = (MeUpgradeStateOwner) requiredTile(helper, roots, id);
        helper.assertTrue(owner.getMeUpgradeContainer().uninstall(MeUpgradeType.PATTERN_PROVIDER),
                id + " could not uninstall the ME upgrade");
    }

    private static void assertInactiveFactory(GameTestHelper helper, List<String> roots, String id) {
        MeUpgradeableMachine machine = (MeUpgradeableMachine) requiredTile(helper, roots, id);
        helper.assertTrue(!machine.isMeUpgradeActive(), id + " remained active after upgrade removal");
        helper.assertTrue(machine.getMainNode().getNode() == null,
                id + " retained its AE node after upgrade removal");
    }

    private static MeUpgradeContainer upgradeContainer(GameTestHelper helper, BlockPos position) {
        return upgradeContainer(requiredTile(helper, position));
    }

    private static MeUpgradeContainer upgradeContainer(TileEntityMekanism tile) {
        if (!(tile instanceof MeUpgradeStateOwner owner)) {
            throw new GameTestAssertException("tile does not own ME upgrade state");
        }
        return owner.getMeUpgradeContainer();
    }

    private static TileEntityMekanism requiredTile(GameTestHelper helper, List<String> roots, String id) {
        int index = roots.indexOf(id);
        BlockEntity blockEntity = helper.getBlockEntity(position(index));
        if (blockEntity instanceof TileEntityMekanism tile) {
            return tile;
        }
        throw new GameTestAssertException(id + " did not create a Mekanism block entity");
    }

    private static TileEntityMekanism requiredTile(GameTestHelper helper, BlockPos position) {
        BlockEntity blockEntity = helper.getBlockEntity(position);
        if (blockEntity instanceof TileEntityMekanism tile) {
            return tile;
        }
        throw new GameTestAssertException("position " + position + " did not create a Mekanism block entity");
    }

    private static BlockPos position(int index) {
        return new BlockPos(index % 3, 1, index / 3);
    }

    private static Block requiredBlock(String id) {
        ResourceLocation key = ResourceLocation.parse(id);
        Block block = BuiltInRegistries.BLOCK.get(key);
        if (block == Blocks.AIR) {
            throw new IllegalStateException("Missing required factory block " + id);
        }
        return block;
    }
}
