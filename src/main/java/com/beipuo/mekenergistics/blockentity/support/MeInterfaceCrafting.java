package com.beipuo.mekenergistics.blockentity.support;

import appeng.api.config.Actionable;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.crafting.CalculationStrategy;
import appeng.api.networking.crafting.ICraftingLink;
import appeng.api.networking.crafting.ICraftingPlan;
import appeng.api.networking.crafting.ICraftingRequester;
import appeng.api.networking.crafting.ICraftingService;
import appeng.api.networking.crafting.ICraftingSubmitResult;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.storage.StorageHelper;
import com.beipuo.mekenergistics.MekEnergistics;
import com.google.common.collect.ImmutableSet;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.function.Supplier;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * Crafting orders of the ME supply interface, at most one per slot. Unlike AE2's own tracker it
 * waits longer after every failed order, because a calculation over a large network is expensive,
 * and it can drop the order of a single slot.
 */
final class MeInterfaceCrafting implements ICraftingRequester {
    static final int MIN_RETRY_TICKS = 100;
    static final int MAX_RETRY_TICKS = 1_200;
    private static final String TAG_ORDERS = "MeInterfaceOrders";

    enum State { NONE, NO_PATTERN, ORDERING, FAILED }

    /** Takes finished products into an interface slot and returns the amount accepted. */
    @FunctionalInterface
    interface Receiver {
        long accept(int slot, AEKey key, long amount, Actionable mode);
    }

    private static final class Order {
        private AEKey key;
        private Future<ICraftingPlan> calculation;
        private ICraftingLink link;
        private int retryDelay;
        private long retryAt;
        private State state = State.NONE;
    }

    private final Order[] orders;
    private final Supplier<IGridNode> node;
    private final IActionSource source;
    private final Receiver receiver;
    private final Runnable onChange;

    MeInterfaceCrafting(int slots, Supplier<IGridNode> node, IActionSource source, Receiver receiver, Runnable onChange) {
        this.orders = new Order[slots];
        for (int slot = 0; slot < slots; slot++) {
            this.orders[slot] = new Order();
        }
        this.node = node;
        this.source = source;
        this.receiver = receiver;
        this.onChange = onChange;
    }

    State state(int slot) {
        return this.orders[slot].state;
    }

    /** Orders {@code amount} unless an order for the slot is under way or failed a short while ago. */
    void request(int slot, AEKey key, long amount, IGrid grid, Level level) {
        Order order = this.orders[slot];
        if (!key.equals(order.key)) {
            cancel(slot);
            order.key = key;
        }
        if (order.link != null) {
            order.state = State.ORDERING;
            return;
        }
        ICraftingService service = MeNetworkServices.crafting(grid);
        if (order.calculation != null) {
            if (order.calculation.isDone()) {
                submit(order, service, level.getGameTime());
            }
            return;
        }
        if (level.getGameTime() < order.retryAt) {
            return;
        }
        if (!service.isCraftable(key) && !service.canEmitFor(key)) {
            order.state = State.NO_PATTERN;
            return;
        }
        order.calculation = service.beginCraftingCalculation(level, () -> this.source, key, amount,
                CalculationStrategy.CRAFT_LESS);
        if (order.state != State.FAILED) {
            // A retry still counts as failed until it succeeds, or the status would flicker.
            order.state = State.ORDERING;
        }
    }

    private void submit(Order order, ICraftingService service, long now) {
        ICraftingPlan plan = null;
        try {
            plan = order.calculation.get();
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | CancellationException exception) {
            MekEnergistics.LOGGER.debug("Crafting calculation of an ME supply interface failed", exception);
        }
        order.calculation = null;
        ICraftingSubmitResult result = plan == null ? null : service.submitJob(plan, this, null, false, this.source);
        if (result != null && result.successful()) {
            order.link = result.link();
            order.retryDelay = 0;
            order.state = State.ORDERING;
            this.onChange.run();
            return;
        }
        fail(order, now);
    }

    private static void fail(Order order, long now) {
        order.retryDelay = Math.clamp(order.retryDelay * 2L, MIN_RETRY_TICKS, MAX_RETRY_TICKS);
        order.retryAt = now + order.retryDelay;
        order.state = State.FAILED;
    }

    boolean hasOrders() {
        for (Order order : this.orders) {
            if (order.link != null || order.calculation != null) {
                return true;
            }
        }
        return false;
    }

    /** Whether the slot may go on ordering: it has no order yet, or one for {@code key}. */
    boolean isFor(int slot, AEKey key) {
        return this.orders[slot].key == null || this.orders[slot].key.equals(key);
    }

    /** Plans belong to the grid they were made on; running orders are left to AE2. */
    void dropCalculations() {
        for (int slot = 0; slot < this.orders.length; slot++) {
            if (this.orders[slot].calculation != null) {
                settle(slot);
            }
        }
    }

    void cancelAll() {
        for (int slot = 0; slot < this.orders.length; slot++) {
            cancel(slot);
        }
    }

    /** The slot is stocked again: forget failures and unfinished calculations, keep a running order. */
    void settle(int slot) {
        Order order = this.orders[slot];
        if (order.calculation != null) {
            order.calculation.cancel(true);
            order.calculation = null;
        }
        order.retryDelay = 0;
        order.retryAt = 0;
        order.state = order.link == null ? State.NONE : State.ORDERING;
    }

    /** Also stops a running order; its ingredients return to the network. */
    void cancel(int slot) {
        Order order = this.orders[slot];
        ICraftingLink link = order.link;
        order.link = null;
        order.key = null;
        settle(slot);
        if (link != null) {
            link.cancel();
            this.onChange.run();
        }
    }

    @Override
    public ImmutableSet<ICraftingLink> getRequestedJobs() {
        ImmutableSet.Builder<ICraftingLink> links = ImmutableSet.builder();
        for (Order order : this.orders) {
            if (order.link != null) {
                links.add(order.link);
            }
        }
        return links.build();
    }

    @Override
    public long insertCraftedItems(ICraftingLink link, AEKey what, long amount, Actionable mode) {
        for (int slot = 0; slot < this.orders.length; slot++) {
            if (this.orders[slot].link == link) {
                return this.receiver.accept(slot, what, amount, mode);
            }
        }
        return 0;
    }

    @Override
    public void jobStateChange(ICraftingLink link) {
        for (Order order : this.orders) {
            if (order.link == link) {
                order.link = null;
                order.state = State.NONE;
                IGridNode current = this.node.get();
                if (link.isCanceled() && current != null) {
                    // Cancelled by a player or a lost CPU: do not order again at once.
                    fail(order, current.getLevel().getGameTime());
                }
                this.onChange.run();
                return;
            }
        }
    }

    /** The raw node: AE2 drops orders whose requester has none, even during a short power cut. */
    @Nullable
    @Override
    public IGridNode getActionableNode() {
        return this.node.get();
    }

    void save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        for (int slot = 0; slot < this.orders.length; slot++) {
            Order order = this.orders[slot];
            if (order.link == null || order.key == null) {
                continue;
            }
            CompoundTag entry = new CompoundTag();
            entry.putInt("Slot", slot);
            var key = MeStorageTags.output(registries);
            order.key.toTagGeneric(key);
            entry.put("Key", key.buildResult());
            var link = MeStorageTags.output(registries);
            order.link.writeToNBT(link);
            entry.put("Link", link.buildResult());
            list.add(entry);
        }
        if (list.isEmpty()) {
            tag.remove(TAG_ORDERS);
        } else {
            tag.put(TAG_ORDERS, list);
        }
    }

    void load(CompoundTag tag, HolderLookup.Provider registries) {
        for (int slot = 0; slot < this.orders.length; slot++) {
            settle(slot);
            this.orders[slot].link = null;
            this.orders[slot].key = null;
            this.orders[slot].state = State.NONE;
        }
        for (Tag element : tag.getListOrEmpty(TAG_ORDERS)) {
            if (!(element instanceof CompoundTag entry)) continue;
            int slot = entry.getIntOr("Slot", -1);
            AEKey key = AEKey.fromTagGeneric(MeStorageTags.input(registries, entry.getCompoundOrEmpty("Key")));
            CompoundTag link = entry.getCompoundOrEmpty("Link");
            if (slot >= 0 && slot < this.orders.length && key != null && !link.isEmpty()) {
                this.orders[slot].key = key;
                this.orders[slot].link = StorageHelper.loadCraftingLink(MeStorageTags.input(registries, link), this);
                this.orders[slot].state = State.ORDERING;
            }
        }
    }
}
