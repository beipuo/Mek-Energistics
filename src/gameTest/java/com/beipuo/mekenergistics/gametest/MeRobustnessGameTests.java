package com.beipuo.mekenergistics.gametest;

import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import appeng.core.definitions.AEBlocks;
import com.beipuo.mekenergistics.MekEnergistics;
import com.beipuo.mekenergistics.blockentity.api.AeOutputMode;
import com.beipuo.mekenergistics.blockentity.api.MeAeMachine;
import com.beipuo.mekenergistics.blockentity.support.MePatternSlotTransfer;
import com.beipuo.mekenergistics.crafting.MeInstallationRecipe;
import com.beipuo.mekenergistics.item.MeTierInstallerItem;
import com.beipuo.mekenergistics.registry.ModBlocks;
import com.beipuo.mekenergistics.upgrade.MeUpgradeStateOwner;
import com.beipuo.mekenergistics.upgrade.MeUpgradeType;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import mekanism.api.Action;
import mekanism.api.SerializationConstants;
import mekanism.api.inventory.IInventorySlot;
import mekanism.api.security.SecurityMode;
import mekanism.common.attachments.containers.item.AttachedItems;
import mekanism.common.inventory.slot.InputInventorySlot;
import mekanism.common.registries.MekanismChemicals;
import mekanism.common.registries.MekanismDataComponents;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.interfaces.IRedstoneControl.RedstoneControl;
import mekanism.common.tile.machine.TileEntityRotaryCondensentrator;
import mekanism.common.util.NBTUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.DirectionalPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Regression tests for block behaviour, state retention and stuck queues. */
@GameTestHolder(MekEnergistics.MODID)
@PrefixGameTestTemplate(false)
public final class MeRobustnessGameTests {
    private static final BlockPos MACHINE = new BlockPos(1, 1, 1);
    private static final BlockPos NEIGHBOR = new BlockPos(1, 1, 0);
    private static final String ME_CHAMBER = "mekenergistics:me_enrichment_chamber";

    // ---- tier upgrades (#32)

    @GameTest(template = "empty_3x3x3", timeoutTicks = 60)
    public static void crystallizingUpgradeKeepsMeState(GameTestHelper helper) {
        tierUpgradeKeepsMeState(helper, "crystallizing");
    }

    @GameTest(template = "empty_3x3x3", timeoutTicks = 60)
    public static void centrifugingUpgradeKeepsMeState(GameTestHelper helper) {
        tierUpgradeKeepsMeState(helper, "centrifuging");
    }

    @GameTest(template = "empty_3x3x3", timeoutTicks = 60)
    public static void dissolvingUpgradeKeepsMeState(GameTestHelper helper) {
        tierUpgradeKeepsMeState(helper, "dissolving");
    }

    @GameTest(template = "empty_3x3x3", timeoutTicks = 60)
    public static void washingUpgradeKeepsMeState(GameTestHelper helper) {
        tierUpgradeKeepsMeState(helper, "washing");
    }

    @GameTest(template = "empty_3x3x3", timeoutTicks = 60)
    public static void liquifyingUpgradeKeepsMeState(GameTestHelper helper) {
        tierUpgradeKeepsMeState(helper, "liquifying");
    }

    @GameTest(template = "empty_3x3x3", timeoutTicks = 60)
    public static void reactingUpgradeKeepsMeState(GameTestHelper helper) {
        tierUpgradeKeepsMeState(helper, "pressurised_reacting");
    }

    private static void tierUpgradeKeepsMeState(GameTestHelper helper, String type) {
        place(helper, "mekanism_extras:absolute_" + type + "_factory");
        ItemStack pattern = pattern(Items.IRON_ORE, Items.IRON_INGOT);
        helper.startSequence().thenExecuteAfter(1, () -> {
            install(helper);
            machine(helper).getPatternSlots().getFirst().setStack(pattern.copy());
            machine(helper).setAeOutputMode(AeOutputMode.NONE);
            var player = helper.makeMockPlayer(GameType.SURVIVAL);
            player.setShiftKeyDown(true);
            BlockPos pos = helper.absolutePos(MACHINE);
            ItemStack installer = new ItemStack(item("mekanism_extras:supreme_tier_installer"));
            helper.assertTrue(installer.getItem().useOn(new UseOnContext(helper.getLevel(), player, InteractionHand.MAIN_HAND,
                    installer, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false))).consumesAction(),
                    "installer failed");
        }).thenExecuteAfter(2, () -> {
            helper.assertTrue(BuiltInRegistries.BLOCK.getKey(helper.getBlockState(MACHINE).getBlock()).getPath()
                    .equals("supreme_" + type + "_factory"), "machine was not upgraded");
            helper.assertTrue(ItemStack.matches(machine(helper).getPatternSlots().getFirst().getStack(), pattern),
                    "pattern was lost");
            helper.assertTrue(machine(helper).getAeOutputMode() == AeOutputMode.NONE, "output mode was lost");
        }).thenSucceed();
    }

    // ---- stuck queue (#29, #35)

    @GameTest(template = "empty_3x3x3", timeoutTicks = 320)
    public static void emptyMachineReleasesInputsItCannotAccept(GameTestHelper helper) {
        place(helper, ME_CHAMBER);
        helper.setBlock(NEIGHBOR, AEBlocks.CREATIVE_ENERGY_CELL.block());
        helper.startSequence().thenExecuteAfter(20, () -> {
            loadQueue(helper, 100_000);
            helper.assertTrue(machine(helper).getRecipeAeSupport().isPatternBusy(), "queue was not restored");
        }).thenExecuteAfter(100, () -> helper.assertTrue(queued(helper) == 1, "inputs were released too early"))
                .thenExecuteAfter(140, () -> {
                    helper.assertTrue(queued(helper) == 0, "the stuck request still blocks the machine");
                    CompoundTag saved = new CompoundTag();
                    machine(helper).getRecipeAeSupport().saveSlots(saved, helper.getLevel().registryAccess());
                    ListTag refunds = saved.getList("SmartPatternRefunds", Tag.TAG_COMPOUND);
                    helper.assertTrue(refunds.size() == 1 && refunds.getCompound(0).getString("Amount").equals("300000"),
                            "released inputs are not owed to the network: " + refunds);
                }).thenSucceed();
    }

    @GameTest(template = "empty_3x3x3", timeoutTicks = 320)
    public static void modeSwitchDoesNotReleaseInputsBehindLeftovers(GameTestHelper helper) {
        place(helper, "mekenergistics:me_metallurgic_infuser");
        helper.setBlock(NEIGHBOR, AEBlocks.CREATIVE_ENERGY_CELL.block());
        helper.startSequence().thenExecuteAfter(20, () -> {
            tile(helper).getInventorySlots(null).stream().filter(InputInventorySlot.class::isInstance)
                    .findFirst().orElseThrow().setStack(new ItemStack(Items.IRON_INGOT));
            machine(helper).setAeOutputMode(AeOutputMode.CHEMICALS);
            loadQueue(helper, 8);
            machine(helper).setAeOutputMode(AeOutputMode.CHEMICALS);
        }).thenExecuteAfter(240, () -> helper.assertTrue(queued(helper) == 1,
                "queued inputs were released while the machine still held an input")).thenSucceed();
    }

    private static void loadQueue(GameTestHelper helper, long amount) {
        var registries = helper.getLevel().registryAccess();
        CompoundTag input = new CompoundTag();
        input.put("Input", GenericStack.writeTag(registries, new GenericStack(AEItemKey.of(Items.IRON_ORE), amount)));
        ListTag inputs = new ListTag();
        inputs.add(input);
        CompoundTag entry = new CompoundTag();
        entry.putLong("Remaining", 3);
        entry.put("Definition", GenericStack.writeTag(registries, new GenericStack(AEItemKey.of(Items.IRON_INGOT), 1)));
        entry.put("Inputs", inputs);
        ListTag pending = new ListTag();
        pending.add(entry);
        CompoundTag saved = new CompoundTag();
        var support = machine(helper).getRecipeAeSupport();
        support.save(saved, registries);
        support.saveSlots(saved, registries);
        saved.put("SmartPatternMultiplicationPending", pending);
        support.load(saved, registries);
        support.loadSlots(saved, registries);
    }

    private static int queued(GameTestHelper helper) {
        CompoundTag saved = new CompoundTag();
        machine(helper).getRecipeAeSupport().saveSlots(saved, helper.getLevel().registryAccess());
        return saved.getList("SmartPatternMultiplicationPending", Tag.TAG_COMPOUND).size();
    }

    // ---- breaking and placing

    @GameTest(template = "empty_3x3x3", timeoutTicks = 60)
    public static void upgradedMachineItemKeepsMeState(GameTestHelper helper) {
        place(helper, "mekanism:enrichment_chamber");
        ItemStack pattern = pattern(Items.IRON_ORE, Items.IRON_INGOT);
        helper.startSequence().thenExecuteAfter(1, () -> {
            install(helper);
            machine(helper).getPatternSlots().getFirst().setStack(pattern.copy());
            machine(helper).setAeOutputMode(AeOutputMode.NONE);
            loadQueue(helper, 8);
            machine(helper).setAeOutputMode(AeOutputMode.NONE);
            helper.assertTrue(queued(helper) == 1, "queue was not restored");
            ItemStack drop = dropOf(helper);
            breakAndPlace(helper, drop);
        }).thenExecute(() -> {
            helper.assertTrue(((MeUpgradeStateOwner) tile(helper)).getMeUpgradeContainer()
                    .isInstalled(MeUpgradeType.PATTERN_PROVIDER), "upgrade card was lost");
            helper.assertTrue(queued(helper) == 1, "queued inputs were deleted with the block");
            helper.assertTrue(machine(helper).getAeOutputMode() == AeOutputMode.NONE, "output mode was lost");
            helper.assertTrue(machine(helper).getPatternSlots().stream().filter(slot -> !slot.isEmpty()).count() == 1,
                    "patterns were lost or duplicated");
        }).thenSucceed();
    }

    @GameTest(template = "empty_3x3x3", timeoutTicks = 60)
    public static void changedPatternPageCountKeepsMachineInventory(GameTestHelper helper) {
        place(helper, ME_CHAMBER);
        helper.startSequence().thenExecuteAfter(1, () -> {
            machineSlot(helper).setStack(new ItemStack(Items.IRON_ORE, 7));
            ItemStack drop = dropOf(helper);
            AttachedItems stored = drop.get(MekanismDataComponents.ATTACHED_ITEMS);
            helper.assertTrue(stored != null, "drop carries no inventory");
            // As if the item had been broken while one more pattern page was configured.
            List<ItemStack> resized = new ArrayList<>(stored.containers());
            for (int i = 0; i < 36; i++) resized.add(ItemStack.EMPTY);
            drop.set(MekanismDataComponents.ATTACHED_ITEMS, new AttachedItems(resized));
            breakAndPlace(helper, drop);
            helper.assertTrue(machineSlot(helper).getStack().is(Items.IRON_ORE) && machineSlot(helper).getCount() == 7,
                    "machine inventory was wiped");
        }).thenSucceed();
    }

    private static ItemStack dropOf(GameTestHelper helper) {
        Item self = helper.getBlockState(MACHINE).getBlock().asItem();
        return Block.getDrops(helper.getBlockState(MACHINE), (ServerLevel) helper.getLevel(), helper.absolutePos(MACHINE),
                        tile(helper), null, new ItemStack(Items.NETHERITE_PICKAXE)).stream()
                .filter(stack -> stack.is(self)).findFirst().orElseThrow();
    }

    private static void breakAndPlace(GameTestHelper helper, ItemStack drop) {
        helper.setBlock(MACHINE, Blocks.AIR);
        helper.setBlock(MACHINE.below(), Blocks.STONE);
        // Placed without a player: Mekanism resolves an owner through a profile cache that test servers lack.
        var context = new DirectionalPlaceContext(helper.getLevel(), helper.absolutePos(MACHINE), Direction.DOWN, drop, Direction.UP);
        helper.assertTrue(((BlockItem) drop.getItem()).place(context).consumesAction(), "machine could not be placed again");
    }

    @GameTest(template = "empty_3x3x3", timeoutTicks = 60)
    public static void installerRefusesSmallRadioactiveAmounts(GameTestHelper helper) {
        place(helper, "mekanism:isotopic_centrifuge");
        var before = helper.getBlockState(MACHINE).getBlock();
        tile(helper).getChemicalTanks(null).getFirst().setStack(MekanismChemicals.NUCLEAR_WASTE.asStack(10));
        helper.assertTrue(tile(helper).getRadiationScale() == 0, "test needs an amount the radiation scale ignores");
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        player.setShiftKeyDown(true);
        ItemStack installer = new ItemStack(item("mekenergistics:me_factory_installer"));
        MeTierInstallerItem.tryInstall(installer, helper.getLevel(), helper.absolutePos(MACHINE),
                player);
        helper.assertTrue(helper.getBlockState(MACHINE).getBlock() == before, "radioactive machine was replaced");
        tile(helper).getChemicalTanks(null).getFirst().setEmpty();
        MeTierInstallerItem.tryInstall(installer, helper.getLevel(), helper.absolutePos(MACHINE),
                player);
        helper.assertTrue(helper.getBlockState(MACHINE).getBlock() != before, "empty machine was not upgraded");
        helper.succeed();
    }

    /** The crafting grid upgrade must keep what the in-world upgrade keeps. */
    @GameTest(template = "empty_3x3x3", timeoutTicks = 60)
    public static void craftedUpgradeKeepsMachineContents(GameTestHelper helper) {
        place(helper, "mekanism:enrichment_chamber");
        ItemStack pattern = pattern(Items.IRON_ORE, Items.IRON_INGOT);
        helper.startSequence().thenExecuteAfter(1, () -> {
            install(helper);
            machineSlot(helper).setStack(new ItemStack(Items.IRON_ORE, 7));
            tile(helper).getEnergyContainers(null).getFirst().setEnergy(1_234);
            machine(helper).getPatternSlots().getFirst().setStack(pattern.copy());
            loadQueue(helper, 8);
            machine(helper).setAeOutputMode(AeOutputMode.NONE);
            ItemStack crafted = craftUpgrade(helper, dropOf(helper));
            helper.assertTrue(crafted.is(item(ME_CHAMBER)), "wrong result " + crafted);
            breakAndPlace(helper, crafted);
            helper.assertTrue(machineSlot(helper).getStack().is(Items.IRON_ORE) && machineSlot(helper).getCount() == 7,
                    "machine inventory was lost");
            helper.assertTrue(tile(helper).getEnergyContainers(null).getFirst().getEnergy() == 1_234, "energy was lost");
            helper.assertTrue(queued(helper) == 1, "queued inputs were lost");
            helper.assertTrue(machine(helper).getAeOutputMode() == AeOutputMode.NONE, "output mode was lost");
            helper.assertTrue(machine(helper).getPatternSlots().stream().filter(slot -> !slot.isEmpty()).count() == 1
                    && ItemStack.matches(machine(helper).getPatternSlots().getFirst().getStack(), pattern),
                    "patterns were lost or duplicated");
        }).thenSucceed();
    }

    @GameTest(template = "empty_3x3x3", timeoutTicks = 60)
    public static void craftedUpgradeKeepsPlainMachineContents(GameTestHelper helper) {
        place(helper, "mekanism:enrichment_chamber");
        helper.startSequence().thenExecuteAfter(1, () -> {
            machineSlot(helper).setStack(new ItemStack(Items.IRON_ORE, 7));
            breakAndPlace(helper, craftUpgrade(helper, dropOf(helper)));
            helper.assertTrue(machineSlot(helper).getStack().is(Items.IRON_ORE) && machineSlot(helper).getCount() == 7,
                    "machine inventory was lost");
        }).thenSucceed();
    }

    /** Every available ME machine needs an installation recipe that still survives the network codec. */
    @GameTest(template = "empty_3x3x3")
    public static void everyMachineHasAnInstallationRecipe(GameTestHelper helper) {
        var registries = helper.getLevel().registryAccess();
        var recipes = helper.getLevel().getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING).stream()
                .filter(holder -> holder.value() instanceof MeInstallationRecipe).toList();
        List<String> missing = new ArrayList<>();
        for (var holder : ModBlocks.getMachineBlocks()) {
            if (recipes.stream().noneMatch(recipe -> recipe.value().getResultItem(registries).is(holder.get().asItem()))) {
                missing.add(holder.getId().getPath());
            }
        }
        helper.assertTrue(missing.isEmpty(), "no recipe for " + missing);
        for (var recipe : recipes) {
            var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), registries);
            Recipe.STREAM_CODEC.encode(buffer, recipe.value());
            Recipe<?> decoded = Recipe.STREAM_CODEC.decode(buffer);
            helper.assertTrue(decoded instanceof MeInstallationRecipe && ItemStack.matches(
                    decoded.getResultItem(registries), recipe.value().getResultItem(registries)), recipe.id() + " changed");
        }
        helper.succeed();
    }

    private static ItemStack craftUpgrade(GameTestHelper helper, ItemStack machine) {
        CraftingInput input = CraftingInput.of(2, 1, List.of(machine, new ItemStack(item("mekenergistics:me_factory_installer"))));
        return helper.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, helper.getLevel())
                .orElseThrow().value().assemble(input, helper.getLevel().registryAccess());
    }

    // ---- block behaviour shared with Mekanism's own machines

    @GameTest(template = "empty_3x3x3", timeoutTicks = 60)
    public static void meMachineObeysRedstoneChanges(GameTestHelper helper) {
        place(helper, ME_CHAMBER);
        tile(helper).setControlType(RedstoneControl.HIGH);
        helper.assertTrue(!tile(helper).canFunction(), "machine runs without a signal");
        helper.startSequence().thenExecute(() -> helper.setBlock(NEIGHBOR, Blocks.REDSTONE_BLOCK))
                .thenExecuteAfter(2, () -> helper.assertTrue(tile(helper).canFunction(), "signal was not noticed"))
                .thenExecute(() -> helper.setBlock(NEIGHBOR, Blocks.AIR))
                .thenExecuteAfter(2, () -> helper.assertTrue(!tile(helper).canFunction(), "lost signal was not noticed"))
                .thenSucceed();
    }

    @GameTest(template = "empty_3x3x3", timeoutTicks = 60)
    public static void comparatorReadsMachineSlotsOnly(GameTestHelper helper) {
        place(helper, ME_CHAMBER);
        helper.startSequence().thenExecuteAfter(1, () -> {
            for (IInventorySlot slot : MePatternSlotTransfer.machineSlots(tile(helper), tile(helper).getInventorySlots(null))) {
                slot.setStack(new ItemStack(Items.IRON_ORE, 64));
                if (!slot.isEmpty()) break;
            }
        }).thenExecuteAfter(5, () -> {
            var state = helper.getBlockState(MACHINE);
            helper.assertTrue(state.hasAnalogOutputSignal(), "machine offers no comparator signal");
            int signal = state.getAnalogOutputSignal(helper.getLevel(), helper.absolutePos(MACHINE));
            helper.assertTrue(signal >= 4, "signal is diluted by the pattern slots: " + signal);
        }).thenSucceed();
    }

    @GameTest(template = "empty_3x3x3")
    public static void privateMachineCannotBeMinedByOthers(GameTestHelper helper) {
        place(helper, ME_CHAMBER);
        var player = helper.makeMockPlayer(GameType.SURVIVAL);
        BlockPos pos = helper.absolutePos(MACHINE);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.NETHERITE_PICKAXE));
        helper.assertTrue(helper.getBlockState(MACHINE).getDestroyProgress(player, helper.getLevel(), pos) > 0,
                "public machine cannot be mined");
        CompoundTag security = new CompoundTag();
        security.putUUID(SerializationConstants.OWNER_UUID, UUID.randomUUID());
        NBTUtils.writeEnum(security, SerializationConstants.SECURITY_MODE, SecurityMode.PRIVATE);
        tile(helper).getSecurity().deserialize(security, helper.getLevel().registryAccess());
        helper.assertTrue(helper.getBlockState(MACHINE).getDestroyProgress(player, helper.getLevel(), pos) == 0,
                "private machine can be mined by a stranger");
        helper.succeed();
    }

    // ---- pattern layouts

    @GameTest(template = "empty_3x3x3", timeoutTicks = 60)
    public static void rotaryLayoutFollowsConfigurationCard(GameTestHelper helper) {
        for (String id : new String[] {"mekenergistics:me_rotary_condensentrator", "mekanism:rotary_condensentrator"}) {
            place(helper, id);
            if (id.startsWith("mekanism:")) install(helper);
            var tile = (TileEntityRotaryCondensentrator) tile(helper);
            var support = machine(helper).getRecipeAeSupport();
            var registries = helper.getLevel().registryAccess();
            CompoundTag card = new CompoundTag();
            tile.writeSustainedData(registries, card);
            tile.gasTank.setStack(MekanismChemicals.STEAM.asStack(1_000));
            boolean before = support.hasPatternOutputBacklog(AeOutputMode.BOTH);
            tile.nextMode();
            helper.assertTrue(support.hasPatternOutputBacklog(AeOutputMode.BOTH) != before, id + " ignored the mode button");
            tile.readSustainedData(registries, card);
            helper.assertTrue(support.hasPatternOutputBacklog(AeOutputMode.BOTH) == before, id + " ignored the pasted mode");
            tile.gasTank.extract(1_000, Action.EXECUTE, mekanism.api.AutomationType.INTERNAL);
        }
        helper.succeed();
    }

    @GameTest(template = "empty_3x3x3", timeoutTicks = 60)
    public static void extrasTierAlloyingFactoryExposesBothSecondaryInputs(GameTestHelper helper) {
        place(helper, "emextras:absolute_alloying_factory");
        install(helper);
        helper.assertTrue(tile(helper) instanceof com.beipuo.mekenergistics.upgrade.EvolvedAlloyingFactoryUpgradeAccess access
                && access.mekenergistics$getSecondExtraSlot() != null, "second extra slot is not reachable");
        helper.succeed();
    }

    private static IInventorySlot machineSlot(GameTestHelper helper) {
        return tile(helper).getInventorySlots(null).getFirst();
    }

    private static void place(GameTestHelper helper, String id) {
        Block block = BuiltInRegistries.BLOCK.get(ResourceLocation.parse(id));
        helper.assertTrue(block != Blocks.AIR, "missing test block " + id);
        helper.setBlock(MACHINE, block);
    }

    private static Item item(String id) {
        Item item = BuiltInRegistries.ITEM.get(ResourceLocation.parse(id));
        if (item == Items.AIR) throw new IllegalArgumentException("missing test item " + id);
        return item;
    }

    private static void install(GameTestHelper helper) {
        helper.assertTrue(((MeUpgradeStateOwner) tile(helper)).getMeUpgradeContainer()
                .install(MeUpgradeType.PATTERN_PROVIDER).successful(), "provider installation failed");
    }

    private static ItemStack pattern(Item input, Item output) {
        return PatternDetailsHelper.encodeProcessingPattern(List.of(new GenericStack(AEItemKey.of(input), 1)),
                List.of(new GenericStack(AEItemKey.of(output), 1)));
    }

    private static TileEntityMekanism tile(GameTestHelper helper) {
        return (TileEntityMekanism) helper.getBlockEntity(MACHINE);
    }

    private static MeAeMachine machine(GameTestHelper helper) {
        return (MeAeMachine) tile(helper);
    }
}
