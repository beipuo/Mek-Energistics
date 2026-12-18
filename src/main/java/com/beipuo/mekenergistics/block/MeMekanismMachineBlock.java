package com.beipuo.mekenergistics.block;

import com.beipuo.mekenergistics.blockentity.api.MeAeMachine;
import com.beipuo.mekenergistics.blockentity.support.MeMemoryCardSettings;
import com.beipuo.mekenergistics.blockentity.support.MeOwnerHelper;
import com.beipuo.mekenergistics.blockentity.support.MePatternSlotTransfer;
import com.beipuo.mekenergistics.common.MeLangEntry;
import com.beipuo.mekenergistics.common.machine.MeMekanismMachine;
import com.beipuo.mekenergistics.compat.extendedae.ExtendedAeRenamerCompat;
import com.beipuo.mekenergistics.compat.OptionalCompatClasses;
import com.beipuo.mekenergistics.compat.provider.CompatMachineProviders;
import com.beipuo.mekenergistics.item.MeInstallerUpgradeHandler;
import com.beipuo.mekenergistics.item.MeTierInstallerItem;
import com.beipuo.mekenergistics.registry.ModBlockTypes;
import com.beipuo.mekenergistics.registry.ModMenuTypes;
import appeng.core.definitions.AEItems;
import appeng.menu.MenuOpener;
import appeng.menu.implementations.QuartzKnifeMenu;
import appeng.menu.locator.MenuLocators;
import java.util.ArrayList;
import java.util.List;
import mekanism.api.text.ILangEntry;
import mekanism.api.security.IBlockSecurityUtils;
import mekanism.api.text.TextComponentUtil;
import mekanism.common.block.attribute.Attribute;
import mekanism.common.block.attribute.AttributeCustomShape;
import mekanism.common.block.attribute.AttributeGui;
import mekanism.common.block.attribute.AttributeHasBounding;
import mekanism.common.block.attribute.AttributeState;
import mekanism.common.block.attribute.AttributeStateFacing;
import mekanism.common.block.attribute.Attributes;
import mekanism.common.block.interfaces.IHasTileEntity;
import mekanism.common.block.interfaces.IHasDescription;
import mekanism.common.block.interfaces.ITypeBlock;
import mekanism.common.capabilities.Capabilities;
import mekanism.common.content.blocktype.BlockType;
import mekanism.common.content.blocktype.BlockTypeTile;
import mekanism.common.item.ItemConfigurationCard;
import mekanism.common.item.ItemConfigurator;
import mekanism.common.resource.BlockResourceInfo;
import mekanism.common.registration.impl.TileEntityTypeRegistryObject;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.base.TileEntityUpdateable;
import mekanism.common.tile.interfaces.ITileRadioactive;
import mekanism.common.util.MekanismUtils;
import mekanism.common.util.WorldUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TextColor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

public class MeMekanismMachineBlock extends Block implements IHasDescription, ITypeBlock, IHasTileEntity<TileEntityMekanism> {
    private static final List<AttributeState> STATE_ATTRIBUTES = List.of(new AttributeStateFacing(), (AttributeState) Attributes.ACTIVE);
    private final MeMekanismMachine machine;

    public MeMekanismMachineBlock(MeMekanismMachine machine) {
        super(properties(machine));
        this.machine = machine;
        this.registerDefaultState(STATE_ATTRIBUTES.stream()
                .reduce(this.stateDefinition.any(), (state, attribute) -> attribute.getDefaultState(state), (left, right) -> right));
    }

    private static BlockBehaviour.Properties properties(MeMekanismMachine machine) {
        BlockBehaviour.Properties properties = BlockBehaviour.Properties.of()
                .strength(3.5F, 16.0F)
                .requiresCorrectToolForDrops()
                .mapColor(machine == MeMekanismMachine.LARGE_SOLAR_NEUTRON_ACTIVATOR
                        ? MapColor.COLOR_BLUE
                        : machine == MeMekanismMachine.LARGE_ANTIPROTONIC_NUCLEOSYNTHESIZER
                                ? MapColor.METAL
                                : BlockResourceInfo.STEEL.getMapColor());
        BlockTypeTile<? extends TileEntityMekanism> blockType = ModBlockTypes.getMachineBlockType(machine);
        if (blockType != null) {
            for (Attribute attribute : blockType.getAll()) {
                attribute.adjustProperties(properties);
            }
        }
        if (machine == MeMekanismMachine.NUTRITIONAL_LIQUIFIER
                || blockType != null && blockType.has(AttributeCustomShape.class)) {
            properties.noOcclusion();
        }
        return properties;
    }

    public MeMekanismMachine getMachine() {
        return this.machine;
    }

    @Override
    public BlockType getType() {
        return ModBlockTypes.getMachineBlockType(this.machine);
    }

    @Override
    public ILangEntry getDescription() {
        return MeLangEntry.of(this.machine.descriptionKey());
    }

    @Override
    public MutableComponent getName() {
        TextColor color = this.machine.nameColor();
        return color == null ? super.getName() : TextComponentUtil.build(color, super.getName());
    }

    @Override
    public TileEntityTypeRegistryObject<? extends TileEntityMekanism> getTileType() {
        return ModBlockTypes.getMachineBlockType(this.machine).getTileType();
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return this.defaultBlockState().setValue(
                BlockStateProperties.HORIZONTAL_FACING,
                context.getHorizontalDirection().getOpposite());
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        List<Property<?>> properties = new ArrayList<>();
        STATE_ATTRIBUTES.forEach(attribute -> attribute.fillBlockStateContainer(this, properties));
        properties.forEach(builder::add);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        AttributeCustomShape customShape = Attribute.get(state, AttributeCustomShape.class);
        if (customShape != null) {
            VoxelShape[] bounds = customShape.bounds();
            if (bounds.length == 1) {
                return bounds[0];
            }
            AttributeStateFacing attr = Attribute.get(state, AttributeStateFacing.class);
            int index = attr == null ? 0 : attr.getDirection(state).ordinal() - (attr.getFacingProperty() == BlockStateProperties.FACING ? 0 : 2);
            return bounds[index];
        }
        return super.getShape(state, level, pos, context);
    }

    @Override
    protected VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) {
        return getShape(state, level, pos, CollisionContext.empty());
    }

    @Override
    protected boolean isPathfindable(BlockState state, PathComputationType pathComputationType) {
        return !Attribute.has(state, AttributeCustomShape.class) && super.isPathfindable(state, pathComputationType);
    }

    @Override
    public BlockState rotate(BlockState state, LevelAccessor level, BlockPos pos, Rotation rotation) {
        return AttributeStateFacing.rotate(state, level, pos, rotation);
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return AttributeStateFacing.rotate(state, rotation);
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return AttributeStateFacing.mirror(state, mirror);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        if (level.getBlockEntity(pos) instanceof TileEntityMekanism tile) {
            if (level.isClientSide) {
                return Attribute.has(this, AttributeGui.class) ? InteractionResult.SUCCESS : InteractionResult.PASS;
            }
            return openMachineGui(tile, player);
        }
        return InteractionResult.PASS;
    }

    private InteractionResult openMachineGui(TileEntityMekanism tile, Player player) {
        if (!tile.hasGui() || player.isShiftKeyDown()) {
            return InteractionResult.PASS;
        }
        if (tile.hasSecurity()
                && !IBlockSecurityUtils.INSTANCE.canAccessOrDisplayError(player, player.level(), tile.getBlockPos(), tile)) {
            return InteractionResult.FAIL;
        }
        ItemStack stack = player.getMainHandItem();
        if (tile.isDirectional() && !stack.isEmpty() && stack.getItem() instanceof ItemConfigurator configurator
                && configurator.getMode(stack) == ItemConfigurator.ConfiguratorMode.ROTATE) {
            return InteractionResult.PASS;
        }
        if (!stack.isEmpty() && stack.getItem() instanceof ItemConfigurationCard
                && WorldUtils.getCapability(tile.getLevel(), Capabilities.CONFIG_CARD, tile.getBlockPos(), null, tile, null) != null) {
            return InteractionResult.PASS;
        }

        var menuProvider = ModMenuTypes.getMachineContainer(this.machine).getProvider(tile.getDisplayName(), tile, true);
        if (menuProvider == null) {
            return InteractionResult.PASS;
        }
        player.openMenu(menuProvider, buffer -> {
            buffer.writeBlockPos(tile.getBlockPos());
            tile.encodeExtraContainerData(buffer);
        });
        return InteractionResult.CONSUME;
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hitResult) {
        if (stack.isEmpty()) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (isQuartzCuttingKnife(stack)) {
            return quartzCuttingKnifeInteraction(level, pos, player, hand, hitResult);
        }
        BlockEntity tile = level.getBlockEntity(pos);
        if (!(tile instanceof TileEntityMekanism mekanismTile)) {
            return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        }
        ItemInteractionResult memoryCardResult = MeMemoryCardSettings.use(stack, level, player, tile);
        if (memoryCardResult.consumesAction()) {
            return memoryCardResult;
        }
        if (!player.isShiftKeyDown() && isInstaller(stack)) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (level.isClientSide) {
            return genericClientActivated(stack, tile);
        }
        if (player.isShiftKeyDown()) {
            ItemInteractionResult installerResult = MeInstallerUpgradeHandler.tryUpgrade(stack, state, level, pos, player);
            if (installerResult.consumesAction()) {
                return installerResult;
            }
        }
        boolean shouldDropPatterns = shouldDropPatternsBeforeDismantle(stack, state, player, level, pos, mekanismTile);
        if (shouldDropPatterns) {
            MePatternSlotTransfer.dropAndClear(level, pos, mekanismTile);
        }
        ItemInteractionResult wrenchResult = mekanismTile.tryWrench(state, player, stack).getInteractionResult();
        if (wrenchResult.consumesAction()) {
            return wrenchResult;
        }
        return wrenchResult;
    }

    private static ItemInteractionResult genericClientActivated(ItemStack stack, BlockEntity tile) {
        if (MekanismUtils.canUseAsWrench(stack)) {
            if (tile instanceof ITileRadioactive radioactiveTile && radioactiveTile.getRadiationScale() > 0) {
                return ItemInteractionResult.FAIL;
            }
            return ItemInteractionResult.SUCCESS;
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    private static boolean isInstaller(ItemStack stack) {
        return stack.getItem() instanceof MeTierInstallerItem || CompatMachineProviders.isInstaller(stack);
    }

    private static boolean isQuartzCuttingKnife(ItemStack stack) {
        return stack.is(AEItems.CERTUS_QUARTZ_KNIFE.asItem()) || stack.is(AEItems.NETHER_QUARTZ_KNIFE.asItem());
    }

    private static ItemInteractionResult quartzCuttingKnifeInteraction(Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hitResult) {
        if (OptionalCompatClasses.hasExtendedAe() && !player.isShiftKeyDown()) {
            if (level.isClientSide) {
                return ItemInteractionResult.SUCCESS;
            }
            BlockEntity tile = level.getBlockEntity(pos);
            if (tile instanceof TileEntityMekanism mekanismTile && ExtendedAeRenamerCompat.openRenamer(player, mekanismTile)) {
                return ItemInteractionResult.CONSUME;
            }
            return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        }
        if (level.isClientSide) {
            return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        }
        MenuOpener.open(QuartzKnifeMenu.TYPE, player, MenuLocators.forItemUseContext(new UseOnContext(player, hand, hitResult)));
        return ItemInteractionResult.CONSUME;
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        List<ItemStack> drops = super.getDrops(state, params);
        BlockEntity tile = params.getOptionalParameter(LootContextParams.BLOCK_ENTITY);
        if (tile instanceof TileEntityUpdateable updateable) {
            for (ItemStack drop : drops) {
                if (drop.is(this.asItem())) {
                    drop.applyComponents(updateable.collectComponents());
                    if (tile instanceof TileEntityMekanism mekanismTile && mekanismTile.getCustomName() != null) {
                        drop.set(DataComponents.CUSTOM_NAME, mekanismTile.getCustomName());
                    }
                    MePatternSlotTransfer.saveToItemStack(tile, params.getLevel().registryAccess(), drop);
                }
            }
        }
        return drops;
    }

    private static boolean shouldDropPatternsBeforeDismantle(ItemStack stack, BlockState state, Player player, Level level, BlockPos pos, TileEntityMekanism tile) {
        return player.isShiftKeyDown()
                && canDismantle(stack)
                && tile.getRadiationScale() <= 0
                && IBlockSecurityUtils.INSTANCE.canAccess(player, level, pos, state, tile);
    }

    private static boolean canDismantle(ItemStack stack) {
        return MekanismUtils.canUseAsWrench(stack);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        AttributeHasBounding hasBounding = Attribute.get(state, AttributeHasBounding.class);
        if (hasBounding != null) {
            hasBounding.placeBoundingBlocks(level, pos, state);
        }
        BlockEntity tile = level.getBlockEntity(pos);
        if (tile instanceof TileEntityUpdateable updateable) {
            updateable.onAdded();
        }
        if (tile != null) {
            MePatternSlotTransfer.loadFromItemStack(tile, level.registryAccess(), stack);
        }
        if (!level.isClientSide && placer instanceof ServerPlayer player) {
            if (tile instanceof MeAeMachine machineBlockEntity) {
                machineBlockEntity.setOwner(player);
            } else if (tile instanceof TileEntityMekanism mekanismTile) {
                MeOwnerHelper.claimMekanismOwnerIfMissing(mekanismTile, player);
            }
        }
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighborBlock,
            BlockPos neighborPos, boolean isMoving) {
        super.neighborChanged(state, level, pos, neighborBlock, neighborPos, isMoving);
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof TileEntityMekanism tile) {
            tile.onNeighborChange(neighborBlock, neighborPos);
        }
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return Attribute.has(state, Attributes.AttributeComparator.class);
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof TileEntityMekanism tile && tile.supportsComparator()
                ? tile.getCurrentRedstoneLevel() : 0;
    }

    @Override
    protected float getDestroyProgress(BlockState state, Player player, BlockGetter getter, BlockPos pos) {
        BlockEntity tile = getter.getBlockEntity(pos);
        Level level = tile != null && tile.getLevel() != null ? tile.getLevel() : player.level();
        if (!IBlockSecurityUtils.INSTANCE.canAccess(player, level, pos, state, tile)) {
            return 0;
        }
        float progress = super.getDestroyProgress(state, player, getter, pos);
        return tile instanceof ITileRadioactive radioactive && radioactive.getRadiationScale() > 0
                ? progress / 5 : progress;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean isMoving) {
        if (!state.is(newState.getBlock())) {
            AttributeHasBounding hasBounding = Attribute.get(state, AttributeHasBounding.class);
            if (hasBounding != null) {
                hasBounding.removeBoundingBlocks(level, pos, state);
            }
            // Releases stored radioactive chemicals, which dropped items never carry.
            if (level.getBlockEntity(pos) instanceof TileEntityUpdateable tile) {
                tile.blockRemoved();
            }
        }
        super.onRemove(state, level, pos, newState, isMoving);
    }
}
