package com.beipuo.mekenergistics.loot;

import com.beipuo.mekenergistics.blockentity.support.MePatternSlotTransfer;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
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

    public MeStateLootModifier(LootItemCondition[] conditions) {
        super(conditions);
    }

    @NotNull
    @Override
    protected ObjectArrayList<ItemStack> doApply(@NotNull ObjectArrayList<ItemStack> loot, LootContext context) {
        BlockEntity tile = context.getParamOrNull(LootContextParams.BLOCK_ENTITY);
        if (tile == null) {
            return loot;
        }
        Item block = tile.getBlockState().getBlock().asItem();
        for (ItemStack stack : loot) {
            if (stack.is(block)) {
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
