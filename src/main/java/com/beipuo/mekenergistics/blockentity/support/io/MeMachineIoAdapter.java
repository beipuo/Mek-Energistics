package com.beipuo.mekenergistics.blockentity.support.io;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import java.util.List;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Function;
import mekanism.api.AutomationType;
import mekanism.api.fluid.IFluidTank;
import mekanism.api.inventory.IInventorySlot;
import mekanism.api.resource.IResourceContainer;
import net.neoforged.neoforge.transfer.resource.Resource;
import net.neoforged.neoforge.transfer.transaction.Transaction;
import org.jetbrains.annotations.Nullable;

public final class MeMachineIoAdapter {
    private static final MeInputPort UNAVAILABLE_INPUT = new MeInputPort() {
        @Override public boolean supports(AEKey key) { return false; }
        @Override public long insert(AEKey key, long amount, MeTransferBatch transaction) { return 0; }
        @Override public long contentStamp() { return EMPTY_STAMP; }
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

    private static MeInputPort itemInput(@Nullable IInventorySlot slot, AutomationType automation) {
        return input(slot, automation, AEItemKey.class, AEItemKey::toResource, AEItemKey::of);
    }

    public static MeInputPort fluidInput(@Nullable IFluidTank tank) {
        return input(tank, AutomationType.INTERNAL, AEFluidKey.class, AEFluidKey::toResource, AEFluidKey::of);
    }

    public static MeInputPort nativeFluidInput(IFluidTank tank) {
        return input(tank, AutomationType.EXTERNAL, AEFluidKey.class, AEFluidKey::toResource, AEFluidKey::of);
    }

    private static <R extends Resource, K extends AEKey> MeInputPort input(@Nullable IResourceContainer<R> container,
            AutomationType automation, Class<K> type, Function<K, R> resourceOf, Function<R, K> keyOf) {
        if (container == null) return UNAVAILABLE_INPUT;
        return new MeInputPort() {
            @Override
            public boolean supports(AEKey key) {
                return type.isInstance(key);
            }

            @Override
            public boolean allows(AEKey key) {
                return supports(key) && container.isValid(resourceOf.apply(type.cast(key)));
            }

            @Override
            public long held(AEKey key) {
                return supports(key) && container.resource().equals(resourceOf.apply(type.cast(key)))
                        ? container.amountAsLong() : 0;
            }

            @Override
            public boolean fills(Object target) {
                return target == container;
            }

            @Override
            public long insert(AEKey key, long amount, MeTransferBatch transaction) {
                if (!supports(key) || amount <= 0) return 0;
                R resource = resourceOf.apply(type.cast(key));
                int offered = (int) Math.min(amount, container.getNeededAsInt(resource));
                return offered <= 0 ? 0 : container.insert(resource, offered, transaction.context(), automation);
            }

            @Override
            public long contentStamp() {
                return MeInputPort.stampOf(container.resource(), container.amountAsLong());
            }

            @Override
            public boolean holdsOnly(Set<AEKey> keys) {
                return container.isEmpty() || keys.contains(keyOf.apply(container.resource()));
            }
        };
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
            public long insert(AEKey key, long amount, MeTransferBatch transaction) {
                if (key == null || amount <= 0 || inputPorts.isEmpty()) {
                    return 0;
                }
                long inserted = 0;
                for (MeInputPort inputPort : inputPorts) {
                    long offeredAmount = amount - inserted;
                    if (offeredAmount <= 0) {
                        break;
                    }
                    inserted += inputPort.insert(key, offeredAmount, transaction);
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
        };
    }

    public static MeOutputPort itemOutput(IInventorySlot slot) {
        return output(slot, AEItemKey::of, false);
    }

    public static MeOutputPort fluidOutput(IFluidTank tank) {
        return output(tank, AEFluidKey::of, false);
    }

    public static MeOutputPort nativeItemOutput(IInventorySlot slot) {
        return output(slot, AEItemKey::of, true);
    }

    public static MeOutputPort nativeFluidOutput(IFluidTank tank) {
        return output(tank, AEFluidKey::of, true);
    }

    private static <R extends Resource> MeOutputPort output(IResourceContainer<R> container, Function<R, AEKey> keyOf,
            boolean external) {
        return new MeOutputPort() {
            @Override public Object container() { return container; }
            @Override public AEKey key() { return container.isEmpty() ? null : keyOf.apply(container.resource()); }

            @Override
            public long amount() {
                if (container.isEmpty() || !external) return container.amountAsLong();
                try (var transaction = Transaction.openRoot()) {
                    return container.extract(container.resource(), container.amountAsInt(), transaction, AutomationType.EXTERNAL);
                }
            }

            @Override
            public long transfer(AEKey key, long amount, BiFunction<AEKey, Long, Long> networkInserter) {
                return transfer(key, amount, networkInserter, MeOutputPort::requireRecovery);
            }

            @Override
            public long transfer(AEKey key, long amount, BiFunction<AEKey, Long, Long> networkInserter,
                    java.util.function.BiConsumer<AEKey, Long> recover) {
                if (amount <= 0 || !key.equals(key())) return 0;
                var before = container.asStack();
                long extracted = Math.min(amount, before.amount());
                // Reserve outputs first. AE2 can open its own transfer transaction, so the
                // machine transaction must finish before we call into network storage.
                if (external) {
                    try (var transaction = Transaction.openRoot()) {
                        extracted = container.extract(before.resource(), (int) Math.min(extracted, Integer.MAX_VALUE),
                                transaction, AutomationType.EXTERNAL);
                        if (extracted <= 0) return 0;
                        transaction.commit();
                    }
                } else {
                    container.setContents(before.resource(), before.amount() - extracted, null);
                }
                long inserted = 0;
                try {
                    inserted = Math.clamp(networkInserter.apply(key, extracted), 0L, extracted);
                    return inserted;
                } finally {
                    if (inserted < extracted) {
                        // Never overwrite a concurrent/reentrant change made during the network call.
                        long refused = extracted - inserted;
                        long live = container.amountAsLong();
                        if (live == before.amount() - extracted && (live == 0 || before.resource().equals(container.resource()))) {
                            container.setContents(before.resource(), live + refused, null);
                        } else {
                            recover.accept(key, refused);
                        }
                    }
                }
            }
        };
    }
}
