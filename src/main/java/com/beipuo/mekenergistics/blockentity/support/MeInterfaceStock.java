package com.beipuo.mekenergistics.blockentity.support;

import appeng.api.config.Actionable;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.security.IActionSource;
import appeng.api.networking.storage.IStorageService;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.GenericStack;
import appeng.api.storage.MEStorage;
import appeng.api.storage.StorageHelper;
import com.beipuo.mekenergistics.blockentity.support.io.MeInputLayout;
import com.beipuo.mekenergistics.upgrade.MeAutomationStatus;
import com.beipuo.mekenergistics.upgrade.MeInterfaceConfig;
import com.beipuo.mekenergistics.upgrade.MeInterfaceInventory;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import mekanism.api.Action;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * Stock kept by the ME supply interface upgrade: the configured targets, the items currently held,
 * orders for what the network lacks, and leftovers the network would not take back.
 */
final class MeInterfaceStock {
    private static final String TAG_RECOVERY = "MeInterfaceRecovery";
    private static final String TAG_AUTO_CRAFTING = "MeInterfaceAutoCrafting";

    private final IActionSource actionSource;
    private final BooleanSupplier active;
    private final Runnable onChange;
    private final MeInterfaceConfig config;
    private final MeInterfaceInventory inventory;
    private final List<GenericStack> recovery = new ArrayList<>();
    private final MeInterfaceCrafting crafting;
    /** What the last restocking could not get from the network, per slot. */
    private final long[] shortfall = new long[MeInterfaceConfig.SLOT_COUNT];
    private boolean autoCrafting;

    MeInterfaceStock(IActionSource actionSource, Supplier<IGridNode> node, BooleanSupplier active,
            Runnable onChange) {
        this.active = active;
        this.actionSource = actionSource;
        this.onChange = onChange;
        this.config = new MeInterfaceConfig(onChange);
        this.inventory = new MeInterfaceInventory(onChange);
        this.crafting = new MeInterfaceCrafting(MeInterfaceConfig.SLOT_COUNT, node, actionSource, this::acceptCrafted, onChange);
    }

    MeInterfaceConfig config() {
        return this.config;
    }

    MeInterfaceInventory inventory() {
        return this.inventory;
    }

    MeInterfaceCrafting crafting() {
        return this.crafting;
    }

    boolean isAutoCrafting() {
        return this.autoCrafting;
    }

    void setAutoCrafting(boolean enabled) {
        if (enabled == this.autoCrafting) {
            return;
        }
        this.autoCrafting = enabled;
        if (!enabled) {
            this.crafting.cancelAll();
        }
        this.onChange.run();
    }

    /** Products of an order go straight into the slot; what it does not need stays in the network. */
    private long acceptCrafted(int slot, AEKey key, long amount, Actionable mode) {
        GenericStack configured = this.config.getStack(slot);
        GenericStack stocked = this.inventory.getStack(slot);
        // After the upgrade is removed nothing would empty the slot again.
        if (!this.active.getAsBoolean() || configured == null || !configured.what().equals(key) || stocked != null && !stocked.what().equals(key)) {
            return 0;
        }
        long missing = configured.amount() - (stocked == null ? 0 : stocked.amount());
        return missing <= 0 ? 0 : this.inventory.insert(slot, key, Math.min(amount, missing), mode);
    }

    /** Problems first, then running orders. */
    MeAutomationStatus status() {
        MeAutomationStatus ordering = null;
        for (int slot = 0; slot < this.config.size(); slot++) {
            GenericStack configured = this.config.getStack(slot);
            if (configured == null || this.shortfall[slot] <= 0) {
                continue;
            }
            MeInterfaceCrafting.State state = this.crafting.state(slot);
            if (this.autoCrafting && state == MeInterfaceCrafting.State.NONE && !needsOrder(configured, this.shortfall[slot])) {
                continue;
            }
            MeAutomationStatus status = MeAutomationStatus.of(switch (state) {
                case NONE -> MeAutomationStatus.Kind.MISSING;
                case NO_PATTERN -> MeAutomationStatus.Kind.NO_PATTERN_FOR;
                case ORDERING -> MeAutomationStatus.Kind.ORDERING;
                case FAILED -> MeAutomationStatus.Kind.ORDER_FAILED;
            }, configured.what(), this.shortfall[slot]);
            if (state != MeInterfaceCrafting.State.ORDERING) {
                return status;
            }
            ordering = ordering == null ? status : ordering;
        }
        return ordering != null ? ordering : MeAutomationStatus.of(this.config.hasConfiguredSlots()
                ? MeAutomationStatus.Kind.SUPPLIED : MeAutomationStatus.Kind.NOT_CONFIGURED);
    }

    boolean hasRecovery() {
        return !this.recovery.isEmpty();
    }

    /** True when nothing would be orphaned by removing the interface upgrade. */
    boolean isEmpty() {
        return this.inventory.isEmpty() && !hasRecovery();
    }

    /**
     * Retries buffered leftovers, moves the stocked row into the machine inputs, then refills that
     * row to its configured targets. Server side only.
     *
     * @param supplying false while the machine is switched off by redstone: nothing new is taken or
     *                  fed, but stock that is no longer configured still returns to the network
     * @param beside    what patterns bring into the same inputs, or null when there are none
     */
    boolean process(@Nullable IGrid grid, Level level, MeInputLayout layout, boolean supplying,
            @Nullable Set<AEKey> beside) {
        MEStorage network = networkStorage(grid);
        boolean changed = network != null && flushRecovery(network);
        if (!layout.isEmpty()) {
            for (int slot = 0; slot < this.inventory.size(); slot++) {
                changed |= moveToMachine(slot, network, layout, supplying, beside);
            }
        }
        if (network != null) {
            for (int slot = 0; slot < this.config.size(); slot++) {
                changed |= restock(slot, grid, network, supplying);
                order(slot, grid, network, level, supplying);
            }
        }
        return changed;
    }

    private boolean moveToMachine(int slot, @Nullable MEStorage network, MeInputLayout layout,
            boolean supplying, @Nullable Set<AEKey> beside) {
        GenericStack stocked = this.inventory.getStack(slot);
        if (stocked == null || stocked.amount() <= 0) {
            return false;
        }
        AEKey key = stocked.what();
        GenericStack configured = this.config.getStack(slot);
        if (configured == null || !configured.what().equals(key)) {
            return returnStock(slot, stocked, network);
        }
        if (!supplying) {
            return false;
        }
        long accepted = layout.supply(key, stocked.amount(), configured.amount(), beside, Action.SIMULATE);
        long extracted = accepted <= 0 ? 0 : this.inventory.extract(slot, key, accepted, Actionable.MODULATE);
        if (extracted <= 0) {
            return false;
        }
        long routed = layout.supply(key, extracted, configured.amount(), beside, Action.EXECUTE);
        long refused = extracted - routed;
        if (refused > 0) {
            long restored = this.inventory.insert(slot, key, refused, Actionable.MODULATE);
            returnToNetwork(key, refused - restored, network);
        }
        return routed > 0;
    }

    private static boolean needsOrder(GenericStack configured, long missing) {
        return missing > 0 && missing >= configured.amount() - configured.amount() / 2;
    }

    /**
     * Orders what the network does not hold at all. It waits until half the target is used up, so
     * that a machine taking single items does not start a crafting job for each of them.
     */
    private void order(int slot, IGrid grid, MEStorage network, Level level, boolean supplying) {
        GenericStack configured = this.config.getStack(slot);
        if (!this.autoCrafting || configured == null || !this.crafting.isFor(slot, configured.what())) {
            this.crafting.cancel(slot);
        }
        if (!this.autoCrafting || configured == null) {
            return;
        }
        long missing = this.shortfall[slot];
        AEKey key = configured.what();
        // The cached inventory may still count what restocking has just taken.
        if (supplying && needsOrder(configured, missing)
                && network.extract(key, 1, Actionable.SIMULATE, this.actionSource) <= 0) {
            this.crafting.request(slot, key, missing, grid, level);
        } else {
            this.crafting.settle(slot);
        }
    }

    private boolean restock(int slot, IGrid grid, MEStorage network, boolean supplying) {
        GenericStack configured = this.config.getStack(slot);
        GenericStack stocked = this.inventory.getStack(slot);
        this.shortfall[slot] = 0;
        if (configured == null || configured.amount() <= 0) {
            return stocked != null && returnStock(slot, stocked, network);
        }
        AEKey key = configured.what();
        boolean changed = false;
        if (stocked != null && !stocked.what().equals(key)) {
            changed = returnStock(slot, stocked, network);
            stocked = null;
        }
        if (!supplying) {
            return changed;
        }
        long missing = Math.max(0, configured.amount() - (stocked == null ? 0 : stocked.amount()));
        long capacity = this.inventory.insert(slot, key, missing, Actionable.SIMULATE);
        long extracted = capacity <= 0 ? 0
                : StorageHelper.poweredExtraction(grid.getEnergyService(), network, key, capacity, this.actionSource);
        this.shortfall[slot] = Math.max(0, capacity - Math.max(0, extracted));
        if (extracted <= 0) {
            return changed;
        }
        long inserted = this.inventory.insert(slot, key, extracted, Actionable.MODULATE);
        returnToNetwork(key, extracted - inserted, network);
        return true;
    }

    private boolean returnStock(int slot, GenericStack stocked, @Nullable MEStorage network) {
        long removed = this.inventory.extract(slot, stocked.what(), stocked.amount(), Actionable.MODULATE);
        returnToNetwork(stocked.what(), removed, network);
        return removed > 0;
    }

    /** Gives items back to the network and buffers whatever it rejects. */
    private void returnToNetwork(AEKey key, long amount, @Nullable MEStorage network) {
        if (amount <= 0) {
            return;
        }
        long inserted = network == null ? 0 : network.insert(key, amount, Actionable.MODULATE, this.actionSource);
        if (inserted < amount) {
            buffer(key, amount - inserted);
        }
    }

    private void buffer(AEKey key, long amount) {
        for (int i = 0; i < this.recovery.size(); i++) {
            GenericStack entry = this.recovery.get(i);
            if (entry.what().equals(key)) {
                long merged = entry.amount() > Long.MAX_VALUE - amount ? Long.MAX_VALUE : entry.amount() + amount;
                this.recovery.set(i, new GenericStack(key, merged));
                this.onChange.run();
                return;
            }
        }
        this.recovery.add(new GenericStack(key, amount));
        this.onChange.run();
    }

    private boolean flushRecovery(MEStorage network) {
        boolean changed = false;
        for (int i = this.recovery.size() - 1; i >= 0; i--) {
            GenericStack entry = this.recovery.get(i);
            long inserted = network.insert(entry.what(), entry.amount(), Actionable.MODULATE, this.actionSource);
            if (inserted <= 0) {
                continue;
            }
            changed = true;
            if (inserted >= entry.amount()) {
                this.recovery.remove(i);
            } else {
                this.recovery.set(i, new GenericStack(entry.what(), entry.amount() - inserted));
            }
        }
        if (changed) {
            this.onChange.run();
        }
        return changed;
    }

    @Nullable
    private static MEStorage networkStorage(@Nullable IGrid grid) {
        IStorageService service = grid == null ? null : grid.getService(IStorageService.class);
        return service == null ? null : service.getInventory();
    }

    void save(CompoundTag tag, HolderLookup.Provider registries) {
        this.config.save(tag, registries);
        this.inventory.save(tag, registries);
        this.crafting.save(tag, registries);
        tag.putBoolean(TAG_AUTO_CRAFTING, this.autoCrafting);
        if (this.recovery.isEmpty()) {
            tag.remove(TAG_RECOVERY);
            return;
        }
        ListTag list = new ListTag();
        for (GenericStack entry : this.recovery) {
            list.add(GenericStack.writeTag(registries, entry));
        }
        tag.put(TAG_RECOVERY, list);
    }

    void load(CompoundTag tag, HolderLookup.Provider registries) {
        this.config.load(tag, registries);
        this.inventory.load(tag, registries);
        this.crafting.load(tag, registries);
        this.autoCrafting = tag.getBoolean(TAG_AUTO_CRAFTING);
        this.recovery.clear();
        ListTag list = tag.getList(TAG_RECOVERY, CompoundTag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            try {
                GenericStack stack = GenericStack.readTag(registries, list.getCompound(i));
                if (stack != null && stack.what() != null && stack.amount() > 0) {
                    this.recovery.add(stack);
                }
            } catch (RuntimeException ignored) {
                // A corrupt recovery entry must never fail the machine load; skip it.
            }
        }
    }
}
