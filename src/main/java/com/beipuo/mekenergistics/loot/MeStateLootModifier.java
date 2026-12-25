package com.beipuo.mekenergistics.loot;

import com.beipuo.mekenergistics.blockentity.api.MeUpgradeableMachine;
import com.beipuo.mekenergistics.blockentity.support.MePatternSlotTransfer;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.Optional;
import mekanism.common.component.component.UpgradeAware;
import mekanism.common.registries.MekanismDataComponents;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.neoforge.common.loot.LootModifier;
import org.jetbrains.annotations.NotNull;

/**
 * Keeps the ME state of third-party machines that carry an ME upgrade on their dropped item. Their
 * loot tables copy only Mekanism's components, so queued inputs, stocked interface items, recovery
 * buffers and ME settings would be deleted with the block.
 */
public final class MeStateLootModifier extends LootModifier {
    public static final MapCodec<MeStateLootModifier> CODEC = RecordCodecBuilder.mapCodec(
            instance -> codecStart(instance).apply(instance, MeStateLootModifier::new));

    public MeStateLootModifier(Optional<Holder<LootItemCondition>> condition, int priority) {
        super(condition, priority);
    }

    @NotNull
    @Override
    protected ObjectArrayList<ItemStack> doApply(@NotNull ObjectArrayList<ItemStack> loot, LootContext context) {
        BlockEntity tile = context.getOptional(LootContextParams.BLOCK_ENTITY);
        if (!(tile instanceof MeUpgradeableMachine machine) || !machine.isMeUpgradeTarget()) {
            return loot;
        }
        Item block = tile.getBlockState().getBlock().asItem();
        for (ItemStack stack : loot) {
            if (stack.is(block)) {
                // Machines such as the Oredictionificator don't normally have upgrade slots,
                // so their loot tables omit this component, including cards being installed.
                if (tile instanceof TileEntityMekanism mek && mek.getComponent() != null
                        && !stack.has(MekanismDataComponents.UPGRADES)) {
                    var builder = DataComponentMap.builder();
                    mek.getComponent().collectImplicitComponents(builder);
                    var upgrades = builder.build().get(MekanismDataComponents.UPGRADES);
                    if (upgrades != null && !upgrades.equals(UpgradeAware.EMPTY)) {
                        stack.set(MekanismDataComponents.UPGRADES, upgrades);
                    }
                }
                MePatternSlotTransfer.saveUpgradeStateToItemStack(tile, context.getLevel().registryAccess(), stack);
                break;
            }
        }
        return loot;
    }

    @NotNull
    @Override
    public MapCodec<MeStateLootModifier> codec() {
        return CODEC;
    }
}
