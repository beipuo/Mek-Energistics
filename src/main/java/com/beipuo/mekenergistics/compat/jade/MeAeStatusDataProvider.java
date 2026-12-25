package com.beipuo.mekenergistics.compat.jade;

import appeng.api.networking.IGridNode;
import com.beipuo.mekenergistics.blockentity.api.MeAeMachine;
import com.beipuo.mekenergistics.blockentity.api.MeUpgradeableMachine;
import com.beipuo.mekenergistics.upgrade.MeAutomationStatus;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.entity.BlockEntity;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IServerDataProvider;

public class MeAeStatusDataProvider implements IServerDataProvider<BlockAccessor> {
    static final MeAeStatusDataProvider INSTANCE = new MeAeStatusDataProvider();
    static final String TAG_AUTOMATION = "MekEnergisticsAutomation";
    static final String TAG_AE_STATE = "MekEnergisticsAeState";

    @Override
    public Identifier getUid() {
        return MekEnergisticsJadePlugin.AE_STATUS;
    }

    @Override
    public void appendServerData(CompoundTag data, BlockAccessor accessor) {
        BlockEntity blockEntity = accessor.getBlockEntity();
        // Dedicated ME tiles inherit the upgrade mixins of their source tile classes, but their
        // built-in AE node must be reported even when no installable ME upgrade is present.
        if (blockEntity instanceof MeUpgradeableMachine upgradeable
                && (!upgradeable.isMeUpgradeTarget() || !upgradeable.isMeUpgradeActive())) {
            return;
        }
        if (blockEntity instanceof MeAeMachine machine) {
            AeState state = getAeState(machine);
            data.putByte(TAG_AE_STATE, (byte) state.ordinal());
            MeAutomationStatus status = state == AeState.ONLINE ? machine.getRecipeAeSupport().automationStatus() : null;
            if (status != null) {
                data.store(TAG_AUTOMATION, ComponentSerialization.CODEC,
                        accessor.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE), status.text());
            }
        }
    }

    private static AeState getAeState(MeAeMachine machine) {
        IGridNode node = machine.getMainNode().getNode();
        if (node != null && node.isPowered()) {
            if (!node.hasGridBooted()) {
                return AeState.NETWORK_BOOTING;
            }
            if (!node.meetsChannelRequirements()) {
                return AeState.MISSING_CHANNEL;
            }
            return AeState.ONLINE;
        }
        return AeState.OFFLINE;
    }

    enum AeState {
        OFFLINE,
        NETWORK_BOOTING,
        MISSING_CHANNEL,
        ONLINE
    }
}
