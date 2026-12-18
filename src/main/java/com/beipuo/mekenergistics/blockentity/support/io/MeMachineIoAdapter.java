package com.beipuo.mekenergistics.blockentity.support.io;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import me.ramidzkh.mekae2.ae2.MekanismKey;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import mekanism.api.Action;
import mekanism.api.AutomationType;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalTank;
import mekanism.api.fluid.IExtendedFluidTank;
import mekanism.api.inventory.IInventorySlot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

public final class MeMachineIoAdapter {
    private static final MeInputPort UNAVAILABLE_INPUT = new MeInputPort() {
        @Override public boolean supports(AEKey key) { return false; }
        @Override public long insert(AEKey key, long amount, Action action) { return 0; }
        @Override public long contentStamp() { return EMPTY_STAMP; }
        @Override public Object snapshot() { return null; }
        @Override public void restore(Object snapshot) { }
    };

    private MeMachineIoAdapter() {
    }

    public static MeInputPort itemInput(@Nullable IInventorySlot slot) {
        return itemInput(slot, AutomationType.INTERNAL);
    }

    public static MeInputPort nativeItemInput(IInventorySlot slot) {
        return itemInput(slot, AutomationType.EXTERNAL);
    }

    /** Mirrors a player's insertion into a dedicated conversion/extra slot. */
    public static MeInputPort manualItemInput(@Nullable IInventorySlot slot) {
        return itemInput(slot, AutomationType.MANUAL);
    }

    private static MeInputPort itemInput(@Nullable IInventorySlot slot, AutomationType automationType) {
        if (slot == null) {
            return UNAVAILABLE_INPUT;
        }
        return new MeInputPort() {
            @Override
            public boolean supports(AEKey key) {
                return key instanceof AEItemKey;
            }

            @Override
            public boolean allows(AEKey key) {
                return key instanceof AEItemKey itemKey && slot.isItemValid(itemKey.toStack(1));
            }

            @Override
            public long held(AEKey key) {
                return key instanceof AEItemKey itemKey && itemKey.matches(slot.getStack()) ? slot.getCount() : 0;
            }

            @Override
            public boolean fills(Object container) {
                return container == slot;
            }

            @Override
            public long insert(AEKey key, long amount, Action action) {
                if (!(key instanceof AEItemKey itemKey) || amount <= 0 || amount > Integer.MAX_VALUE) {
                    return 0;
                }
                // Capability-backed extra slots can report a different limit when
                // queried with an oversized temporary stack. Probe with one item,
                // then cap the actual offer to the slot's declared remaining space.
                ItemStack probe = itemKey.toStack(1);
                int offeredAmount = boundedItemOffer(amount, slot.getCount(), slot.getLimit(probe));
                if (offeredAmount <= 0) {
                    return 0;
                }
                ItemStack offered = probe.copyWithCount(offeredAmount);
                ItemStack remainder = slot.insertItem(offered, action, automationType);
                return Math.max(0, Math.min(offeredAmount, offered.getCount() - remainder.getCount()));
            }

            @Override
            public long contentStamp() {
                return MeInputPort.stampOf(slot.getStack().getItem(), slot.getCount());
            }

            @Override
            public boolean holdsOnly(Set<AEKey> keys) {
                return slot.isEmpty() || keys.contains(AEItemKey.of(slot.getStack()));
            }

            @Override
            public Object snapshot() {
                return slot.getStack().copy();
            }

            @Override
            public void restore(Object snapshot) {
                slot.setStack(((ItemStack) snapshot).copy());
            }
        };
    }

    static int boundedItemOffer(long requested, int currentCount, int slotLimit) {
        if (requested <= 0 || currentCount < 0 || slotLimit <= currentCount) {
            return 0;
        }
        long remaining = (long) slotLimit - currentCount;
        return (int) Math.min(Math.min(requested, remaining), Integer.MAX_VALUE);
    }

    /**
     * Treats the parallel item inputs of a Mekanism factory as one physical
     * input. Mekanism performs its recipe-aware redistribution before the next
     * processing pass; duplicating that logic here would incorrectly split
     * recipes whose per-process input is greater than one.
     */
    public static MeInputPort autoSortedFactoryItemInput(List<? extends IInventorySlot> slots) {
        return groupedInput(slots.stream().map(MeMachineIoAdapter::itemInput).toList());
    }

    static MeInputPort groupedInput(List<? extends MeInputPort> ports) {
        List<? extends MeInputPort> inputPorts = List.copyOf(ports);
        return new MeInputPort() {
            @Override
            public boolean supports(AEKey key) {
                return inputPorts.stream().anyMatch(port -> port.supports(key));
            }

            @Override
            public boolean allows(AEKey key) {
                return inputPorts.stream().anyMatch(port -> port.allows(key));
            }

            @Override
            public long held(AEKey key) {
                return inputPorts.stream().mapToLong(port -> port.held(key)).sum();
            }

            @Override
            public boolean fills(Object container) {
                return inputPorts.stream().anyMatch(port -> port.fills(container));
            }

            @Override
            public long insert(AEKey key, long amount, Action action) {
                if (key == null || amount <= 0 || inputPorts.isEmpty()) {
                    return 0;
                }
                long inserted = 0;
                for (MeInputPort inputPort : inputPorts) {
                    long offeredAmount = amount - inserted;
                    if (offeredAmount <= 0) {
                        break;
                    }
                    inserted += inputPort.insert(key, offeredAmount, action);
                }
                return inserted;
            }

            @Override
            public long contentStamp() {
                return MeInputPort.combineStamps(inputPorts);
            }

            @Override
            public boolean holdsOnly(Set<AEKey> keys) {
                return inputPorts.stream().allMatch(port -> port.holdsOnly(keys));
            }

            @Override
            public Object snapshot() {
                List<Object> snapshot = new ArrayList<>(inputPorts.size());
                for (MeInputPort inputPort : inputPorts) {
                    snapshot.add(inputPort.snapshot());
                }
                return snapshot;
            }

            @Override
            @SuppressWarnings("unchecked")
            public void restore(Object snapshot) {
                List<Object> states = (List<Object>) snapshot;
                for (int i = 0; i < inputPorts.size(); i++) {
                    inputPorts.get(i).restore(states.get(i));
                }
            }
        };
    }

    public static MeInputPort chemicalInput(@Nullable IChemicalTank tank) {
        return chemicalInput(tank, AutomationType.INTERNAL);
    }

    public static MeInputPort nativeChemicalInput(IChemicalTank tank) {
        return chemicalInput(tank, AutomationType.EXTERNAL);
    }

    private static MeInputPort chemicalInput(@Nullable IChemicalTank tank, AutomationType automation) {
        if (tank == null) {
            return UNAVAILABLE_INPUT;
        }
        return new MeInputPort() {
            @Override
            public boolean supports(AEKey key) {
                return key instanceof MekanismKey;
            }

            @Override
            public boolean allows(AEKey key) {
                return key instanceof MekanismKey chemicalKey && tank.isValid(chemicalKey.getStack());
            }

            @Override
            public long held(AEKey key) {
                return !tank.isEmpty() && MekanismKey.of(tank.getStack()).equals(key) ? tank.getStored() : 0;
            }

            @Override
            public boolean fills(Object container) {
                return container == tank;
            }

            @Override
            public long insert(AEKey key, long amount, Action action) {
                if (!(key instanceof MekanismKey chemicalKey) || amount <= 0) {
                    return 0;
                }
                ChemicalStack offered = chemicalKey.getStack().copyWithAmount(amount);
                ChemicalStack remainder = tank.insert(offered, action, automation);
                return offered.getAmount() - remainder.getAmount();
            }

            @Override
            public long contentStamp() {
                return MeInputPort.stampOf(tank.getStack().getChemical(), tank.getStored());
            }

            @Override
            public boolean holdsOnly(Set<AEKey> keys) {
                return tank.isEmpty() || keys.contains(MekanismKey.of(tank.getStack()));
            }

            @Override
            public Object snapshot() {
                return tank.getStack().copy();
            }

            @Override
            public void restore(Object snapshot) {
                tank.setStack(((ChemicalStack) snapshot).copy());
            }
        };
    }

    public static MeInputPort fluidInput(@Nullable IExtendedFluidTank tank) {
        return fluidInput(tank, AutomationType.INTERNAL);
    }

    public static MeInputPort nativeFluidInput(IExtendedFluidTank tank) {
        return fluidInput(tank, AutomationType.EXTERNAL);
    }

    private static MeInputPort fluidInput(@Nullable IExtendedFluidTank tank, AutomationType automation) {
        if (tank == null) {
            return UNAVAILABLE_INPUT;
        }
        return new MeInputPort() {
            @Override
            public boolean supports(AEKey key) {
                return key instanceof AEFluidKey;
            }

            @Override
            public boolean allows(AEKey key) {
                return key instanceof AEFluidKey fluidKey && tank.isFluidValid(fluidKey.toStack(1));
            }

            @Override
            public long held(AEKey key) {
                return !tank.isEmpty() && AEFluidKey.of(tank.getFluid()).equals(key) ? tank.getFluidAmount() : 0;
            }

            @Override
            public boolean fills(Object container) {
                return container == tank;
            }

            @Override
            public long insert(AEKey key, long amount, Action action) {
                if (!(key instanceof AEFluidKey fluidKey) || amount <= 0 || amount > Integer.MAX_VALUE) {
                    return 0;
                }
                FluidStack offered = fluidKey.toStack((int) amount);
                FluidStack remainder = tank.insert(offered, action, automation);
                return offered.getAmount() - remainder.getAmount();
            }

            @Override
            public long contentStamp() {
                return MeInputPort.stampOf(tank.getFluid().getFluid(), tank.getFluidAmount());
            }

            @Override
            public boolean holdsOnly(Set<AEKey> keys) {
                return tank.isEmpty() || keys.contains(AEFluidKey.of(tank.getFluid()));
            }

            @Override
            public Object snapshot() {
                return tank.getFluid().copy();
            }

            @Override
            public void restore(Object snapshot) {
                tank.setStack(((FluidStack) snapshot).copy());
            }
        };
    }

    public static MeOutputPort itemOutput(IInventorySlot slot) {
        return output(slot, new OutputAccess() {
            @Override public AEKey key() { return slot.getStack().isEmpty() ? null : AEItemKey.of(slot.getStack()); }
            @Override public long amount() { return slot.getCount(); }
            @Override public Object snapshot() { return slot.getStack().copy(); }
            @Override public void restore(Object state) { slot.setStack(((ItemStack) state).copy()); }
            @Override public void shrink(long amount) {
                ItemStack stack = slot.getStack().copy();
                stack.shrink((int) amount);
                slot.setStack(stack.isEmpty() ? ItemStack.EMPTY : stack);
            }
        });
    }

    public static MeOutputPort chemicalOutput(IChemicalTank tank) {
        return output(tank, new OutputAccess() {
            @Override public AEKey key() { return tank.isEmpty() ? null : MekanismKey.of(tank.getStack()); }
            @Override public long amount() { return tank.getStored(); }
            @Override public Object snapshot() { return tank.getStack().copy(); }
            @Override public void restore(Object state) { tank.setStack(((ChemicalStack) state).copy()); }
            @Override public void shrink(long amount) { tank.shrinkStack(amount, Action.EXECUTE); }
        });
    }

    public static MeOutputPort fluidOutput(IExtendedFluidTank tank) {
        return output(tank, new OutputAccess() {
            @Override public AEKey key() { return tank.isEmpty() ? null : AEFluidKey.of(tank.getFluid()); }
            @Override public long amount() { return tank.getFluidAmount(); }
            @Override public Object snapshot() { return tank.getFluid().copy(); }
            @Override public void restore(Object state) { tank.setStack(((FluidStack) state).copy()); }
            @Override public void shrink(long amount) { tank.shrinkStack((int) amount, Action.EXECUTE); }
        });
    }

    public static MeOutputPort nativeItemOutput(IInventorySlot slot) {
        return nativeOutput(itemOutput(slot), (amount, action) ->
                (long) slot.extractItem((int) Math.min(Integer.MAX_VALUE, amount), action, AutomationType.EXTERNAL).getCount());
    }

    public static MeOutputPort nativeChemicalOutput(IChemicalTank tank) {
        return nativeOutput(chemicalOutput(tank), (amount, action) ->
                tank.extract(amount, action, AutomationType.EXTERNAL).getAmount());
    }

    public static MeOutputPort nativeFluidOutput(IExtendedFluidTank tank) {
        return nativeOutput(fluidOutput(tank), (amount, action) ->
                (long) tank.extract((int) Math.min(Integer.MAX_VALUE, amount), action, AutomationType.EXTERNAL).getAmount());
    }

    private static MeOutputPort nativeOutput(MeOutputPort delegate,
            java.util.function.BiFunction<Long, Action, Long> extract) {
        return new MeOutputPort() {
            @Override public Object container() { return delegate.container(); }
            @Override public AEKey key() { return delegate.key(); }
            @Override public long amount() { return extract(delegate.amount(), Action.SIMULATE); }
            @Override public long extract(long amount, Action action) { return amount <= 0 ? 0 : extract.apply(amount, action); }
            @Override public Object snapshot() { return delegate.snapshot(); }
            @Override public void restore(Object snapshot) { delegate.restore(snapshot); }

            @Override
            public long transfer(AEKey key, long amount, java.util.function.BiFunction<AEKey, Long, Long> networkInserter) {
                Object before = delegate.snapshot();
                long extracted;
                try {
                    extracted = extract(amount, Action.EXECUTE);
                } catch (RuntimeException exception) {
                    delegate.restore(before);
                    return 0;
                }
                if (extracted <= 0) {
                    return 0;
                }
                if (extracted > amount) {
                    delegate.restore(before);
                    return 0;
                }
                long inserted;
                try {
                    inserted = Math.min(extracted, Math.max(0, networkInserter.apply(key, extracted)));
                } catch (RuntimeException exception) {
                    delegate.restore(before);
                    throw exception;
                }
                if (inserted < extracted) {
                    // Restore rejected output; only the already validated extraction may remain removed.
                    delegate.restore(before);
                    delegate.extract(inserted, Action.EXECUTE);
                }
                return inserted;
            }
        };
    }

    private static MeOutputPort output(Object container, OutputAccess access) {
        return new MeOutputPort() {
            @Override public Object container() { return container; }
            @Override public AEKey key() { return access.key(); }
            @Override public long amount() { return access.amount(); }
            @Override public long extract(long amount, Action action) {
                long extracted = Math.min(Math.max(0, amount), access.amount());
                if (extracted > 0 && action.execute()) {
                    access.shrink(extracted);
                }
                return extracted;
            }
            @Override public Object snapshot() { return access.snapshot(); }
            @Override public void restore(Object snapshot) { access.restore(snapshot); }
        };
    }

    private interface OutputAccess {
        AEKey key();
        long amount();
        Object snapshot();
        void restore(Object state);
        void shrink(long amount);
    }
}
