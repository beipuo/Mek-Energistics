package com.beipuo.mekenergistics.event;

import appeng.api.implementations.items.IMemoryCard;
import com.beipuo.mekenergistics.MekEnergistics;
import com.beipuo.mekenergistics.blockentity.api.MeUpgradeableMachine;
import com.beipuo.mekenergistics.blockentity.support.MeMemoryCardSettings;
import com.beipuo.mekenergistics.compat.OptionalCompatClasses;
import com.beipuo.mekenergistics.compat.extendedae.ExtendedAeRenamerCompat;
import appeng.core.definitions.AEItems;
import mekanism.common.block.BlockBounding;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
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
        if (!event.getEntity().isShiftKeyDown()
                && OptionalCompatClasses.hasExtendedAe()
                && isQuartzCuttingKnife(stack)
                && event.getLevel().getBlockEntity(event.getPos()) instanceof MeUpgradeableMachine machine
                && machine.isMeUpgradeActive()
                && event.getLevel().getBlockEntity(event.getPos()) instanceof TileEntityMekanism tile) {
            if (event.getLevel().isClientSide) {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.SUCCESS);
            } else if (ExtendedAeRenamerCompat.openRenamer(event.getEntity(), tile)) {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.CONSUME);
            }
            return;
        }
        // Memory cards are available on in-place ME upgrades.
        if (stack.getItem() instanceof IMemoryCard && !event.getEntity().isSpectator()) {
            BlockPos mainPos = BlockBounding.getMainBlockPos(event.getLevel(), event.getPos());
            BlockEntity target = event.getLevel().getBlockEntity(mainPos == null ? event.getPos() : mainPos);
            if (target instanceof MeUpgradeableMachine machine && machine.isMeUpgradeTarget() && machine.isMeUpgradeActive()) {
                ItemInteractionResult result = MeMemoryCardSettings.use(stack, event.getLevel(), event.getEntity(), target);
                if (result.consumesAction() || result == ItemInteractionResult.FAIL) {
                    event.setCanceled(true);
                    event.setCancellationResult(result.result());
                }
                return;
            }
        }
    }

    private static boolean isQuartzCuttingKnife(ItemStack stack) {
        return stack.is(AEItems.CERTUS_QUARTZ_KNIFE.asItem())
                || stack.is(AEItems.NETHER_QUARTZ_KNIFE.asItem());
    }
}
