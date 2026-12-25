package com.beipuo.mekenergistics.network.packet;

import appeng.api.stacks.GenericStack;
import com.beipuo.mekenergistics.MekEnergistics;
import com.beipuo.mekenergistics.upgrade.MeInterfaceConfig;
import io.netty.handler.codec.DecoderException;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Server-to-client snapshot of one machine's ME output interface config. */
public record InterfaceConfigSyncPacket(BlockPos pos, List<GenericStack> config, List<GenericStack> inventory,
        boolean autoCrafting, Component status)
        implements CustomPacketPayload {
    public static final Type<InterfaceConfigSyncPacket> TYPE = new Type<>(
            Identifier.fromNamespaceAndPath(MekEnergistics.MODID, "interface_config_sync"));
    public static final StreamCodec<RegistryFriendlyByteBuf, InterfaceConfigSyncPacket> STREAM_CODEC =
            StreamCodec.<RegistryFriendlyByteBuf, InterfaceConfigSyncPacket>of(
                    InterfaceConfigSyncPacket::write, InterfaceConfigSyncPacket::read);

    private static void write(RegistryFriendlyByteBuf buffer, InterfaceConfigSyncPacket packet) {
        buffer.writeBlockPos(packet.pos);
        buffer.writeVarInt(packet.config.size());
        for (GenericStack stack : packet.config) {
            GenericStack.writeBuffer(stack, buffer);
        }
        buffer.writeVarInt(packet.inventory.size());
        for (GenericStack stack : packet.inventory) {
            GenericStack.writeBuffer(stack, buffer);
        }
        buffer.writeBoolean(packet.autoCrafting);
        ComponentSerialization.TRUSTED_STREAM_CODEC.encode(buffer, packet.status);
    }

    private static InterfaceConfigSyncPacket read(RegistryFriendlyByteBuf buffer) {
        BlockPos pos = buffer.readBlockPos();
        return new InterfaceConfigSyncPacket(pos, readSlots(buffer), readSlots(buffer),
                buffer.readBoolean(), ComponentSerialization.TRUSTED_STREAM_CODEC.decode(buffer));
    }

    private static List<GenericStack> readSlots(RegistryFriendlyByteBuf buffer) {
        int size = buffer.readVarInt();
        if (size < 0 || size > MeInterfaceConfig.SLOT_COUNT) {
            throw new DecoderException("Invalid ME interface slot count " + size);
        }
        List<GenericStack> slots = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            slots.add(GenericStack.readBuffer(buffer));
        }
        return slots;
    }

    @Override
    public Type<InterfaceConfigSyncPacket> type() {
        return TYPE;
    }
}
