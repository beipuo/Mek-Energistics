package com.beipuo.mekenergistics.blockentity.support;

import appeng.api.config.Actionable;
import appeng.api.crafting.IPatternDetails;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.networking.GridHelper;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.IManagedGridNode;
import appeng.api.networking.energy.IEnergySource;
import appeng.api.networking.security.IActionSource;
import appeng.api.networking.storage.IStorageService;
import appeng.api.networking.ticking.IGridTickable;
import appeng.api.networking.ticking.TickRateModulation;
import appeng.api.networking.ticking.TickingRequest;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.GenericStack;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import appeng.api.storage.StorageHelper;
import com.beipuo.mekenergistics.MekEnergistics;
import com.beipuo.mekenergistics.blockentity.api.AeOutputMode;
import com.beipuo.mekenergistics.blockentity.api.MeAeMachine;
import com.beipuo.mekenergistics.blockentity.api.MePatternIoOwner;
import com.beipuo.mekenergistics.blockentity.api.MePatternIoVariant;
import com.beipuo.mekenergistics.blockentity.slot.MePatternInventorySlot;
import com.beipuo.mekenergistics.blockentity.support.io.MeInputLayout;
import com.beipuo.mekenergistics.blockentity.support.io.MeOutputPort;
import com.beipuo.mekenergistics.blockentity.support.io.MePatternIoAdapter;
import com.beipuo.mekenergistics.config.MekEnergisticsConfig;
import com.beipuo.mekenergistics.upgrade.MeAutomationStatus;
import com.beipuo.mekenergistics.upgrade.MeInterfaceConfig;
import com.beipuo.mekenergistics.upgrade.MeInterfaceInventory;
import com.beipuo.mekenergistics.upgrade.MeMachineMode;
import com.beipuo.mekenergistics.upgrade.MePassiveCraftingDispatcher;
import com.beipuo.mekenergistics.upgrade.MePassiveCraftingSettings;
import com.beipuo.mekenergistics.upgrade.MePassiveOrder;
import java.util.BitSet;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;
import me.ramidzkh.mekae2.ae2.MekanismKey;
import mekanism.api.chemical.ChemicalStack;
import mekanism.api.chemical.IChemicalTank;
import mekanism.api.energy.IEnergyContainer;
import mekanism.api.fluid.IExtendedFluidTank;
import mekanism.api.inventory.IInventorySlot;
import mekanism.common.capabilities.holder.slot.IInventorySlotHolder;
import mekanism.common.inventory.slot.BasicInventorySlot;
import mekanism.common.inventory.slot.InputInventorySlot;
import mekanism.common.inventory.slot.chemical.ChemicalInventorySlot;
import mekanism.common.tile.base.TileEntityMekanism;
import java.util.function.Predicate;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

public abstract class AbstractMeAeSupport<O extends MePatternIoOwner> {
    public static final int AE_PATTERN_SCHEMA = 2;
    private static final String TAG_PATTERN_SCHEMA = "AePatternSchema";
    private static final String TAG_PATTERN_TERMINAL_NAME = "PatternTerminalName";
    private static final String TAG_TERMINAL_VISIBLE = "PatternTerminalVisible";
    private static final String TAG_PATTERN_SLOT_PREFIX = "MePatternSlot";

    protected final O owner;
    protected final TileEntityMekanism ownerTile;
    protected final IActionSource actionSource;
    protected final List<BasicInventorySlot> patternSlots;
    private final List<BasicInventorySlot> patternSlotsView;
    protected final List<IPatternDetails> patterns = new ArrayList<>();
    private final List<IPatternDetails> patternsView = Collections.unmodifiableList(this.patterns);
    private final Set<IPatternDetails> patternLookup = new HashSet<>();
    private final Set<AEItemKey> patternDefinitions = new HashSet<>();
    private final Set<AEKey> patternInputKeys = new HashSet<>();
    /** Deferred cache recovery for block entities whose slots loaded before their Level was attached. */
    private boolean patternCacheNeedsRebuild;
    private boolean rebuildingPatternCache;
    private boolean updatingPatternSlots;
    protected final MeSmartPatternMultiplication smartPatternMultiplication = new MeSmartPatternMultiplication();
    private final MePassiveCraftingSettings passiveCraftingSettings = new MePassiveCraftingSettings();
    private Integer clientPassiveCraftingCards;
    private final MeInterfaceStock interfaceStock;
    private MeMachineMode clientMachineMode;

    protected int patternPriority;
    protected String patternTerminalName = "";
    protected boolean visibleInPatternAccessTerminal = true;

    private final MeAeNodeLifecycle<O> nodeLifecycle;

    protected AbstractMeAeSupport(O owner) {
        this.owner = owner;
        this.ownerTile = owner.getAeOwnerTile();
        this.actionSource = IActionSource.ofMachine(owner);
        this.interfaceStock = new MeInterfaceStock(this.actionSource, () -> getMainNode().getNode(), this::isInterfaceMode, () -> {
            forgetSuppliedKeys();
            this.owner.saveChanges();
            alertAeTicker();
        });
        this.nodeLifecycle = new MeAeNodeLifecycle<>(owner, this.ownerTile, () -> new AeTicker(), () -> rebuildPatternCache(false),
                this.interfaceStock.crafting());
        List<BasicInventorySlot> externalSlots = owner.getExternalPatternSlots();
        if (!externalSlots.isEmpty()) {
            this.patternSlots = externalSlots;
        } else {
            int slotCount = MekEnergisticsConfig.patternSlots();
            this.patternSlots = new ArrayList<>(slotCount);
            for (int i = 0; i < slotCount; i++) {
                this.patternSlots.add(MePatternInventorySlot.create(PatternDetailsHelper::isEncodedPattern, this::updatePatterns));
            }
        }
        this.patternSlotsView = Collections.unmodifiableList(this.patternSlots);
    }

    public final IManagedGridNode getMainNode() {
        return this.nodeLifecycle.getMainNode();
    }

    /**
     * @param side ignored — AE2 rejects any node that is not exposed on the side it asked for, and the
     *             node already carries the machine's real exposed faces.
     */
    public final IGridNode getLargeMachineGridNode(BlockPos position, Direction side) {
        return this.nodeLifecycle.getLargeMachineGridNode(position, side);
    }

    /** Wrapped once: the backing list is final, and the inventory queries this on every call. */
    public final List<BasicInventorySlot> getPatternSlots() {
        return this.patternSlotsView;
    }

    /**
     * Physical pattern I/O is structural: every port is a stateless wrapper holding a final
     * reference to a slot or tank that the owner creates once and never replaces. Rebuilding it
     * allocates a port per slot/tank plus the enclosing lists, and the tick path queries it about
     * nine times per machine, so it is built once and reused.
     *
     * <p>Only the structure is cached. {@link MePatternIoOwner#isPatternBusy()} is per-tick state
     * and is always read live.
     */
    private MeInputLayout cachedInputLayout;
    private List<? extends MeOutputPort> cachedOutputPorts;
    private final MeConfirmedDispatchCache dispatchCache = new MeConfirmedDispatchCache();
    /**
     * Output mode the cached structure was built for. Some owners (generic and infusing
     * machines) pick different input ports per output mode, and the mode can change through
     * paths that never call {@link #invalidatePatternIoCache()} (memory card paste, configurator
     * data, NBT load, client sync). Comparing one reference per lookup keeps the cache honest.
     */
    private AeOutputMode cachedIoMode;
    private Object cachedIoVariant;
    private Boolean lastPatternBusy;
    private final OutputRetry outputRetry = new OutputRetry();
    /** Game time since which queued inputs were refused by an empty machine; -1 while that is not the case. */
    private long refusedWhileEmptySince = -1;
    /** Game time since which a queued craft has no lanes, because the interface no longer supplies the rest. */
    private long withoutLanesSince = -1;
    private long nextLaneCheck;
    /** Keys of {@link #suppliedKeys()}; null after the configuration changed. */
    private Set<AEKey> cachedSuppliedKeys;
    private Set<AEKey> cachedKeysBesideSupply;
    private List<? extends MeOutputPort> cachedReturnedPorts = List.of();
    private Object returnedPortsOutputs;
    private Object returnedPortsInputs;

    private void invalidateIoCacheIfModeChanged() {
        Object variant = this.ownerTile instanceof MePatternIoVariant owner ? owner.getPatternIoVariant() : null;
        if (!Objects.equals(variant, this.cachedIoVariant)) {
            this.cachedIoVariant = variant;
            invalidatePatternIoCache();
        }
        if (this.owner instanceof MeAeMachine aeMachine) {
            AeOutputMode mode = aeMachine.getAeOutputMode();
            if (mode != this.cachedIoMode) {
                invalidatePatternIoCache();
                this.cachedIoMode = mode;
                // Outputs the old mode kept back may be allowed now.
                this.outputRetry.reset();
            }
        }
    }

    private MeInputLayout patternInputLayout() {
        invalidateIoCacheIfModeChanged();
        if (this.cachedInputLayout == null) {
            MeInputLayout layout = com.beipuo.mekenergistics.upgrade.NativeMachineIoProfiles.hasConfiguration(this.ownerTile)
                    ? com.beipuo.mekenergistics.upgrade.NativeMachineIoProfiles.inputLayout(this.ownerTile)
                    : this.owner.getPatternInputLayout();
            this.cachedInputLayout = layout.withSupply(this::suppliedKeys);
        }
        return this.cachedInputLayout;
    }

    private List<? extends MeOutputPort> patternOutputPorts() {
        invalidateIoCacheIfModeChanged();
        if (this.cachedOutputPorts == null) {
            this.cachedOutputPorts = List.copyOf(com.beipuo.mekenergistics.upgrade.NativeMachineIoProfiles.hasConfiguration(this.ownerTile)
                    ? com.beipuo.mekenergistics.upgrade.NativeMachineIoProfiles.outputPorts(this.ownerTile)
                    : this.owner.getPatternOutputPorts());
        }
        return this.cachedOutputPorts;
    }

    /** Drops the cached I/O structure; call if an owner ever swaps a slot or tank instance. */
    public final void invalidatePatternIoCache() {
        this.cachedInputLayout = null;
        this.cachedOutputPorts = null;
        this.dispatchCache.clear();
    }

    public final MePatternIoAdapter getPatternIoAdapter() {
        return new MePatternIoAdapter(patternInputLayout(), patternOutputPorts(), this.owner.isPatternBusy());
    }

    public final boolean isPatternBusy() {
        return this.smartPatternMultiplication.hasPendingWork() || this.owner.isPatternBusy();
    }

    /** Returns whether the exact pattern or a same-definition registered pattern is available. */
    public final boolean hasRegisteredPattern(IPatternDetails patternDetails) {
        return patternDetails != null
                && (this.patternDefinitions.contains(patternDetails.getDefinition()) || isExactPattern(patternDetails));
    }

    private boolean isExactPattern(IPatternDetails patternDetails) {
        // The list scan keeps addon patterns working whose hashCode does not match their equals.
        return this.patternLookup.contains(patternDetails) || this.patterns.contains(patternDetails);
    }

    /** Returns the physical input capacity available for a counted CPU submission. */
    public final long maxAcceptedCopies(KeyCounter[] oneCraftInputs) {
        if (oneCraftInputs == null || !this.nodeLifecycle.getMainNode().isActive() || isPatternBusy()) {
            return 0;
        }
        return patternInputLayout().maxAcceptedCopies(oneCraftInputs);
    }

    /**
     * Returns a conservative provider-level parallelism value when no concrete pattern inputs are
     * available. The counted admission path remains authoritative for the actual batch size.
     */
    public final int getAvailableParallelSlots() {
        return this.nodeLifecycle.getMainNode().isActive() && !isPatternBusy() ? 1 : 0;
    }

    /** Routes pre-scaled counted inputs without invoking Mek-Energistics smart multiplication. */
    public final boolean routeDataPatternInputs(KeyCounter[] scaledInputs) {
        return routeDataPatternInputs(null, scaledInputs);
    }

    public final boolean routeDataPatternInputs(@Nullable IPatternDetails pattern, KeyCounter[] scaledInputs) {
        if (scaledInputs == null || !this.nodeLifecycle.getMainNode().isActive() || isPatternBusy()) {
            return false;
        }
        return routePatternInputs(pattern, scaledInputs);
    }

    public final boolean pushPatternWithAdapter(IPatternDetails patternDetails, KeyCounter[] inputs) {
        if (!this.nodeLifecycle.getMainNode().isActive() || patternDetails == null || inputs == null
                || this.owner.isPatternBusy()) {
            return false;
        }
        if (this.smartPatternMultiplication.isRefunding()) {
            return false;
        }
        boolean smart = this.smartPatternMultiplication.isEnabled();
        SmartPatternRequest request = smart ? SmartPatternRequest.create(patternDetails, inputs) : null;
        if (request != null && !hasSingleCraftCapacity(request.toKeyCounters(1))) {
            return false;
        }
        boolean accepted = dispatchWithSmartPatternFallback(
                smart && isExactPattern(patternDetails),
                hasRegisteredPattern(patternDetails),
                this.smartPatternMultiplication,
                request,
                () -> {
                    MekEnergistics.LOGGER.warn(
                            "Disabling smart pattern multiplication for {} ({}): the crafting CPU pushed pattern {} "
                                    + "as a pre-batched or multi-key input set the smart queue cannot represent. "
                                    + "Re-enable it in the machine's pattern window once that CPU no longer pre-batches.",
                            this.owner.getGridNodePosition(), patternOwnerName(), patternDetails.getDefinition());
                    setSmartPatternMultiplicationEnabled(false);
                },
                () -> routePatternInputs(patternDetails, inputs));
        if (accepted) {
            this.owner.saveChanges();
            alertAeTicker();
        }
        return accepted;
    }

    /**
     * Compatibility fallback for CPU paths without the DataEnergistics counted-provider contract:
     * some addon CPUs pre-batch pattern inputs, but their multiplier cannot be coordinated with our
     * smart queue. If their input shape cannot be represented, disable this machine's multiplier
     * and accept the CPU-provided batch directly. Counted CPU integrations use their dedicated
     * admission contracts instead of this fallback.
     */
    static boolean dispatchWithSmartPatternFallback(boolean exactPattern, boolean registeredPattern,
            MeSmartPatternMultiplication multiplication, IPatternDetails patternDetails, KeyCounter[] inputs,
            Runnable disableMultiplication, BooleanSupplier directDispatch) {
        return dispatchWithSmartPatternFallback(exactPattern, registeredPattern, multiplication,
                SmartPatternRequest.create(patternDetails, inputs), disableMultiplication, directDispatch);
    }

    /** @param request the decoded push, or {@code null} when the smart queue cannot represent it */
    private static boolean dispatchWithSmartPatternFallback(boolean exactPattern, boolean registeredPattern,
            MeSmartPatternMultiplication multiplication, @Nullable SmartPatternRequest request,
            Runnable disableMultiplication, BooleanSupplier directDispatch) {
        if (!registeredPattern || multiplication.isRefunding()) {
            return false;
        }
        if (multiplication.isEnabled() && exactPattern && request != null) {
            return multiplication.enqueue(request);
        }
        if (multiplication.hasPendingWork()) {
            return false;
        }
        if (multiplication.isEnabled()) {
            disableMultiplication.run();
        }
        return directDispatch.getAsBoolean();
    }

    private boolean routePatternInputs(KeyCounter[] inputs) {
        return routePatternInputs(null, inputs);
    }

    private boolean routePatternInputs(@Nullable IPatternDetails pattern, KeyCounter[] inputs) {
        boolean changed = dispatchPatternInputs(patternInputLayout(), pattern, inputs);
        if (changed) {
            this.owner.saveChanges();
        }
        return changed;
    }

    private boolean dispatchPatternInputs(MeInputLayout layout, @Nullable IPatternDetails pattern, KeyCounter[] inputs) {
        return this.dispatchCache.route(layout, pattern, inputs,
                pattern != null && layout.supportsReusablePlan()
                        && returnedOutputPorts().stream().noneMatch(port -> port.amount() > 0));
    }

    public final void requestPendingPatternRefund() {
        if (this.ownerTile.getLevel() == null || this.ownerTile.getLevel().isClientSide) return;
        if (this.smartPatternMultiplication.requestRefund()) this.owner.saveChanges();
        alertAeTicker();
    }

    private boolean processPendingPatternRefund() {
        if (!this.smartPatternMultiplication.isRefunding()) return false;
        boolean changed = this.smartPatternMultiplication.refundPending(
                stack -> this.nodeLifecycle.getMainNode().isActive()
                        ? insertIntoNetwork(stack.what(), stack.amount()) : 0);
        if (changed) this.owner.saveChanges();
        return changed;
    }

    protected final boolean processSmartPatternViaAdapter() {
        if (!this.smartPatternMultiplication.hasQueuedInputs() || this.smartPatternMultiplication.isRefunding()) {
            this.refusedWhileEmptySince = -1;
            return false;
        }
        MeInputLayout layout = patternInputLayout();
        boolean busy = this.owner.isPatternBusy();
        if (this.lastPatternBusy == null || this.lastPatternBusy != busy) {
            this.smartPatternMultiplication.wake();
            this.lastPatternBusy = busy;
        }
        if (layout.isEmpty() || busy) {
            this.refusedWhileEmptySince = -1;
            return false;
        }
        boolean changed = processSmartPattern(new LayoutFeeder(layout));
        return releaseInputsRefusedByEmptyMachine(layout, changed) || releaseInputsWithoutLanes(layout) || changed;
    }

    private final class LayoutFeeder implements MeSmartPatternMultiplication.CapacityAwareFeeder {
        private final MeInputLayout layout;

        private LayoutFeeder(MeInputLayout layout) {
            this.layout = layout;
        }

        @Override
        public boolean feed(KeyCounter[] inputs) {
            return dispatchPatternInputs(this.layout, null, inputs);
        }

        @Override
        public boolean feed(AEKey definition, KeyCounter[] inputs) {
            IPatternDetails pattern = patterns.stream().filter(candidate -> candidate.getDefinition().equals(definition))
                    .findFirst().orElse(null);
            return dispatchPatternInputs(this.layout, pattern, inputs);
        }

        @Override
        public long maxAcceptedCopies(KeyCounter[] oneCraftInputs) {
            return this.layout.maxAcceptedCopies(oneCraftInputs);
        }

        @Override
        public long inputStamp() {
            return this.layout.contentStamp();
        }
    }

    /**
     * How long an empty machine must keep refusing a queued craft before its inputs are returned.
     * Long enough for a player to finish reconfiguring the machine.
     */
    static final int REFUSED_INPUT_RELEASE_TICKS = 200;
    private static final int LANE_CHECK_TICKS = 20;

    /**
     * Returns queued inputs that can never be fed. A machine with nothing in any input has nothing
     * left to consume, so a craft it refuses in that state would keep the machine busy forever and
     * block every other pattern (#29, #35). What the interface keeps stocked does not count, it never
     * runs out. Crafts waiting behind leftovers are kept: those can still proceed once the leftovers
     * are used up or dumped.
     */
    private boolean releaseInputsRefusedByEmptyMachine(MeInputLayout layout, boolean fed) {
        Level level = this.ownerTile.getLevel();
        if (level == null || fed || !this.smartPatternMultiplication.hasQueuedInputs()
                || !layout.holdsOnlySupplied()) {
            this.refusedWhileEmptySince = -1;
            return false;
        }
        long now = level.getGameTime();
        if (this.refusedWhileEmptySince < 0 || now < this.refusedWhileEmptySince) {
            this.refusedWhileEmptySince = now;
            return false;
        }
        if (now - this.refusedWhileEmptySince < REFUSED_INPUT_RELEASE_TICKS) {
            return false;
        }
        this.refusedWhileEmptySince = -1;
        if (hasOccupiedInputSlot()) {
            return false;
        }
        return releaseQueued(oneCraft -> layout.maxAcceptedCopies(oneCraft) <= 0);
    }

    /**
     * Returns queued crafts that relied on the interface for an input it no longer supplies. Unlike
     * above the machine may still hold the rest of that input, which nothing would ever use up.
     */
    private boolean releaseInputsWithoutLanes(MeInputLayout layout) {
        Level level = this.ownerTile.getLevel();
        long now = level == null ? 0 : level.getGameTime();
        if (level == null || now < this.nextLaneCheck && this.nextLaneCheck - now <= LANE_CHECK_TICKS) {
            return false;
        }
        this.nextLaneCheck = now + LANE_CHECK_TICKS;
        if (!this.smartPatternMultiplication.hasUnroutable(oneCraft -> !layout.hasLanesFor(oneCraft))) {
            this.withoutLanesSince = -1;
            return false;
        }
        if (this.withoutLanesSince < 0 || now < this.withoutLanesSince) {
            this.withoutLanesSince = now;
        }
        if (now - this.withoutLanesSince < REFUSED_INPUT_RELEASE_TICKS) {
            return false;
        }
        this.withoutLanesSince = -1;
        return releaseQueued(oneCraft -> !layout.hasLanesFor(oneCraft));
    }

    private boolean releaseQueued(Predicate<KeyCounter[]> unroutable) {
        List<AEKey> released = this.smartPatternMultiplication.releaseUnroutable(unroutable);
        if (released.isEmpty()) {
            return false;
        }
        MekEnergistics.LOGGER.warn("{} at {} cannot accept the queued inputs of {}; returning them to the "
                        + "ME network. Check the pattern, then cancel and restart the crafting job.",
                patternOwnerName(), this.owner.getGridNodePosition(), released);
        this.owner.saveChanges();
        alertAeTicker();
        return true;
    }

    /** The layout covers the current mode only; a mode switch can hide an input slot that is still filled. */
    private boolean hasOccupiedInputSlot() {
        Set<AEKey> supplied = suppliedKeys();
        return this.ownerTile instanceof TileEntityMekanism machine
                && MePatternSlotTransfer.machineSlots(machine, machine.getInventorySlots(null)).stream()
                        .anyMatch(slot -> slot instanceof InputInventorySlot && !slot.isEmpty()
                                && !supplied.contains(AEItemKey.of(slot.getStack())));
    }

    public final boolean hasPatternOutputBacklog(
            AeOutputMode mode) {
        return hasOutputBacklog(mode, returnedOutputPorts());
    }

    /** What the interface keeps in the machine, so that patterns may leave it out. */
    private Set<AEKey> suppliedKeys() {
        if (!isInterfaceMode()) {
            return Set.of();
        }
        if (this.cachedSuppliedKeys != null) {
            return this.cachedSuppliedKeys;
        }
        Set<AEKey> keys = new HashSet<>(this.interfaceStock.config().keys());
        for (AEKey key : List.copyOf(keys)) {
            GenericStack converted = conversion(key);
            if (converted != null) {
                keys.add(converted.what());
            }
        }
        this.cachedSuppliedKeys = keys;
        return keys;
    }

    /** Everything that shares the inputs while patterns run beside the interface; null otherwise. */
    @Nullable
    private Set<AEKey> keysBesideSupply() {
        if (isInterfaceOnly()) {
            return null;
        }
        if (this.cachedKeysBesideSupply == null) {
            this.cachedKeysBesideSupply = new HashSet<>(suppliedKeys());
            this.cachedKeysBesideSupply.addAll(this.patternInputKeys);
        }
        return this.cachedKeysBesideSupply;
    }

    private void forgetSuppliedKeys() {
        this.cachedSuppliedKeys = null;
        this.cachedKeysBesideSupply = null;
    }

    private static boolean hasOutputBacklog(AeOutputMode mode, List<? extends MeOutputPort> outputs) {
        for (MeOutputPort output : outputs) {
            // Amount first: reading the key of a filled output allocates.
            AEKey key = output.amount() > 0 ? output.key() : null;
            if (key != null && outputModeAllows(mode, key)) {
                return true;
            }
        }
        return false;
    }

    public final boolean drainPatternOutputs(
            AeOutputMode mode) {
        return drainOutputPorts(mode, returnedOutputPorts());
    }

    /**
     * Pattern-mode work of one block-entity tick: outputs leave first, and new inputs enter only
     * once nothing is waiting to leave.
     */
    protected final boolean processPatternModeTick(MeAeMachine machine, AeOutputMode mode, boolean sendUpdatePacket) {
        if (isInterfaceMode()) {
            // Only the AE ticker supplies the machine.
            wakeAeTickerIfIdle();
            if (isInterfaceOnly()) {
                return sendUpdatePacket;
            }
        } else if (this.interfaceStock.crafting().hasOrders()) {
            // The interface upgrade was removed while an order was running.
            this.interfaceStock.crafting().cancelAll();
        }
        boolean changed = sendUpdatePacket;
        if (hasPatternOutputBacklog(mode)) {
            if (this.outputRetry.delayed()) {
                return changed;
            }
            boolean drained = drainPatternOutputs(mode);
            this.outputRetry.finish(drained);
            changed |= drained;
            if (drained) {
                this.smartPatternMultiplication.wake();
            }
            if (hasPatternOutputBacklog(mode)) {
                return changed;
            }
        } else {
            this.outputRetry.reset();
        }
        if (machine.hasPassiveCraftingUpgrade()) {
            setSmartPatternMultiplicationEnabled(false);
            changed |= processSmartPatternViaAdapter();
            if (!this.smartPatternMultiplication.hasPendingWork()) {
                changed |= processPassiveCrafting(machine.getPassiveCraftingCards());
            }
        } else {
            changed |= processSmartPatternViaAdapter();
        }
        return changed;
    }

    /** The output mode with the corrections of the machine type applied. */
    protected abstract AeOutputMode effectiveOutputMode();

    /** Work of one AE grid tick; shared by every owner family. */
    protected final boolean processOutputTick(AeOutputMode mode) {
        boolean changed = processInterfaceMode();
        if (isInterfaceOnly()) {
            // Crafts accepted before the pattern provider card was removed still enter the machine.
            return processSmartPatternViaAdapter() || changed;
        }
        changed |= drainPatternOutputs(mode);
        if (!hasPatternOutputBacklog(mode)) {
            changed |= processSmartPatternViaAdapter();
        }
        return changed;
    }

    protected final boolean hasOutputTickWork(AeOutputMode mode) {
        return this.smartPatternMultiplication.hasPendingWork() || hasInterfaceWork()
                || !isInterfaceOnly() && hasPatternOutputBacklog(mode);
    }

    /**
     * Spaces out block-entity attempts to empty outputs into a network that takes nothing. Each
     * attempt walks the whole ME storage, and the AE ticker already backs off the same way.
     */
    static final class OutputRetry {
        private int countdown;
        private int delay;

        boolean delayed() {
            if (this.countdown <= 0) {
                return false;
            }
            this.countdown--;
            return true;
        }

        void finish(boolean progressed) {
            if (progressed) {
                reset();
                return;
            }
            this.delay = Math.min(MAX_IDLE_TICK_RATE, Math.max(1, this.delay * 2));
            this.countdown = this.delay;
        }

        void reset() {
            this.countdown = 0;
            this.delay = 0;
        }
    }

    public final IInventorySlotHolder withPatternSlots(IInventorySlotHolder original) {
        if (original instanceof MePatternSlotInventoryHolder) {
            return original;
        }
        return new PatternSlotHolder(original, this.patternSlots);
    }

    public final List<IPatternDetails> getAvailablePatterns() {
        ensurePatternCacheReady();
        return this.patternsView;
    }

    /**
     * Pattern slots can be restored before a Mekanism block entity has a Level. AE2's pattern
     * decoder needs that Level, so an early rebuild would otherwise clear the cache permanently.
     * Rebuild lazily once the owner is attached to a live level and keep the provider update
     * inside the same guard to avoid recursion through AE2's crafting service.
     */
    private void ensurePatternCacheReady() {
        if (!this.patternCacheNeedsRebuild || this.rebuildingPatternCache || this.ownerTile.getLevel() == null) {
            return;
        }
        this.rebuildingPatternCache = true;
        try {
            rebuildPatternCache(false);
        } finally {
            this.rebuildingPatternCache = false;
        }
    }

    public final int getPatternPriority() {
        return this.patternPriority;
    }

    public final String getPatternTerminalName() {
        return MePatternTerminalNames.get(this.ownerTile, this.patternTerminalName);
    }

    public final void setPatternTerminalName(String name) {
        if (!MePatternTerminalNames.set(this.ownerTile, name, this.patternTerminalName)) {
            return;
        }
        this.patternTerminalName = com.beipuo.mekenergistics.blockentity.api.MeAeMachine.sanitizePatternTerminalName(name);
        requestCraftingUpdate();
    }

    public final boolean isVisibleInPatternAccessTerminal() {
        return this.visibleInPatternAccessTerminal;
    }

    public final void setVisibleInPatternAccessTerminal(boolean visible) {
        if (this.visibleInPatternAccessTerminal == visible) {
            return;
        }
        this.visibleInPatternAccessTerminal = visible;
        requestCraftingUpdate();
        this.owner.saveChanges();
    }

    public final void createOnFirstTick() {
        this.nodeLifecycle.createOnFirstTick();
    }

    public final void refreshAfterWorldMutation() {
        GridHelper.onFirstTick(this.ownerTile, tile -> {
            this.nodeLifecycle.create();
            rebuildPatternCache(false);
            Level level = this.ownerTile.getLevel();
            if (level == null || level.isClientSide()) {
                return;
            }
            BlockPos pos = this.ownerTile.getBlockPos();
            level.invalidateCapabilities(pos);
            for (Direction direction : Direction.values()) {
                level.invalidateCapabilities(pos.relative(direction));
            }
            level.updateNeighborsAt(pos, this.ownerTile.getBlockState().getBlock());
        });
    }

    public final void create(Level level, BlockPos pos) {
        this.nodeLifecycle.create(level, pos);
    }

    /** Keeps every node of the machine attributed to the same player for AE2's security checks. */
    public final void setOwningPlayer(net.minecraft.server.level.ServerPlayer player) {
        this.nodeLifecycle.setOwningPlayer(player);
    }

    public final void destroyNode() {
        this.interfaceStock.crafting().dropCalculations();
        this.nodeLifecycle.destroyNode();
    }

    public final IGrid getGrid() {
        return this.nodeLifecycle.getGrid();
    }

    /** Refills every local FE buffer before Mekanism evaluates machine work for this tick. */
    public final void refillLocalEnergyBuffers() {
        if (isInterfaceOnly()) {
            return;
        }
        IGrid grid = getGrid();
        if (grid == null) {
            return;
        }
        for (IEnergyContainer energyContainer : this.ownerTile.getEnergyContainers(null)) {
            MeNetworkEnergyHelper.refillLocalEnergy(energyContainer, grid, this.actionSource);
        }
    }

    public final boolean isSmartPatternMultiplicationEnabled() {
        return !isInterfaceOnly() && this.smartPatternMultiplication.isEnabled();
    }

    public final void setSmartPatternMultiplicationEnabled(boolean enabled) {
        if (this.smartPatternMultiplication.isEnabled() == enabled) {
            return;
        }
        this.smartPatternMultiplication.setEnabled(enabled);
        this.owner.saveChanges();
        alertAeTicker();
    }

    public final MePassiveCraftingSettings getPassiveCraftingSettings() {
        return passiveCraftingSettings;
    }

    public final Integer getClientPassiveCraftingCards() {
        return clientPassiveCraftingCards;
    }

    public final void setClientPassiveCraftingCards(int cards) {
        clientPassiveCraftingCards = cards;
    }

    private MeMachineMode machineMode() {
        return this.owner instanceof MeAeMachine aeMachine ? MeAeMachine.modeOf(aeMachine) : MeMachineMode.PATTERN_PROVIDER;
    }

    /** True while the ME supply interface upgrade works, alone or beside the pattern provider. */
    public final boolean isInterfaceMode() {
        return machineMode().isOutputInterface();
    }

    /** True while the ME supply interface upgrade has the machine to itself. */
    public final boolean isInterfaceOnly() {
        return machineMode().isInterfaceOnly();
    }

    public final int machineModeId() {
        return machineMode().ordinal();
    }

    /** The mode last sent to an open screen; the client does not always know the installed cards. */
    public final MeMachineMode getClientMachineMode() {
        return this.clientMachineMode;
    }

    public final void setClientMachineMode(int id) {
        this.clientMachineMode = MeMachineMode.byId(id);
    }

    /** Called when an ME upgrade was installed or removed. */
    public final void onUpgradesChanged() {
        // With the interface card the node stays while the pattern provider card comes or goes.
        this.nodeLifecycle.requestCraftingUpdate();
        alertAeTicker();
    }

    public final MeInterfaceConfig getInterfaceConfig() {
        return this.interfaceStock.config();
    }

    public final MeInterfaceInventory getInterfaceInventory() {
        return this.interfaceStock.inventory();
    }

    public final boolean hasInterfaceRecovery() {
        return this.interfaceStock.hasRecovery();
    }

    /** True when uninstalling the interface upgrade cannot orphan stocked or buffered items. */
    /** Items held outside the machine's own inventory, which a plain block drop would not carry. */
    final boolean holdsBufferedItems() {
        return this.smartPatternMultiplication.hasPendingWork() || !this.interfaceStock.isEmpty()
                || this.passiveCraftingSettings.hasRecoverableRemainders() || !this.hiddenPatternSlotTags.isEmpty();
    }

    public final boolean canRemoveInterfaceUpgrade() {
        return this.interfaceStock.isEmpty();
    }

    /** Interface mode has work when there is an output backlog, buffered remainders, or any
     * configured supply slot worth retrying. */
    public final boolean hasInterfaceWork() {
        return isInterfaceMode() && (!this.interfaceStock.isEmpty()
                || this.interfaceStock.config().hasConfiguredSlots()
                || this.interfaceStock.crafting().hasOrders()
                || isInterfaceOnly() && hasOutputBacklog(AeOutputMode.ALL, returnedOutputPorts()));
    }

    /**
     * Outputs that return to ME. An infuser lists its chemical tank as an output too, for converting
     * items to chemicals; while the interface feeds that tank, emptying it would undo the supply.
     */
    private List<? extends MeOutputPort> returnedOutputPorts() {
        List<? extends MeOutputPort> outputs = patternOutputPorts();
        if (!isInterfaceMode()) {
            return outputs;
        }
        MeInputLayout layout = patternInputLayout();
        if (this.returnedPortsOutputs != outputs || this.returnedPortsInputs != layout) {
            this.cachedReturnedPorts = outputs.stream().filter(port -> !layout.fills(port.container())).toList();
            this.returnedPortsOutputs = outputs;
            this.returnedPortsInputs = layout;
        }
        return this.cachedReturnedPorts;
    }

    /** Supplies the machine; with no patterns beside it the interface also returns the outputs. */
    public final boolean processInterfaceMode() {
        if (!isInterfaceMode()) {
            return false;
        }
        boolean changed = this.interfaceStock.process(getGrid(), this.ownerTile.getLevel(), patternInputLayout(),
                isEnabledByRedstone(), keysBesideSupply());
        return isInterfaceOnly() && drainOutputPorts(AeOutputMode.ALL, returnedOutputPorts()) || changed;
    }

    public final void setPassiveCraftingSettings(int intervalTicks, long multiplier) {
        passiveCraftingSettings.set(intervalTicks, multiplier);
        this.owner.saveChanges();
    }

    public final void setPassiveStockTarget(long low, long high) {
        this.passiveCraftingSettings.setStockTarget(low, high);
        this.owner.saveChanges();
    }

    public final void setPassiveReserve(long reserve, MePassiveOrder order) {
        this.passiveCraftingSettings.setReserve(reserve);
        this.passiveCraftingSettings.setOrder(order);
        this.owner.saveChanges();
    }

    public final boolean isInterfaceAutoCrafting() {
        return this.interfaceStock.isAutoCrafting();
    }

    public final void setInterfaceAutoCrafting(boolean enabled) {
        this.interfaceStock.setAutoCrafting(enabled);
    }

    /** What the machine's automation is doing or waiting for; null when there is nothing to tell. */
    @Nullable
    public final MeAutomationStatus automationStatus() {
        MeAutomationStatus patterns = isInterfaceOnly() ? null : patternStatus();
        if (!isInterfaceMode()) {
            return patterns;
        }
        MeAutomationStatus supply = interfaceStatus();
        return patterns == null || supply.kind().isProblem() ? supply : patterns;
    }

    /** Status of the interface window. */
    public final MeAutomationStatus interfaceStatus() {
        MeAutomationStatus shared = machineStatus();
        return shared != null ? shared : this.interfaceStock.status();
    }

    /** Status of the pattern window. */
    @Nullable
    public final MeAutomationStatus patternStatus() {
        MeAutomationStatus shared = machineStatus();
        if (shared != null) {
            return shared;
        }
        if (this.smartPatternMultiplication.hasPendingWork()) {
            return MeAutomationStatus.of(MeAutomationStatus.Kind.MACHINE_FULL);
        }
        return hasPassiveCrafting() ? this.passiveCraftingSettings.status() : null;
    }

    private boolean hasPassiveCrafting() {
        return this.owner instanceof MeAeMachine machine && machine.hasPassiveCraftingUpgrade();
    }

    /** What stops every upgrade of the machine at once, or null. */
    @Nullable
    private MeAutomationStatus machineStatus() {
        if (!getMainNode().isActive()) {
            return MeAutomationStatus.of(MeAutomationStatus.Kind.OFFLINE);
        }
        AeOutputMode mode = isInterfaceOnly() ? AeOutputMode.ALL : effectiveOutputMode();
        for (MeOutputPort output : returnedOutputPorts()) {
            AEKey key = output.amount() > 0 ? output.key() : null;
            if (key != null && outputModeAllows(mode, key) && getNetworkStorage(getGrid())
                    .insert(key, output.amount(), Actionable.SIMULATE, this.actionSource) <= 0) {
                return MeAutomationStatus.of(MeAutomationStatus.Kind.OUTPUT_BLOCKED, key, output.amount());
            }
        }
        return (isInterfaceMode() || hasPassiveCrafting()) && !isEnabledByRedstone()
                ? MeAutomationStatus.of(MeAutomationStatus.Kind.REDSTONE) : null;
    }

    private boolean processPassiveCrafting(int cards) {
        if (this.smartPatternMultiplication.isEnabled()) {
            setSmartPatternMultiplicationEnabled(false);
        }
        // A machine switched off by its redstone setting must not keep pulling inputs.
        if (!isEnabledByRedstone() || !passiveCraftingSettings.tick() || this.ownerTile.getLevel() == null
                || this.ownerTile.getLevel().isClientSide || isPatternBusy()) {
            return false;
        }
        IGrid grid = getGrid();
        MEStorage storage = getNetworkStorage(grid);
        if (storage == null) {
            return false;
        }
        if (MekEnergisticsConfig.passiveCraftingUsesEnergy()) {
            storage = new MePoweredStorage(storage, grid.getEnergyService());
        }
        boolean changed = MePassiveCraftingDispatcher.submitAvailable(
                this.patterns,
                Math.min(passiveCraftingSettings.multiplier(), MePassiveCraftingSettings.copyLimit(cards)), this.ownerTile.getLevel(), storage,
                this.actionSource, passiveMachine(grid.getEnergyService(),
                        grid.getStorageService()), this.passiveCraftingSettings);
        // A run that only moved leftovers into the recovery buffer must be saved as well.
        if (changed || this.passiveCraftingSettings.hasRecoverableRemainders()) {
            this.owner.saveChanges();
        }
        return changed;
    }

    /**
     * The redstone setting alone. {@code canFunction()} is also false between two pulses, while the
     * machine still works off earlier ones, and for machines that currently lack sunlight.
     */
    private boolean isEnabledByRedstone() {
        return switch (this.ownerTile.getControlType()) {
            case HIGH -> this.ownerTile.isPowered();
            case LOW -> !this.ownerTile.isPowered();
            case DISABLED, PULSE -> true;
        };
    }

    private MePassiveCraftingDispatcher.Machine passiveMachine(IEnergySource energy, IStorageService network) {
        MeInputLayout layout = patternInputLayout();
        return new MePassiveCraftingDispatcher.Machine() {
            private KeyCounter held;

            @Override
            public long capacity(KeyCounter[] oneCraftInputs) {
                return layout.maxAcceptedCopies(oneCraftInputs);
            }

            @Override
            public KeyCounter contents() {
                return machineContents();
            }

            @Override
            public GenericStack conversion(AEKey item) {
                return AbstractMeAeSupport.this.conversion(item);
            }

            @Override
            public boolean canPay(KeyCounter[] inputs) {
                return !MekEnergisticsConfig.passiveCraftingUsesEnergy() || MePoweredStorage.canPay(energy, inputs);
            }

            @Override
            public boolean submit(KeyCounter[] inputs) {
                return routeDataPatternInputs(inputs);
            }

            @Override
            public boolean submit(IPatternDetails pattern, KeyCounter[] inputs) {
                return routeDataPatternInputs(pattern, inputs);
            }

            @Override
            public boolean isWorking() {
                return ownerTile.getActive();
            }

            @Override
            public double stock(AEKey product) {
                if (this.held == null) {
                    this.held = machineContents();
                }
                return ((double) network.getCachedInventory().get(product) + this.held.get(product)) / Math.max(1, product.getAmountPerUnit());
            }
        };
    }

    /** The chemical one item turns into inside the machine, or null. */
    @Nullable
    private GenericStack conversion(AEKey item) {
        ChemicalStack chemical = item instanceof AEItemKey key && this.ownerTile.canHandleChemicals()
                ? ChemicalInventorySlot.getPotentialConversion(this.ownerTile.getLevel(), key.toStack(1))
                : ChemicalStack.EMPTY;
        return chemical.isEmpty() ? null : new GenericStack(MekanismKey.of(chemical), chemical.getAmount());
    }

    /** Everything in the machine's own slots and tanks: inputs being processed and finished outputs. */
    private KeyCounter machineContents() {
        KeyCounter contents = new KeyCounter();
        if (this.ownerTile.hasInventory()) {
            for (IInventorySlot slot : MePatternSlotTransfer.machineSlots(this.ownerTile,
                    this.ownerTile.getInventorySlots(null))) {
                if (!slot.isEmpty()) {
                    contents.add(AEItemKey.of(slot.getStack()), slot.getCount());
                }
            }
        }
        if (this.ownerTile.canHandleChemicals()) {
            for (IChemicalTank tank : this.ownerTile.getChemicalTanks(null)) {
                if (!tank.isEmpty()) {
                    contents.add(MekanismKey.of(tank.getStack()), tank.getStored());
                }
            }
        }
        if (this.ownerTile.canHandleFluid()) {
            for (IExtendedFluidTank tank : this.ownerTile.getFluidTanks(null)) {
                if (!tank.isEmpty()) {
                    contents.add(AEFluidKey.of(tank.getFluid()), tank.getFluidAmount());
                }
            }
        }
        return contents;
    }

    private boolean hasSingleCraftCapacity(KeyCounter[] oneCraftInputs) {
        return oneCraftInputs != null && patternInputLayout().maxAcceptedCopies(oneCraftInputs) >= 1;
    }

    public final boolean enqueueSmartPattern(IPatternDetails patternDetails, KeyCounter[] inputHolder) {
        if (!this.nodeLifecycle.getMainNode().isActive() || this.owner.isPatternBusy()
                || !hasRegisteredPattern(patternDetails)
                || !hasSingleCraftCapacity(this.smartPatternMultiplication.oneCraftInputs(patternDetails, inputHolder))
                || !this.smartPatternMultiplication.enqueue(patternDetails, inputHolder)) {
            return false;
        }
        this.owner.saveChanges();
        alertAeTicker();
        return true;
    }

    public final boolean drainOutputPorts(AeOutputMode mode,
            List<? extends MeOutputPort> outputPorts) {
        boolean changed = drainOutputPorts(mode, outputPorts, this::insertIntoNetwork, this.dispatchCache::returned);
        this.dispatchCache.finish();
        if (changed) {
            this.owner.saveChanges();
        }
        return changed;
    }

    static boolean drainOutputPorts(AeOutputMode mode,
            List<? extends MeOutputPort> outputPorts, BiFunction<AEKey, Long, Long> networkInserter) {
        return drainOutputPorts(mode, outputPorts, networkInserter, (key, amount) -> {});
    }

    private static boolean drainOutputPorts(AeOutputMode mode,
            List<? extends MeOutputPort> outputPorts, BiFunction<AEKey, Long, Long> networkInserter,
            java.util.function.BiConsumer<AEKey, Long> returned) {
        boolean changed = false;
        for (MeOutputPort output : outputPorts) {
            long available = output.amount();
            AEKey key = available > 0 ? output.key() : null;
            if (key == null || !outputModeAllows(mode, key)) {
                continue;
            }
            long transferred = output.transfer(key, available, networkInserter);
            if (transferred > 0) {
                returned.accept(key, transferred);
                changed = true;
            }
        }
        return changed;
    }

    private static boolean outputModeAllows(
            AeOutputMode mode, AEKey key) {
        return key instanceof AEItemKey ? mode.items()
                : key instanceof AEFluidKey ? mode.fluids() : mode.chemicals();
    }

    public boolean processSmartPattern(MeSmartPatternMultiplication.Feeder feeder) {
        boolean changed = this.smartPatternMultiplication.processNext(feeder);
        if (changed) {
            this.owner.saveChanges();
            if (this.smartPatternMultiplication.hasPendingWork()) {
                alertAeTicker();
            }
        }
        return changed;
    }

    public final void alertAeTicker() {
        this.nodeLifecycle.alertAeTicker();
    }

    protected final long insertIntoNetwork(AEKey key, long amount) {
        IGrid grid = getGrid();
        MEStorage storage = getNetworkStorage(grid);
        return storage == null || key == null || amount <= 0 ? 0
                : StorageHelper.poweredInsert(grid.getEnergyService(), storage, key, amount, this.actionSource);
    }

    protected final MEStorage getNetworkStorage(IGrid grid) {
        IStorageService storageService = grid == null ? null : grid.getService(IStorageService.class);
        return storageService == null ? null : storageService.getInventory();
    }

    public final void updatePatterns() {
        if (!this.updatingPatternSlots) {
            rebuildPatternCache(true);
        }
    }

    private void rebuildPatternCache(boolean saveChanges) {
        if (this.ownerTile.getLevel() == null) {
            this.patternCacheNeedsRebuild = true;
            this.nodeLifecycle.markCraftingUpdatePending();
            return;
        }
        clearPatterns();
        for (BasicInventorySlot patternSlot : this.patternSlots) {
            ItemStack stack = patternSlot.getStack();
            if (!stack.isEmpty()) {
                IPatternDetails pattern = MePatternDecodeHelper.safeDecode(stack, this.ownerTile.getLevel(),
                        this.ownerTile.getBlockPos(), patternOwnerName());
                if (pattern != null) {
                    addPattern(pattern);
                }
            }
        }
        this.patternCacheNeedsRebuild = false;
        requestCraftingUpdate();
        if (saveChanges) {
            this.owner.saveChanges();
        }
    }

    private void clearPatterns() {
        this.patterns.clear();
        this.patternLookup.clear();
        this.patternDefinitions.clear();
        this.patternInputKeys.clear();
        this.cachedKeysBesideSupply = null;
    }

    private void addPattern(IPatternDetails pattern) {
        this.patterns.add(pattern);
        this.patternLookup.add(pattern);
        if (pattern.getDefinition() != null) {
            this.patternDefinitions.add(pattern.getDefinition());
        }
        for (IPatternDetails.IInput input : pattern.getInputs()) {
            for (GenericStack possible : input.getPossibleInputs()) {
                this.patternInputKeys.add(possible.what());
            }
        }
        this.cachedKeysBesideSupply = null;
    }

    /**
     * Applies a change to many pattern slots and rebuilds the pattern cache once. Every slot write
     * notifies {@link #updatePatterns()}, which would otherwise decode all patterns per slot.
     */
    public final void updatePatternSlots(Runnable change) {
        if (this.updatingPatternSlots) {
            change.run();
            return;
        }
        this.updatingPatternSlots = true;
        try {
            change.run();
        } finally {
            this.updatingPatternSlots = false;
        }
        updatePatterns();
    }

    protected abstract String patternOwnerName();

    protected abstract boolean hasAeOutputWork();

    /** Runs one AE-tick worth of output/interface work; returns whether anything changed. */
    protected abstract boolean processAeOutputWork();

    private void requestCraftingUpdate() {
        this.nodeLifecycle.requestCraftingUpdate();
    }

    protected final void saveCommon(CompoundTag tag, HolderLookup.Provider registries) {
        save(tag, registries);
        saveSlots(tag, registries);
    }

    public final void save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt("PatternPriority", this.patternPriority);
        this.smartPatternMultiplication.saveConfig(tag);
        this.passiveCraftingSettings.save(tag, registries);
        this.interfaceStock.save(tag, registries);
        tag.putBoolean(TAG_TERMINAL_VISIBLE, this.visibleInPatternAccessTerminal);
        tag.remove(TAG_PATTERN_TERMINAL_NAME);
        saveNode(tag);
    }

    public final void saveSlots(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt(TAG_PATTERN_SCHEMA, AE_PATTERN_SCHEMA);
        for (int i = 0; i < this.patternSlots.size(); i++) {
            tag.put(TAG_PATTERN_SLOT_PREFIX + i, this.patternSlots.get(i).serializeNBT(registries));
        }
        // Slots beyond the current page count are hidden, not deleted: write them back verbatim
        // so lowering the patternPages config never destroys encoded patterns.
        for (String key : this.hiddenPatternSlotTags.getAllKeys()) {
            if (!tag.contains(key)) {
                tag.put(key, this.hiddenPatternSlotTags.get(key).copy());
            }
        }
        this.smartPatternMultiplication.savePending(tag, registries);
    }

    /** Pattern slot tags whose index is at or above the current slot count. */
    private final CompoundTag hiddenPatternSlotTags = new CompoundTag();

    private void retainHiddenPatternSlots(CompoundTag tag) {
        for (String key : java.util.Set.copyOf(this.hiddenPatternSlotTags.getAllKeys())) {
            this.hiddenPatternSlotTags.remove(key);
        }
        for (String key : tag.getAllKeys()) {
            if (!key.startsWith(TAG_PATTERN_SLOT_PREFIX)) {
                continue;
            }
            int index;
            try {
                index = Integer.parseInt(key.substring(TAG_PATTERN_SLOT_PREFIX.length()));
            } catch (NumberFormatException ignored) {
                continue;
            }
            if (index >= this.patternSlots.size() && tag.get(key) instanceof CompoundTag slotTag && !slotTag.isEmpty()) {
                this.hiddenPatternSlotTags.put(key, slotTag.copy());
            }
        }
        if (!this.hiddenPatternSlotTags.isEmpty()) {
            MekEnergistics.LOGGER.debug("{} keeps {} encoded pattern slot(s) hidden by the current patternPages setting",
                    this.ownerTile.getBlockPos(), this.hiddenPatternSlotTags.size());
        }
    }

    protected final void loadCommon(CompoundTag tag, HolderLookup.Provider registries) {
        load(tag, registries);
        loadSlots(tag, registries);
    }

    public final void load(CompoundTag tag, HolderLookup.Provider registries) {
        this.patternPriority = tag.getInt("PatternPriority");
        this.smartPatternMultiplication.loadConfig(tag);
        this.passiveCraftingSettings.load(tag, registries);
        this.interfaceStock.load(tag, registries);
        forgetSuppliedKeys();
        this.visibleInPatternAccessTerminal = !tag.contains(TAG_TERMINAL_VISIBLE) || tag.getBoolean(TAG_TERMINAL_VISIBLE);
        this.patternTerminalName = MePatternTerminalNames.migrateLegacy(this.ownerTile, tag.getString(TAG_PATTERN_TERMINAL_NAME));
        loadNode(tag);
    }

    public final void loadSlots(CompoundTag tag, HolderLookup.Provider registries) {
        boolean migrated = tag.getInt(TAG_PATTERN_SCHEMA) < AE_PATTERN_SCHEMA;
        BitSet storedByMekanism = MePatternSlotTransfer.patternsInContainerList(this.ownerTile, tag);
        retainHiddenPatternSlots(tag);
        // The cache is rebuilt once below instead of after every restored slot.
        boolean nested = this.updatingPatternSlots;
        this.updatingPatternSlots = true;
        try {
            for (int i = 0; i < this.patternSlots.size(); i++) {
                if (tag.contains(TAG_PATTERN_SLOT_PREFIX + i)) {
                    CompoundTag slotTag = tag.getCompound(TAG_PATTERN_SLOT_PREFIX + i);
                    // Up to 3.1.0 some Evolved Mekanism based machines saved these tags from slots
                    // the player never saw; the real patterns are only in Mekanism's own list.
                    if (!slotTag.isEmpty() || !storedByMekanism.get(i)) {
                        this.patternSlots.get(i).deserializeNBT(registries, slotTag);
                    }
                }
            }
            if (migrated && !hasPatternSlotTags(tag)) {
                loadLegacyInventory(this.patternSlots, tag, registries,
                        Math.max(0, this.owner.getLegacyPatternSlotOffset()));
            }
        } finally {
            this.updatingPatternSlots = nested;
        }
        this.smartPatternMultiplication.loadPending(tag, registries);
        // Block entities can be deserialized before they have a level. Decode the
        // restored patterns after the managed node is created on the first tick.
        clearPatterns();
        this.patternCacheNeedsRebuild = true;
        if (this.ownerTile.getLevel() != null && !this.ownerTile.getLevel().isClientSide()) {
            rebuildPatternCache(false);
        } else {
            this.nodeLifecycle.markCraftingUpdatePending();
        }
    }

    private boolean hasPatternSlotTags(CompoundTag tag) {
        for (int i = 0; i < this.patternSlots.size(); i++) {
            if (tag.contains(TAG_PATTERN_SLOT_PREFIX + i)) {
                return true;
            }
        }
        return false;
    }

    static void loadLegacyInventory(List<BasicInventorySlot> slots, CompoundTag tag, HolderLookup.Provider registries, int offset) {
        if (!tag.contains("Inventory", CompoundTag.TAG_LIST)) {
            return;
        }
        ListTag inventory = tag.getList("Inventory", CompoundTag.TAG_COMPOUND);
        for (int i = 0; i < slots.size() && i + offset < inventory.size(); i++) {
            slots.get(i).deserializeNBT(registries, inventory.getCompound(i + offset));
        }
    }

    static void savePatternSlots(List<BasicInventorySlot> slots, CompoundTag tag, HolderLookup.Provider registries) {
        tag.putInt(TAG_PATTERN_SCHEMA, AE_PATTERN_SCHEMA);
        for (int i = 0; i < slots.size(); i++) {
            tag.put(TAG_PATTERN_SLOT_PREFIX + i, slots.get(i).serializeNBT(registries));
        }
    }

    protected final void saveNode(CompoundTag tag) {
        this.nodeLifecycle.saveNode(tag);
    }

    protected final void loadNode(CompoundTag tag) {
        this.nodeLifecycle.loadNode(tag);
    }

    static final class CraftingUpdateState extends MeAeNodeLifecycle.CraftingUpdateState {
    }

    /**
     * Slowest AE tick interval while output/interface work exists but cannot progress (network
     * full, item missing). Progress snaps back to every tick.
     */
    static final int MAX_IDLE_TICK_RATE = 20;

    /**
     * False once the AE ticker has gone to sleep; block-entity ticks use it to wake the ticker only
     * when it may actually be asleep. Alerting every tick reset AE2's tick rate to the minimum and
     * made any backoff impossible.
     */
    private boolean aeTickerAwake;

    /** Wakes the AE ticker if work is pending and it may be asleep. Cheap enough for every tick. */
    protected final void wakeAeTickerIfIdle() {
        if (!this.aeTickerAwake && (this.smartPatternMultiplication.isRefunding() || hasAeOutputWork())) {
            this.aeTickerAwake = true;
            alertAeTicker();
        }
    }

    /**
     * Picks the next AE tick rate. URGENT only after real progress, otherwise SLOWER, so a backlog
     * that cannot move (full network, missing stock) backs off to {@link #MAX_IDLE_TICK_RATE}.
     */
    static TickRateModulation nextTickRate(boolean progressed, boolean hasWork) {
        if (!hasWork) {
            return TickRateModulation.SLEEP;
        }
        return progressed ? TickRateModulation.URGENT : TickRateModulation.SLOWER;
    }

    private final class AeTicker implements IGridTickable {
        @Override
        public TickingRequest getTickingRequest(IGridNode node) {
            boolean hasWork = smartPatternMultiplication.isRefunding() || hasAeOutputWork();
            aeTickerAwake = hasWork;
            return new TickingRequest(1, MAX_IDLE_TICK_RATE, !hasWork);
        }

        @Override
        public TickRateModulation tickingRequest(IGridNode node, int ticksSinceLastCall) {
            if (!nodeLifecycle.getMainNode().isActive()) {
                aeTickerAwake = false;
                return TickRateModulation.SLEEP;
            }
            boolean progressed = processPendingPatternRefund();
            progressed |= processAeOutputWork();
            TickRateModulation rate = nextTickRate(progressed,
                    smartPatternMultiplication.isRefunding() || hasAeOutputWork());
            aeTickerAwake = rate != TickRateModulation.SLEEP;
            return rate;
        }
    }
}
