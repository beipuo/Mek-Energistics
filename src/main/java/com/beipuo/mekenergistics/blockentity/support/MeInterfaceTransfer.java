package com.beipuo.mekenergistics.blockentity.support;

import appeng.api.config.Actionable;
import appeng.api.stacks.AEKey;
import com.beipuo.mekenergistics.blockentity.support.io.MeInputLayout;
import com.beipuo.mekenergistics.upgrade.MeInterfaceInventory;
import java.util.Set;
import org.jetbrains.annotations.Nullable;

import java.util.function.LongConsumer;

final class MeInterfaceTransfer {
    private MeInterfaceTransfer() {}

    static boolean supply(MeInterfaceInventory inventory, int slot, AEKey key, long held, long target,
            MeInputLayout layout, @Nullable Set<AEKey> beside, LongConsumer recover) {
        long accepted = layout.supply(key, held, target, beside, Actionable.SIMULATE);
        long extracted = accepted <= 0 ? 0 : inventory.extract(slot, key, accepted, Actionable.MODULATE);
        if (extracted <= 0) {
            return false;
        }
        long routed = layout.supply(key, extracted, target, beside, Actionable.MODULATE);
        long refused = extracted - routed;
        if (refused > 0) {
            long restored = inventory.insert(slot, key, refused, Actionable.MODULATE);
            if (restored < refused) recover.accept(refused - restored);
        }
        return routed > 0;
    }
}
