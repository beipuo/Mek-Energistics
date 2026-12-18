package com.beipuo.mekenergistics.gametest;

import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import com.beipuo.mekenergistics.MekEnergistics;
import com.beipuo.mekenergistics.blockentity.api.AeOutputMode;
import com.beipuo.mekenergistics.blockentity.api.MeAeMachine;
import com.beipuo.mekenergistics.blockentity.support.MePatternSlotTransfer;
import com.beipuo.mekenergistics.config.MekEnergisticsConfig;
import com.beipuo.mekenergistics.registry.ModBlocks;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Runs every registered ME machine through the block entity lifecycle. */
@GameTestHolder(MekEnergistics.MODID)
@PrefixGameTestTemplate(false)
public final class MeMachineLifecycleGameTests {
    private static final BlockPos MACHINE = new BlockPos(1, 1, 1);
    private static final int TICKS_PER_MACHINE = 4;

    @GameTest(template = "empty_3x3x3", timeoutTicks = 4000)
    public static void everyMachineKeepsItsStateAndManagesItsNode(GameTestHelper helper) {
        List<String> failures = new ArrayList<>();
        int[] checked = {0};
        var sequence = helper.startSequence();
        for (var holder : ModBlocks.getMachineBlocks()) {
            TileEntityMekanism[] placed = {null};
            sequence = sequence.thenExecute(() -> {
                helper.setBlock(MACHINE, holder.get());
                placed[0] = tile(helper);
            }).thenExecuteAfter(TICKS_PER_MACHINE, () -> {
                check(helper, holder.get(), placed[0], failures);
                helper.setBlock(MACHINE, Blocks.AIR);
                checked[0]++;
            });
        }
        sequence.thenExecute(() -> {
            MekEnergistics.LOGGER.info("Checked the lifecycle of {} ME machines, {} failures", checked[0], failures.size());
            failures.forEach(failure -> MekEnergistics.LOGGER.error("Lifecycle failure: {}", failure));
            helper.assertTrue(checked[0] > 0, "no ME machine is registered");
            helper.assertTrue(failures.isEmpty(), failures.size() + " failures, first: "
                    + (failures.isEmpty() ? "" : failures.getFirst()));
        }).thenSucceed();
    }

    private static void check(GameTestHelper helper, Block block, TileEntityMekanism tile, List<String> failures) {
        String id = BuiltInRegistries.BLOCK.getKey(block).getPath();
        if (!(tile instanceof MeAeMachine machine)) {
            failures.add(id + ": no ME machine tile, got " + tile);
            return;
        }
        var registries = helper.getLevel().registryAccess();
        if (machine.getMainNode().getNode() == null) {
            failures.add(id + ": grid node was not created");
        }
        ItemStack pattern = PatternDetailsHelper.encodeProcessingPattern(
                List.of(new GenericStack(AEItemKey.of(Items.IRON_ORE), 1)),
                List.of(new GenericStack(AEItemKey.of(Items.IRON_INGOT), 1)));
        machine.getPatternSlots().getFirst().setStack(pattern.copy());
        machine.setAeOutputMode(AeOutputMode.NONE);
        machine.setCustomPatternTerminalName("lifecycle");
        machine.setVisibleInPatternAccessTerminal(false);
        machine.setPassiveCraftingSettings(77, 5);
        boolean smart = !machine.isSmartPatternMultiplicationEnabled();
        machine.setSmartPatternMultiplicationEnabled(smart);
        if (!"lifecycle".equals(machine.getTerminalGroup().name().getString())) {
            failures.add(id + ": custom name is not shown in the pattern access terminal");
        }
        CompoundTag saved = tile.saveWithFullMetadata(registries);
        ItemStack drop = Block.getDrops(tile.getBlockState(), helper.getLevel(), tile.getBlockPos(), tile).stream()
                .filter(stack -> stack.is(block.asItem())).findFirst().orElse(ItemStack.EMPTY);

        helper.setBlock(MACHINE, Blocks.AIR);
        if (machine.getMainNode().getNode() != null) {
            failures.add(id + ": grid node survived the block");
        }
        helper.setBlock(MACHINE, block);
        TileEntityMekanism restoredTile = tile(helper);
        restoredTile.loadWithComponents(saved, registries);
        MeAeMachine restored = (MeAeMachine) restoredTile;
        if (!ItemStack.matches(restored.getPatternSlots().getFirst().getStack(), pattern)) {
            failures.add(id + ": pattern was lost");
        }
        if (restored.getAeOutputMode() != AeOutputMode.NONE) {
            failures.add(id + ": output mode was lost");
        }
        if (!"lifecycle".equals(restored.getCustomPatternTerminalName()) || restored.isVisibleInTerminal()) {
            failures.add(id + ": terminal settings were lost");
        }
        if (restored.getPassiveCraftingSettings().intervalTicks() != 77
                || restored.getPassiveCraftingSettings().multiplier() != 5) {
            failures.add(id + ": passive crafting settings were lost");
        }
        if (restored.isSmartPatternMultiplicationEnabled() != smart) {
            failures.add(id + ": smart multiplication setting was lost");
        }
        CompoundTag again = restoredTile.saveWithFullMetadata(registries);
        if (!saved.equals(again)) {
            Set<String> keys = new TreeSet<>(saved.getAllKeys());
            keys.addAll(again.getAllKeys());
            List<String> different = keys.stream().filter(key -> !Objects.equals(saved.get(key), again.get(key)))
                    .map(key -> key + " " + saved.get(key) + " -> " + again.get(key)).toList();
            failures.add(id + ": saved data changed in " + different);
        }
        checkOldData(helper, block, id, saved, drop, pattern, failures);
    }

    /** Up to 3.1.0 some machines wrote empty pattern tags beside the real patterns in Mekanism's list. */
    private static void checkOldData(GameTestHelper helper, Block block, String id, CompoundTag saved, ItemStack drop,
            ItemStack pattern, List<String> failures) {
        var registries = helper.getLevel().registryAccess();
        CompoundTag oldSave = saved.copy();
        oldSave.put("MePatternSlot0", new CompoundTag());
        helper.setBlock(MACHINE, Blocks.AIR);
        helper.setBlock(MACHINE, block);
        tile(helper).loadWithComponents(oldSave, registries);
        if (!ItemStack.matches(((MeAeMachine) tile(helper)).getPatternSlots().getFirst().getStack(), pattern)) {
            failures.add(id + ": pattern from an old save was deleted");
        }

        CompoundTag data = drop.getOrDefault(DataComponents.BLOCK_ENTITY_DATA, CustomData.EMPTY).copyTag();
        for (String part : List.of("PatternSlots", "MeState")) {
            data.getCompound("MekEnergistics").getCompound(part).put("MePatternSlot0", new CompoundTag());
        }
        drop.set(DataComponents.BLOCK_ENTITY_DATA, CustomData.of(data));
        helper.setBlock(MACHINE, Blocks.AIR);
        helper.setBlock(MACHINE, block);
        tile(helper).applyComponentsFromItemStack(drop);
        MePatternSlotTransfer.loadFromItemStack(tile(helper), registries, drop);
        if (!ItemStack.matches(((MeAeMachine) tile(helper)).getPatternSlots().getFirst().getStack(), pattern)) {
            failures.add(id + ": pattern from an old item was deleted");
        }
    }

    /** Mekanism stores slot numbers in a byte, so slot 256 used to come back as slot 0. */
    @GameTest(template = "empty_3x3x3")
    public static void manyPatternPagesDoNotDuplicatePatterns(GameTestHelper helper) throws ReflectiveOperationException {
        var field = MekEnergisticsConfig.class.getDeclaredField("patternPages");
        field.setAccessible(true);
        var pages = (ModConfigSpec.IntValue) field.get(null);
        int configured = pages.get();
        try {
            pages.set(16);
            // Values that need a world restart keep their cached value otherwise.
            pages.clearCache();
            Block block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse("mekenergistics:me_enrichment_chamber"));
            helper.setBlock(MACHINE, block);
            var registries = helper.getLevel().registryAccess();
            ItemStack pattern = PatternDetailsHelper.encodeProcessingPattern(
                    List.of(new GenericStack(AEItemKey.of(Items.IRON_ORE), 1)),
                    List.of(new GenericStack(AEItemKey.of(Items.IRON_INGOT), 1)));
            for (int index = 0; index < 576; index++) {
                ((MeAeMachine) tile(helper)).getPatternSlots().get(index).setStack(pattern.copy());
            }
            for (int index = 0; index < 576; index++) {
                if (index % 100 != 99) ((MeAeMachine) tile(helper)).getPatternSlots().get(index).setEmpty();
            }
            int machineSlots = tile(helper).getInventorySlots(null).size() - 576;
            for (int index = 256 - machineSlots; index < 256; index++) {
                ((MeAeMachine) tile(helper)).getPatternSlots().get(index).setStack(pattern.copy());
            }
            long expected = filledSlots(helper);
            CompoundTag saved = tile(helper).saveWithFullMetadata(registries);
            // Evolved Mekanism, present here, stores an int. Plain Mekanism truncates it to a byte.
            for (var item : saved.getList("items", CompoundTag.TAG_COMPOUND)) {
                ((CompoundTag) item).putByte("slot", (byte) ((CompoundTag) item).getInt("slot"));
            }
            helper.setBlock(MACHINE, Blocks.AIR);
            helper.setBlock(MACHINE, block);
            tile(helper).loadWithComponents(saved, registries);
            helper.assertTrue(filledSlots(helper) == expected,
                    "expected " + expected + " patterns, found " + filledSlots(helper));
        } finally {
            pages.set(configured);
            pages.clearCache();
        }
        helper.succeed();
    }

    private static long filledSlots(GameTestHelper helper) {
        return tile(helper).getInventorySlots(null).stream().filter(slot -> !slot.isEmpty()).count();
    }

    private static TileEntityMekanism tile(GameTestHelper helper) {
        return helper.getBlockEntity(MACHINE);
    }
}
