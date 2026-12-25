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
import com.beipuo.mekenergistics.blockentity.api.AeOutputMode;
import com.beipuo.mekenergistics.blockentity.api.MeAeMachine;
import com.beipuo.mekenergistics.blockentity.api.MePatternIoOwner;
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
import com.beipuo.mekenergistics.upgrade.MePatternAutomationProfiles;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiFunction;
import mekanism.api.fluid.IFluidTank;
import mekanism.api.inventory.IInventorySlot;
import mekanism.common.capabilities.holder.container.IContainerHolder;
import mekanism.common.inventory.slot.BasicInventorySlot;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

public abstract class AbstractMeAeSupport<O extends MePatternIoOwner> {
    public static final int AE_PATTERN_SCHEMA = MeMachinePersistence.AE_PATTERN_SCHEMA;


    protected final O owner;
    protected final TileEntityMekanism ownerTile;
    protected final IActionSource actionSource;
    protected final List<BasicInventorySlot> patternSlots;
    private final List<BasicInventorySlot> patternSlotsView;
    protected final List<IPatternDetails> patterns = new ArrayList<>();
    private final List<IPatternDetails> patternsView = Collections.unmodifiableList(this.patterns);
    /** Deferred cache recovery for block entities whose slots loaded before their Level was attached. */
    boolean patternCacheNeedsRebuild;
    private boolean rebuildingPatternCache;
    boolean updatingPatternSlots;
    final MeInputBuffer inputBuffer = new MeInputBuffer();
    final LegacyPatternRefunds legacyRefunds = new LegacyPatternRefunds();
    final MePassiveCraftingSettings passiveCraftingSettings = new MePassiveCraftingSettings();
    final MeInterfaceStock interfaceStock;

    protected int patternPriority;
    protected String patternTerminalName = "";
    protected boolean visibleInPatternAccessTerminal = true;

    final MeAeNodeLifecycle<O> nodeLifecycle;

    protected AbstractMeAeSupport(O owner) {
        this.owner = owner;
        this.ownerTile = owner.getAeOwnerTile();
        this.machineProfile = new MeMachineProfile(owner, this.ownerTile, this::suppliedKeys,
                this::invalidatePatternIoCache, this.featureScheduler.outputRetry::reset);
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

    private final MeMachineProfile machineProfile;
    final MeConfirmedDispatchCache dispatchCache = new MeConfirmedDispatchCache();
    /** Keys of {@link #suppliedKeys()}; null after the configuration changed. */
    private Set<AEKey> cachedSuppliedKeys;
    Set<AEKey> cachedKeysBesideSupply;
    private List<? extends MeOutputPort> cachedReturnedPorts = List.of();
    private Object returnedPortsOutputs;
    private Object returnedPortsInputs;

    MeInputLayout patternInputLayout() {
        return this.machineProfile.patternInputLayout();
    }

    private List<? extends MeOutputPort> patternOutputPorts() {
        return this.machineProfile.patternOutputPorts();
    }

    /** Drops the cached I/O structure; call if an owner ever swaps a slot or tank instance. */
    public final void invalidatePatternIoCache() {
        this.machineProfile.clear();
        this.dispatchCache.clear();
    }

    public final MePatternIoAdapter getPatternIoAdapter() {
        return new MePatternIoAdapter(patternInputLayout(), patternOutputPorts(), this.owner.isPatternBusy());
    }

    public final boolean isPatternBusy() {
        return this.owner.isPatternBusy();
    }

    /** Returns whether the exact pattern or a same-definition registered pattern is available. */
    public final boolean hasRegisteredPattern(IPatternDetails patternDetails) {
        return patternDetails != null
                && (this.patternFeature.patternDefinitions.contains(patternDetails.getDefinition()) || isExactPattern(patternDetails));
    }

    private boolean isExactPattern(IPatternDetails patternDetails) {
        // The list scan keeps addon patterns working whose hashCode does not match their equals.
        return this.patternFeature.patternLookup.contains(patternDetails) || this.patterns.contains(patternDetails);
    }

    public final boolean pushPatternWithAdapter(IPatternDetails patternDetails, KeyCounter[] inputs) {
        if (!this.nodeLifecycle.getMainNode().isActive() || patternDetails == null || inputs == null
                || this.owner.isPatternBusy() || !hasRegisteredPattern(patternDetails) || isInterfaceOnly()) {
            return false;
        }
        if (!patternDetails.supportsPushInputsToExternalInventory()) return false;
        KeyCounter[] ordered = externalInputs(patternDetails, inputs);
        if (ordered == null) return false;
        boolean accepted = acceptProviderBatch(patternDetails, ordered, inputs);
        if (accepted) alertAeTicker();
        return accepted;
    }

    // The pattern owns the counters it receives. Preserve the CPU's originals for retries.
    @Nullable
    static KeyCounter[] externalInputs(IPatternDetails pattern, KeyCounter[] inputs) {
        var remaining = new java.util.HashMap<AEKey, Long>();
        var ordered = new ArrayList<KeyCounter>();
        var copy = new KeyCounter[inputs.length];
        try {
            for (int i = 0; i < inputs.length; i++) {
                copy[i] = new KeyCounter();
                for (var entry : inputs[i]) {
                    long amount = entry.getLongValue();
                    if (amount <= 0) return null;
                    remaining.merge(entry.getKey(), amount, Math::addExact);
                    copy[i].add(entry.getKey(), amount);
                }
            }
            pattern.pushInputsToExternalInventory(copy, (key, amount) -> {
                long available = remaining.getOrDefault(key, 0L);
                if (amount <= 0 || amount > available) throw new IllegalArgumentException("Invalid pattern input");
                remaining.put(key, available - amount);
                var slot = new KeyCounter();
                slot.add(key, amount);
                ordered.add(slot);
            });
            // Sparse patterns can emit just one craft. Keep all additional material sent by the CPU.
            for (var slot : ordered) {
                AEKey key = slot.getFirstKey();
                Long extra = remaining.remove(key);
                if (extra != null && extra > 0) slot.add(key, extra);
            }
            return remaining.isEmpty() && !ordered.isEmpty() ? ordered.toArray(KeyCounter[]::new) : null;
        } catch (RuntimeException invalidPattern) {
            return null;
        }
    }

    boolean routePatternInputs(@Nullable IPatternDetails pattern, KeyCounter[] inputs) {
        return routePatternInputs(pattern, inputs, inputs);
    }

    private boolean acceptProviderBatch(IPatternDetails pattern, KeyCounter[] ordered, KeyCounter[] original) {
        if (!inputBuffer.occupied() && routePatternInputs(pattern, ordered, original)) return true;
        var layout = patternInputLayout();
        if (!inputBuffer.offer(pattern, original, layout)) return false;
        owner.saveChanges();
        return true;
    }

    public final byte[] confirmedPatternSlots() {
        return dispatchCache.confirmedSlots();
    }

    public final boolean hasBufferedInputs() {
        return inputBuffer.refundable() || nodeLifecycle.hasPendingInputs() || legacyRefunds.hasPending();
    }

    public final void returnBufferedInputs() {
        nodeLifecycle.returnPendingInputs(legacyRefunds);
        inputBuffer.refund(legacyRefunds);
        if (!legacyRefunds.hasPending()) return;
        owner.saveChanges();
        processLegacyRefunds();
        alertAeTicker();
    }

    boolean routePatternInputs(@Nullable IPatternDetails pattern, KeyCounter[] inputs, KeyCounter[] original) {
        MeInputLayout layout = patternInputLayout();
        boolean changed = this.dispatchCache.route(layout, pattern, inputs, original,
                pattern != null && layout.supportsReusablePlan()
                        && returnedOutputPorts().stream().noneMatch(port -> port.amount() > 0));
        if (changed) this.owner.saveChanges();
        return changed;
    }

    long insertProviderInput(AEKey key, long amount, Actionable mode) {
        if (amount <= 0 || !getMainNode().isActive() || isInterfaceOnly() || isPatternBusy()) return 0;
        if (inputBuffer.occupied()) {
            return mode == Actionable.SIMULATE ? Math.min(amount, inputBuffer.space(key)) : 0;
        }
        long accepted = patternInputLayout().supply(key, amount, amount, null, mode);
        if (mode == Actionable.MODULATE && accepted > 0) {
            dispatchCache.cancelPending();
            owner.saveChanges();
            alertAeTicker();
        }
        if (mode == Actionable.SIMULATE && patternFeature.patternInputKeys.contains(key)
                && patternInputLayout().allowsKey(key)) {
            return Math.max(accepted, Math.min(amount, inputBuffer.space(key)));
        }
        return accepted;
    }

    boolean containsProviderInput(Set<AEKey> keys) {
        return inputBuffer.contains(keys) || patternInputLayout().containsAny(keys);
    }

    boolean deliverProviderInputs(List<GenericStack> stacks) {
        if (!getMainNode().isActive() || isInterfaceOnly() || isPatternBusy()) return false;
        KeyCounter[] inputs = new KeyCounter[stacks.size()];
        for (int i = 0; i < inputs.length; i++) {
            GenericStack stack = stacks.get(i);
            inputs[i] = new KeyCounter();
            inputs[i].add(stack.what(), stack.amount());
        }
        // A native send list has no pattern identity. Infer it only for a unique exact ratio.
        IPatternDetails match = null;
        KeyCounter[] original = null;
        if (stacks.isEmpty()) return false;
        for (var pattern : dispatchCache.candidates(stacks.getFirst().what())) {
            var candidate = matchProviderBatch(pattern, stacks);
            if (candidate == null) continue;
            if (match != null && !match.getDefinition().equals(pattern.getDefinition())) {
                match = null;
                break;
            }
            match = pattern;
            original = candidate;
        }
        if (match != null) {
            var ordered = externalInputs(match, original);
            if (ordered == null || !acceptProviderBatch(match, ordered, original)) return false;
        } else if (inputBuffer.occupied() || !routePatternInputs(null, inputs)) return false;
        alertAeTicker();
        return true;
    }

    private static KeyCounter[] matchProviderBatch(IPatternDetails pattern, List<GenericStack> stacks) {
        try {
            var slots = pattern.getInputs();
            if (slots.length != stacks.size() || !pattern.supportsPushInputsToExternalInventory()) return null;
            var original = new KeyCounter[slots.length];
            var used = new boolean[slots.length];
            for (int i = 0; i < slots.length; i++) {
                for (int j = 0; j < stacks.size(); j++) {
                    if (used[j]) continue;
                    var stack = stacks.get(j);
                    if (java.util.Arrays.stream(slots[i].getPossibleInputs())
                            .noneMatch(possible -> possible.what().equals(stack.what()))) continue;
                    used[j] = true;
                    original[i] = new KeyCounter();
                    original[i].add(stack.what(), stack.amount());
                    break;
                }
            }
            return MeConfirmedDispatchCache.countCopies(pattern, original) > 0 ? original : null;
        } catch (RuntimeException invalid) {
            return null;
        }
    }

    final MeOutputRecovery outputRecovery = new MeOutputRecovery();

    private void queueOutputRecovery(AEKey key, long amount) {
        outputRecovery.enqueue(key, amount);
        owner.saveChanges();
        wakeAeTickerIfIdle();
    }

    private boolean retryOutputs() {
        if (!outputRecovery.hasWork()) return false;
        boolean changed = outputRecovery.retry(stack -> insertIntoNetwork(stack.what(), stack.amount()), dispatchCache::returned);
        if (changed) {
            dispatchCache.finish();
            owner.saveChanges();
        }
        return changed;
    }

    private boolean processLegacyRefunds() {
        if (!this.legacyRefunds.hasPending()) return false;
        boolean changed = this.legacyRefunds.refundPending(
                stack -> this.nodeLifecycle.getMainNode().isActive()
                        ? insertIntoNetwork(stack.what(), stack.amount()) : 0);
        if (changed) this.owner.saveChanges();
        return changed;
    }

    ItemStack encodedPattern(int slot) {
        return patternSlots.get(slot).asItemStack();
    }

    int patternSlotCount() { return patternSlots.size(); }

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
        this.cachedSuppliedKeys = Set.copyOf(this.interfaceStock.config().keys());
        return this.cachedSuppliedKeys;
    }

    /** Everything that shares the inputs while patterns run beside the interface; null otherwise. */
    @Nullable
    Set<AEKey> keysBesideSupply() {
        if (isInterfaceOnly()) {
            return null;
        }
        if (this.cachedKeysBesideSupply == null) {
            this.cachedKeysBesideSupply = new HashSet<>(suppliedKeys());
            this.cachedKeysBesideSupply.addAll(this.patternFeature.patternInputKeys);
        }
        return this.cachedKeysBesideSupply;
    }

    void forgetSuppliedKeys() {
        dispatchCache.clear();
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
        return this.featureScheduler.processPatternModeTick(machine, mode, sendUpdatePacket);
    }

    /** The output mode with the corrections of the machine type applied. */
    protected abstract AeOutputMode effectiveOutputMode();

    /** Work of one AE grid tick; shared by every owner family. */
    protected final boolean processOutputTick(AeOutputMode mode) {
        return this.featureScheduler.processOutputTick(mode);
    }

    protected final boolean hasOutputTickWork(AeOutputMode mode) {
        return this.legacyRefunds.hasPending() || hasInterfaceWork()
                || !isInterfaceOnly() && hasPatternOutputBacklog(mode);
    }

    public final IContainerHolder<IInventorySlot> withPatternSlots(IContainerHolder<IInventorySlot> original) {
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
        return this.nodeLifecycle.providerPriority(this.patternPriority);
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

    /** Refills the host's FE buffer before Mekanism evaluates machine work for this tick. */
    public final void refillLocalEnergyBuffers() {
        if (isInterfaceOnly()) {
            return;
        }
        IGrid grid = getGrid();
        if (grid == null) {
            return;
        }
        var host = MePatternAutomationProfiles.resolveHost(this.ownerTile);
        var buffer = host != null && host.meSupportsPatternAutomation() ? host.meEnergyContainer() : null;
        MeNetworkEnergyHelper.refillLocalEnergy(buffer != null ? buffer : this.ownerTile.getEnergyContainer(), grid);
    }

    public final MePassiveCraftingSettings getPassiveCraftingSettings() {
        return passiveCraftingSettings;
    }

    public final Integer getClientPassiveCraftingCards() {
        return automationDiagnostics.clientPassiveCraftingCards;
    }

    public final void setClientPassiveCraftingCards(int cards) {
        automationDiagnostics.clientPassiveCraftingCards = cards;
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
        return this.automationDiagnostics.clientMachineMode;
    }

    public final void setClientMachineMode(int id) {
        this.automationDiagnostics.clientMachineMode = MeMachineMode.byId(id);
    }

    /** Called when an ME upgrade was installed or removed. */
    public final void onUpgradesChanged() {
        // With the interface card the node stays while the pattern provider card comes or goes.
        rebuildPatternCache(false);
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

    public final boolean canRemovePatternProvider() {
        return !outputRecovery.hasData() && !inputBuffer.occupied() && !legacyRefunds.hasSavedData() && !this.nodeLifecycle.hasProviderWork()
                && this.patternSlots.stream().allMatch(IInventorySlot::isEmpty);
    }

    /** Items held outside the machine's own inventory, which a plain block drop would not carry. */
    final boolean holdsBufferedItems() {
        return outputRecovery.hasData() || inputBuffer.occupied() || this.nodeLifecycle.hasProviderWork() || this.legacyRefunds.hasSavedData() || !this.interfaceStock.isEmpty()
                || this.passiveCraftingSettings.hasRecoverableRemainders() || !this.machinePersistence.hiddenPatternSlotTags.isEmpty();
    }

    public final boolean canRemoveInterfaceUpgrade() {
        return !outputRecovery.hasData() && this.interfaceStock.isEmpty();
    }

    /** Interface mode has work when there is an output backlog, buffered remainders, or any
     * configured supply slot worth retrying. */
    public final boolean hasInterfaceWork() {
        return isInterfaceMode() && (!this.interfaceStock.isEmpty()
                || this.interfaceStock.config().hasConfiguredSlots()
                || this.interfaceStock.crafting().hasOrders()
                || isInterfaceOnly() && hasOutputBacklog(AeOutputMode.ITEMS_FLUIDS, returnedOutputPorts()));
    }

    /** Never empty a shared slot or tank while the interface is supplying it. */
    List<? extends MeOutputPort> returnedOutputPorts() {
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
        return this.supplyFeature.processInterfaceMode();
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
        return this.automationDiagnostics.automationStatus();
    }

    /** Status of the interface window. */
    public final MeAutomationStatus interfaceStatus() {
        return this.automationDiagnostics.interfaceStatus();
    }

    /** Status of the pattern window. */
    @Nullable
    public final MeAutomationStatus patternStatus() {
        return this.automationDiagnostics.patternStatus();
    }

    boolean hasPassiveCrafting() {
        return this.owner instanceof MeAeMachine machine && machine.hasPassiveCraftingUpgrade();
    }

    boolean processPassiveCrafting(int cards) {
        return this.passiveFeature.processPassiveCrafting(cards);
    }

    /**
     * The redstone setting alone. {@code canFunction()} is also false between two pulses, while the
     * machine still works off earlier ones, and for machines that currently lack sunlight.
     */
    boolean isEnabledByRedstone() {
        return switch (this.ownerTile.getControlType()) {
            case HIGH -> this.ownerTile.isPowered();
            case LOW -> !this.ownerTile.isPowered();
            case DISABLED, PULSE -> true;
        };
    }

    private MePassiveCraftingDispatcher.Machine passiveMachine(IEnergySource energy, IStorageService network) {
        return this.passiveFeature.passiveMachine(energy, network);
    }

    /** Everything in the machine's own slots and tanks: inputs being processed and finished outputs. */
    KeyCounter machineContents() {
        KeyCounter contents = new KeyCounter();
        if (this.ownerTile.hasInventory()) {
            for (IInventorySlot slot : MePatternSlotTransfer.machineSlots(this.ownerTile,
                    this.ownerTile.getInventorySlots())) {
                if (!slot.isEmpty()) {
                    contents.add(AEItemKey.of(slot.resource()), slot.amountAsLong());
                }
            }
        }
        if (this.ownerTile.canHandleFluid()) {
            for (IFluidTank tank : this.ownerTile.getFluidTanks()) {
                if (!tank.isEmpty()) {
                    contents.add(AEFluidKey.of(tank.resource()), tank.amountAsLong());
                }
            }
        }
        return contents;
    }

    public final boolean drainOutputPorts(AeOutputMode mode,
            List<? extends MeOutputPort> outputPorts) {
        boolean changed = drainOutputPorts(mode, outputPorts, this::insertIntoNetwork, this.dispatchCache::returned, this::queueOutputRecovery);
        this.dispatchCache.finish();
        if (changed) {
            this.owner.saveChanges();
        }
        return changed;
    }

    static boolean drainOutputPorts(AeOutputMode mode,
            List<? extends MeOutputPort> outputPorts, BiFunction<AEKey, Long, Long> networkInserter) {
        return drainOutputPorts(mode, outputPorts, networkInserter, (key, amount) -> {}, MeOutputPort::requireRecovery);
    }

    static boolean drainOutputPorts(AeOutputMode mode,
            List<? extends MeOutputPort> outputPorts, BiFunction<AEKey, Long, Long> networkInserter,
            java.util.function.BiConsumer<AEKey, Long> returned,
            java.util.function.BiConsumer<AEKey, Long> recover) {
        boolean changed = false;
        for (MeOutputPort output : outputPorts) {
            long available = output.amount();
            AEKey key = available > 0 ? output.key() : null;
            if (key == null || !outputModeAllows(mode, key)) {
                continue;
            }
            long transferred = output.transfer(key, available, networkInserter, recover);
            if (transferred > 0) {
                returned.accept(key, transferred);
                changed = true;
            }
        }
        return changed;
    }

    static boolean outputModeAllows(
            AeOutputMode mode, AEKey key) {
        return key instanceof AEItemKey ? mode.items()
                : key instanceof AEFluidKey && mode.fluids();
    }

    public final void alertAeTicker() {
        this.nodeLifecycle.alertAeTicker();
    }

    protected final long insertIntoNetwork(AEKey key, long amount) {
        return MeNetworkServices.export(getGrid(), key, amount, this.actionSource);
    }

    protected final MEStorage getNetworkStorage(IGrid grid) {
        return MeNetworkServices.storage(grid);
    }

    public final void updatePatterns() {
        if (!this.updatingPatternSlots) {
            rebuildPatternCache(true);
        }
    }

    void rebuildPatternCache(boolean saveChanges) {
        this.patternFeature.rebuildPatternCache(saveChanges);
    }

    void clearPatterns() {
        this.patternFeature.clearPatterns();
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

    void requestCraftingUpdate() {
        this.nodeLifecycle.requestCraftingUpdate();
    }

    protected final void saveCommon(CompoundTag tag, HolderLookup.Provider registries) {
        save(tag, registries);
        saveSlots(tag, registries);
    }

    public final void save(CompoundTag tag, HolderLookup.Provider registries) {
        this.machinePersistence.save(tag, registries);
    }

    public final void saveSlots(CompoundTag tag, HolderLookup.Provider registries) {
        this.machinePersistence.saveSlots(tag, registries);
    }

    protected final void loadCommon(CompoundTag tag, HolderLookup.Provider registries) {
        load(tag, registries);
        loadSlots(tag, registries);
    }

    public final void load(CompoundTag tag, HolderLookup.Provider registries) {
        this.machinePersistence.load(tag, registries);
    }

    public final void loadSlots(CompoundTag tag, HolderLookup.Provider registries) {
        this.machinePersistence.loadSlots(tag, registries);
    }

    private boolean hasPatternSlotTags(CompoundTag tag) {
        return this.machinePersistence.hasPatternSlotTags(tag);
    }

    protected final void saveNode(CompoundTag tag, HolderLookup.Provider registries) {
        this.nodeLifecycle.saveNode(tag, registries);
    }

    protected final void loadNode(CompoundTag tag, HolderLookup.Provider registries) {
        this.nodeLifecycle.loadNode(tag, registries);
    }

    static final class CraftingUpdateState extends MeAeNodeLifecycle.CraftingUpdateState {
    }

    /**
     * Slowest AE tick interval while output/interface work exists but cannot progress (network
     * full, item missing). Progress snaps back to every tick.
     */
    static final int MAX_IDLE_TICK_RATE = MeFeatureScheduler.MAX_IDLE_TICK_RATE;

    /**
     * False once the AE ticker has gone to sleep; block-entity ticks use it to wake the ticker only
     * when it may actually be asleep. Alerting every tick reset AE2's tick rate to the minimum and
     * made any backoff impossible.
     */
    private boolean aeTickerAwake;

    private boolean hasTickerWork() {
        return outputRecovery.hasWork() || legacyRefunds.hasPending() || nodeLifecycle.hasProviderWork() || hasAeOutputWork();
    }

    /** Wakes the AE ticker if work is pending and it may be asleep. Cheap enough for every tick. */
    protected final void wakeAeTickerIfIdle() {
        if (!this.aeTickerAwake && hasTickerWork()) {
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
            boolean hasWork = hasTickerWork();
            aeTickerAwake = hasWork;
            return new TickingRequest(1, MAX_IDLE_TICK_RATE, !hasWork);
        }

        @Override
        public TickRateModulation tickingRequest(IGridNode node, int ticksSinceLastCall) {
            if (!nodeLifecycle.getMainNode().isActive()) {
                aeTickerAwake = false;
                return TickRateModulation.SLEEP;
            }
            boolean progressed = retryOutputs();
            progressed |= processLegacyRefunds();
            progressed |= processAeOutputWork();
            progressed |= nodeLifecycle.processProviderWork();
            TickRateModulation rate = nextTickRate(progressed, hasTickerWork());
            aeTickerAwake = rate != TickRateModulation.SLEEP;
            return rate;
        }
    }

    private final FeatureAccess featureAccess = new FeatureAccess();

    /** Each feature sees only its own contract; no mutable controller fields are exposed. */
    private final class FeatureAccess implements MePatternFeature.Context,
            MePassiveFeature.Context,
            MeSupplyFeature.Context,
            MeMachinePersistence.Context,
            MeFeatureScheduler.Context,
            MeAutomationDiagnostics.Context {
        @Override public Level level() { return ownerTile.getLevel(); }
        @Override public void setRebuild(boolean value) { patternCacheNeedsRebuild = value; }
        @Override public void deferUpdate() { nodeLifecycle.markCraftingUpdatePending(); }
        @Override public List<IPatternDetails> published() { return nodeLifecycle.refreshProviderPatterns(); }
        @Override public int patternSlotCount() { return AbstractMeAeSupport.this.patternSlotCount(); }
        @Override public ItemStack encodedPattern(int slot) { return AbstractMeAeSupport.this.encodedPattern(slot); }
        @Override public BlockPos position() { return ownerTile.getBlockPos(); }
        @Override public String patternOwnerName() { return AbstractMeAeSupport.this.patternOwnerName(); }
        @Override public void requestCraftingUpdate() { AbstractMeAeSupport.this.requestCraftingUpdate(); }
        @Override public void refreshDispatch() { dispatchCache.rebuild(patternSlotCount(), this::encodedPattern, patterns); }
        @Override public void dirty() { owner.saveChanges(); }
        @Override public void resetPatterns() { patterns.clear(); }
        @Override public void invalidateSupply() { cachedKeysBesideSupply = null; }
        @Override public void registerPattern(IPatternDetails pattern) { patterns.add(pattern); }
        @Override public boolean isEnabledByRedstone() { return AbstractMeAeSupport.this.isEnabledByRedstone(); }
        @Override public MePassiveCraftingSettings settings() { return passiveCraftingSettings; }
        @Override public boolean isPatternBusy() { return AbstractMeAeSupport.this.isPatternBusy(); }
        @Override public IGrid getGrid() { return AbstractMeAeSupport.this.getGrid(); }
        @Override public List<IPatternDetails> patternsView() { return patternsView; }
        @Override public IActionSource source() { return actionSource; }
        @Override public MeInputLayout patternInputLayout() { return AbstractMeAeSupport.this.patternInputLayout(); }
        @Override public KeyCounter machineContents() { return AbstractMeAeSupport.this.machineContents(); }
        @Override public boolean routePatternInputs(IPatternDetails pattern, KeyCounter[] inputs) { return AbstractMeAeSupport.this.routePatternInputs(pattern, inputs); }
        @Override public boolean active() { return ownerTile.getActive(); }
        @Override public boolean isInterfaceMode() { return AbstractMeAeSupport.this.isInterfaceMode(); }
        @Override public MeInterfaceStock stock() { return interfaceStock; }
        @Override public Set<AEKey> keysBesideSupply() { return AbstractMeAeSupport.this.keysBesideSupply(); }
        @Override public boolean isInterfaceOnly() { return AbstractMeAeSupport.this.isInterfaceOnly(); }
        @Override public boolean drainInterface() { return drainOutputPorts(AeOutputMode.ITEMS_FLUIDS, returnedOutputPorts()); }
        @Override public int getPatternPriority() { return AbstractMeAeSupport.this.getPatternPriority(); }
        @Override public boolean visible() { return visibleInPatternAccessTerminal; }
        @Override public void saveNode(CompoundTag tag, HolderLookup.Provider registries) { AbstractMeAeSupport.this.saveNode(tag, registries); }
        @Override public List<BasicInventorySlot> slots() { return patternSlots; }
        @Override public MeAeNodeLifecycle<?> lifecycle() { return nodeLifecycle; }
        @Override public MeInputBuffer buffer() { return inputBuffer; }
        @Override public LegacyPatternRefunds refunds() { return legacyRefunds; }
        @Override public MeOutputRecovery recovery() { return outputRecovery; }
        @Override public void setPriority(int value) { patternPriority = value; }
        @Override public void forgetSuppliedKeys() { AbstractMeAeSupport.this.forgetSuppliedKeys(); }
        @Override public void setVisible(boolean value) { visibleInPatternAccessTerminal = value; }
        @Override public void setName(String name) { patternTerminalName = name; }
        @Override public TileEntityMekanism tile() { return ownerTile; }
        @Override public void loadNode(CompoundTag tag, HolderLookup.Provider registries) { AbstractMeAeSupport.this.loadNode(tag, registries); }
        @Override public boolean updating() { return updatingPatternSlots; }
        @Override public void setUpdating(boolean value) { updatingPatternSlots = value; }
        @Override public int legacyOffset() { return owner.getLegacyPatternSlotOffset(); }
        @Override public void clearPatterns() { AbstractMeAeSupport.this.clearPatterns(); }
        @Override public void rebuildPatternCache(boolean saveChanges) { AbstractMeAeSupport.this.rebuildPatternCache(saveChanges); }
        @Override public void wakeAeTickerIfIdle() { AbstractMeAeSupport.this.wakeAeTickerIfIdle(); }
        @Override public boolean hasPatternOutputBacklog(AeOutputMode mode) { return AbstractMeAeSupport.this.hasPatternOutputBacklog(mode); }
        @Override public boolean drainPatternOutputs(AeOutputMode mode) { return AbstractMeAeSupport.this.drainPatternOutputs(mode); }
        @Override public boolean buffered() { return inputBuffer.occupied(); }
        @Override public boolean online() { return getMainNode().isActive(); }
        @Override public boolean refill() { return inputBuffer.refill(AbstractMeAeSupport.this, patternInputLayout(), dispatchCache); }
        @Override public boolean processPassiveCrafting(int cards) { return AbstractMeAeSupport.this.processPassiveCrafting(cards); }
        @Override public boolean processInterfaceMode() { return AbstractMeAeSupport.this.processInterfaceMode(); }
        @Override public boolean hasPassiveCrafting() { return AbstractMeAeSupport.this.hasPassiveCrafting(); }
        @Override public AeOutputMode effectiveOutputMode() { return AbstractMeAeSupport.this.effectiveOutputMode(); }
        @Override public List<? extends MeOutputPort> returnedOutputPorts() { return AbstractMeAeSupport.this.returnedOutputPorts(); }
        @Override public boolean allows(AeOutputMode mode, AEKey key) { return outputModeAllows(mode, key); }
    }

    private final MePatternFeature patternFeature = new MePatternFeature(featureAccess);
    private final MeSupplyFeature supplyFeature = new MeSupplyFeature(featureAccess);
    private final MePassiveFeature passiveFeature = new MePassiveFeature(featureAccess);
    private final MeAutomationDiagnostics automationDiagnostics = new MeAutomationDiagnostics(featureAccess);
    private final MeMachinePersistence machinePersistence = new MeMachinePersistence(featureAccess);
    private final MeFeatureScheduler featureScheduler = new MeFeatureScheduler(featureAccess);
}
