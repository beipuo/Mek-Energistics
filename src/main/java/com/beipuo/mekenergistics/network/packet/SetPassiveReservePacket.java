package com.beipuo.mekenergistics.network.packet;

import com.beipuo.mekenergistics.MekEnergistics;
import com.beipuo.mekenergistics.blockentity.api.MeAeMachine;
import com.beipuo.mekenergistics.upgrade.MePassiveOrder;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Sets the reserve and the pattern order of the passive crafting upgrade. */
public record SetPassiveReservePacket(BlockPos pos, long reserve, int order) implements CustomPacketPayload {
    public static final Type<SetPassiveReservePacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(MekEnergistics.MODID, "set_passive_reserve"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SetPassiveReservePacket> STREAM_CODEC =
            StreamCodec.of((buffer, packet) -> {
                BlockPos.STREAM_CODEC.encode(buffer, packet.pos);
                buffer.writeVarLong(packet.reserve);
                buffer.writeVarInt(packet.order);
            }, buffer -> new SetPassiveReservePacket(
                    BlockPos.STREAM_CODEC.decode(buffer), buffer.readVarLong(), buffer.readVarInt()));

    @Override
    public Type<SetPassiveReservePacket> type() {
        return TYPE;
    }

    public void handle(IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player) || this.reserve < 0) {
                return;
            }
            ServerPacketTarget.find(player, this.pos, MeAeMachine.class).ifPresent(machine -> {
                if (machine.hasPassiveCraftingUpgrade()) {
                    machine.getRecipeAeSupport().setPassiveReserve(this.reserve, MePassiveOrder.byId(this.order));
                }
            });
        });
    }
}
