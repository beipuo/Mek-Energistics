package com.beipuo.mekenergistics.network.packet;

import com.beipuo.mekenergistics.MekEnergistics;
import com.beipuo.mekenergistics.blockentity.api.MeAeMachine;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Lets the supply interface order what the network lacks, or stops it. */
public record SetInterfaceAutoCraftingPacket(BlockPos pos, boolean enabled) implements CustomPacketPayload {
    public static final Type<SetInterfaceAutoCraftingPacket> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(MekEnergistics.MODID, "set_interface_auto_crafting"));
    public static final StreamCodec<RegistryFriendlyByteBuf, SetInterfaceAutoCraftingPacket> STREAM_CODEC =
            StreamCodec.composite(
                    BlockPos.STREAM_CODEC, SetInterfaceAutoCraftingPacket::pos,
                    ByteBufCodecs.BOOL, SetInterfaceAutoCraftingPacket::enabled,
                    SetInterfaceAutoCraftingPacket::new);

    @Override
    public Type<SetInterfaceAutoCraftingPacket> type() {
        return TYPE;
    }

    public void handle(IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                ServerPacketTarget.find(player, this.pos, MeAeMachine.class).ifPresent(machine -> {
                    if (MeAeMachine.modeOf(machine).isOutputInterface()) {
                        machine.getRecipeAeSupport().setInterfaceAutoCrafting(this.enabled);
                    }
                });
            }
        });
    }
}
