package com.beipuo.mekenergistics.event;

import appeng.api.implementations.items.IMemoryCard;
import com.beipuo.mekenergistics.MekEnergistics;
import com.beipuo.mekenergistics.blockentity.api.MeUpgradeableMachine;
import com.beipuo.mekenergistics.blockentity.support.MeMemoryCardSettings;
import mekanism.common.block.BlockBounding;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock;

@EventBusSubscriber(modid = MekEnergistics.MODID)
public final class MeInstallerUpgradeEvents {
    private MeInstallerUpgradeEvents() {
    }

    @SubscribeEvent
    public static void onRightClickBlock(RightClickBlock event) {
        ItemStack stack = event.getEntity().getItemInHand(event.getHand());
        // Memory cards are available on in-place ME upgrades.
        if (stack.getItem() instanceof IMemoryCard && !event.getEntity().isSpectator()) {
            BlockPos mainPos = BlockBounding.getMainBlockPos(event.getLevel(), event.getPos());
            BlockEntity target = event.getLevel().getBlockEntity(mainPos == null ? event.getPos() : mainPos);
            if (target instanceof MeUpgradeableMachine machine && machine.isMeUpgradeTarget() && machine.isMeUpgradeActive()) {
                InteractionResult result = MeMemoryCardSettings.use(stack, event.getLevel(), event.getEntity(), target);
                if (result.consumesAction() || result == InteractionResult.FAIL) {
                    event.setCanceled(true);
                    event.setCancellationResult(result);
                }
                return;
            }
        }
    }
}
