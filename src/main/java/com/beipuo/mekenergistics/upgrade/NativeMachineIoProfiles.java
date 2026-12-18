package com.beipuo.mekenergistics.upgrade;

import com.beipuo.mekenergistics.blockentity.support.io.MeInputLayout;
import com.beipuo.mekenergistics.blockentity.support.io.MeInputPort;
import com.beipuo.mekenergistics.blockentity.support.io.MeMachineIoAdapter;
import com.beipuo.mekenergistics.blockentity.support.io.MeOutputPort;
import com.beipuo.mekenergistics.common.machine.MeMekanismMachine;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import mekanism.common.block.attribute.AttributeSideConfig;
import mekanism.common.block.attribute.AttributeUpgradeSupport;
import mekanism.common.block.interfaces.ITypeBlock;
import mekanism.common.content.blocktype.Machine;
import mekanism.common.lib.transmitter.TransmissionType;
import mekanism.common.tile.base.TileEntityMekanism;
import mekanism.common.tile.component.config.ConfigInfo;
import mekanism.common.tile.component.config.DataType;
import mekanism.common.tile.component.config.slot.ChemicalSlotInfo;
import mekanism.common.tile.component.config.slot.FluidSlotInfo;
import mekanism.common.tile.component.config.slot.InventorySlotInfo;
import mekanism.common.tile.component.config.slot.ISlotInfo;
import mekanism.common.tile.interfaces.ISideConfiguration;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

/** Discovers physical ME ports from Mekanism's native side configuration declarations. */
public final class NativeMachineIoProfiles {
    private static final List<TransmissionType> TYPES = List.of(
            TransmissionType.ITEM, TransmissionType.FLUID, TransmissionType.CHEMICAL);
    private static final MeUpgradeMachineProfile<TileEntityMekanism> PROFILE = new MeUpgradeMachineProfile<>(
            NativeMachineIoProfiles::supportsTile, NativeMachineIoProfiles::inputLayout, NativeMachineIoProfiles::outputPorts,
            MeMekanismMachine.MEKANISM_MAGIC_AUTOMATION,
            candidate -> new ItemStack(candidate.getBlockState().getBlock()),
            candidate -> candidate.getBlockState().getBlock().getName());

    private NativeMachineIoProfiles() {
    }

    public static boolean supportsBlock(Block block) {
        if (!(block instanceof ITypeBlock typeBlock)) {
            return false;
        }
        AttributeSideConfig sideConfig = typeBlock.getType().get(AttributeSideConfig.class);
        return sideConfig != null && (typeBlock.getType() instanceof Machine<?>
                || typeBlock.getType().get(AttributeUpgradeSupport.class) != null)
                && TYPES.stream().anyMatch(sideConfig.supportedTypes()::contains);
    }

    public static boolean supportsTile(TileEntityMekanism tile) {
        return tile instanceof ISideConfiguration && supportsBlock(tile.getBlockState().getBlock());
    }

    @SuppressWarnings("unchecked")
    public static <T extends TileEntityMekanism> @Nullable MeUpgradeMachineProfile<T> forTile(T tile) {
        return supportsTile(tile) ? (MeUpgradeMachineProfile<T>) (MeUpgradeMachineProfile<?>) PROFILE : null;
    }

    public static boolean hasConfiguration(TileEntityMekanism tile) {
        return supportsTile(tile) && ((ISideConfiguration) tile).getConfig() != null;
    }

    public static MeInputLayout inputLayout(TileEntityMekanism tile) {
        List<MeInputPort> ports = new ArrayList<>();
        Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (ISlotInfo info : slotInfos(tile, true)) {
            if (info instanceof InventorySlotInfo items) {
                items.getSlots().stream().filter(seen::add).map(MeMachineIoAdapter::nativeItemInput).forEach(ports::add);
            } else if (info instanceof FluidSlotInfo fluids) {
                fluids.getTanks().stream().filter(seen::add).map(MeMachineIoAdapter::nativeFluidInput).forEach(ports::add);
            } else if (info instanceof ChemicalSlotInfo chemicals) {
                chemicals.getTanks().stream().filter(seen::add).map(MeMachineIoAdapter::nativeChemicalInput).forEach(ports::add);
            }
        }
        return MeInputLayout.unordered(ports);
    }

    public static List<? extends MeOutputPort> outputPorts(TileEntityMekanism tile) {
        List<MeOutputPort> ports = new ArrayList<>();
        Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (ISlotInfo info : slotInfos(tile, false)) {
            if (info instanceof InventorySlotInfo items) {
                items.getSlots().stream().filter(seen::add).map(MeMachineIoAdapter::nativeItemOutput).forEach(ports::add);
            } else if (info instanceof FluidSlotInfo fluids) {
                fluids.getTanks().stream().filter(seen::add).map(MeMachineIoAdapter::nativeFluidOutput).forEach(ports::add);
            } else if (info instanceof ChemicalSlotInfo chemicals) {
                chemicals.getTanks().stream().filter(seen::add).map(MeMachineIoAdapter::nativeChemicalOutput).forEach(ports::add);
            }
        }
        return List.copyOf(ports);
    }

    private static List<ISlotInfo> slotInfos(TileEntityMekanism tile, boolean input) {
        if (!hasConfiguration(tile)) {
            return List.of();
        }
        var config = ((ISideConfiguration) tile).getConfig();
        List<ISlotInfo> result = new ArrayList<>();
        for (TransmissionType type : TYPES) {
            ConfigInfo info = config.getConfig(type);
            if (info == null) {
                continue;
            }
            List<DataType> dedicated = input ? List.of(DataType.INPUT, DataType.INPUT_1, DataType.INPUT_2, DataType.EXTRA)
                    : List.of(DataType.OUTPUT, DataType.OUTPUT_1, DataType.OUTPUT_2);
            boolean found = false;
            for (DataType dataType : dedicated) {
                ISlotInfo slots = info.getSlotInfo(dataType);
                if (slots != null && (input ? slots.canInput() : slots.canOutput())) {
                    result.add(slots);
                    found |= dataType != DataType.EXTRA;
                }
            }
            if (!found) {
                ISlotInfo combined = info.getSlotInfo(DataType.INPUT_OUTPUT);
                if (combined != null && (input ? combined.canInput() : combined.canOutput())) {
                    result.add(combined);
                }
            }
        }
        return result;
    }
}
