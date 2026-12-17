package com.beipuo.mekenergistics.network.packet;

import com.beipuo.mekenergistics.MekEnergistics;
import com.beipuo.mekenergistics.blockentity.api.MeAeMachine;
import com.beipuo.mekenergistics.upgrade.MeAutomationStatus;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Asks for the status line of the pattern window. */
public record RequestAutomationStatusPacket(BlockPos pos) implements CustomPacketPayload {
    public static final Type<RequestAutomationStatusPacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(MekEnergistics.MODID, "request_automation_status"));
    public static final StreamCodec<RegistryFriendlyByteBuf, RequestAutomationStatusPacket> STREAM_CODEC =
            StreamCodec.composite(
                    BlockPos.STREAM_CODEC, RequestAutomationStatusPacket::pos,
                    RequestAutomationStatusPacket::new);

    @Override
    public Type<RequestAutomationStatusPacket> type() {
        return TYPE;
    }

    public void handle(IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                ServerPacketTarget.find(player, this.pos, MeAeMachine.class).ifPresent(machine -> {
                    MeAutomationStatus status = machine.getRecipeAeSupport().automationStatus();
                    PacketDistributor.sendToPlayer(player, new AutomationStatusPacket(this.pos,
                            Optional.ofNullable(status).map(MeAutomationStatus::text)));
                });
            }
        });
    }
}
