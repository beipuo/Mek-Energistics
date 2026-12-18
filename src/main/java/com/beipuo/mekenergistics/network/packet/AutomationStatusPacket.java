package com.beipuo.mekenergistics.network.packet;

import com.beipuo.mekenergistics.MekEnergistics;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Status line of one machine, sent to a player who has its pattern window open. */
public record AutomationStatusPacket(BlockPos pos, Optional<Component> status, byte[] cachedSlots, boolean canReturn) implements CustomPacketPayload {
    public static final Type<AutomationStatusPacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(MekEnergistics.MODID, "automation_status"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AutomationStatusPacket> STREAM_CODEC =
            StreamCodec.composite(
                    BlockPos.STREAM_CODEC, AutomationStatusPacket::pos,
                    ComponentSerialization.TRUSTED_OPTIONAL_STREAM_CODEC, AutomationStatusPacket::status,
                    net.minecraft.network.codec.ByteBufCodecs.BYTE_ARRAY, AutomationStatusPacket::cachedSlots,
                    net.minecraft.network.codec.ByteBufCodecs.BOOL, AutomationStatusPacket::canReturn,
                    AutomationStatusPacket::new);

    @Override
    public Type<AutomationStatusPacket> type() {
        return TYPE;
    }

    public static void handle(AutomationStatusPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> ClientHandler.handle(packet));
    }

    private static final class ClientHandler {
        private static void handle(AutomationStatusPacket packet) {
            com.beipuo.mekenergistics.client.overlay.MePatternWindowOverlay.handleStatus(packet);
        }
    }
}
