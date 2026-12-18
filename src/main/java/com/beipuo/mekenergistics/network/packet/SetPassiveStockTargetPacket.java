package com.beipuo.mekenergistics.network.packet;

import com.beipuo.mekenergistics.MekEnergistics;
import com.beipuo.mekenergistics.blockentity.api.MeAeMachine;
import com.beipuo.mekenergistics.blockentity.api.MeAeSupportOwner;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Sets the stock target of the passive crafting upgrade; an upper bound of 0 turns it off. */
public record SetPassiveStockTargetPacket(BlockPos pos, long low, long high)
        implements CustomPacketPayload {
    public static final Type<SetPassiveStockTargetPacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(MekEnergistics.MODID, "set_passive_stock_target"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SetPassiveStockTargetPacket> STREAM_CODEC =
            StreamCodec.of((buffer, packet) -> {
                BlockPos.STREAM_CODEC.encode(buffer, packet.pos);
                buffer.writeVarLong(packet.low);
                buffer.writeVarLong(packet.high);
            }, buffer -> new SetPassiveStockTargetPacket(
                    BlockPos.STREAM_CODEC.decode(buffer), buffer.readVarLong(), buffer.readVarLong()));

    @Override
    public Type<SetPassiveStockTargetPacket> type() {
        return TYPE;
    }

    public void handle(IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)
                    || this.low < 0 || this.high < 0) {
                return;
            }
            ServerPacketTarget.find(player, this.pos, MeAeSupportOwner.class).ifPresent(owner -> {
                if (owner instanceof MeAeMachine machine && machine.hasPassiveCraftingUpgrade()) {
                    machine.getRecipeAeSupport().setPassiveStockTarget(this.low, this.high);
                }
            });
        });
    }
}
