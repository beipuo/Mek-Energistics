package com.beipuo.mekenergistics.blockentity.support;

import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.GridFlags;
import appeng.api.networking.GridHelper;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.IGridNodeListener;
import appeng.api.networking.IManagedGridNode;
import appeng.api.networking.crafting.ICraftingProvider;
import appeng.api.networking.crafting.ICraftingRequester;
import appeng.api.networking.ticking.IGridTickable;
import appeng.helpers.patternprovider.PatternProviderLogic;
import com.beipuo.mekenergistics.blockentity.api.MeAeMachine;
import com.beipuo.mekenergistics.blockentity.api.MePatternIoOwner;
import com.beipuo.mekenergistics.mixin.ae2.PatternProviderWorkAccessor;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import mekanism.common.tile.base.TileEntityMekanism;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * Owns the AE grid-node lifecycle of an {@link AbstractMeAeSupport} owner: the managed main node,
 * the large-machine port nodes, node NBT retention, and deferred crafting-provider updates.
 */
public class MeAeNodeLifecycle<O extends MePatternIoOwner> {
    private static final String TAG_NODE = "node";

    private final O owner;
    private final TileEntityMekanism ownerTile;
    private final Supplier<IGridTickable> tickerFactory;
    private final Runnable rebuildPatternCache;
    private final ICraftingRequester requester;

    private static final String PROVIDER_STATE = "InternalPatternProvider";
    private PatternProviderLogic provider;
    private CompoundTag retainedProviderData;
    private IManagedGridNode mainNode;
    private NodeState nodeState = NodeState.NEW;
    private CompoundTag retainedNodeData;
    private final CraftingUpdateState craftingUpdateState = new CraftingUpdateState();
    private final Map<BlockPos, IManagedGridNode> largeMachinePortNodes = new HashMap<>();

    MeAeNodeLifecycle(O owner, TileEntityMekanism ownerTile, Supplier<IGridTickable> tickerFactory,
            Runnable rebuildPatternCache, ICraftingRequester requester) {
        this.owner = owner;
        this.ownerTile = ownerTile;
        this.tickerFactory = tickerFactory;
        this.rebuildPatternCache = rebuildPatternCache;
        this.requester = requester;
        this.mainNode = createManagedNode();
    }

    private IManagedGridNode createManagedNode() {
        IManagedGridNode node = GridHelper.createManagedNode(this.owner, new NodeListener())
                .setTagName(TAG_NODE)
                .setFlags(GridFlags.REQUIRE_CHANNEL);
        return node;
    }

    public IManagedGridNode getMainNode() {
        return this.mainNode;
    }

    /**
     * @param side ignored — AE2 rejects any node that is not exposed on the side it asked for, and the
     *             node already carries the machine's real exposed faces.
     */
    public IGridNode getLargeMachineGridNode(BlockPos position, Direction side) {
        IManagedGridNode port = this.largeMachinePortNodes.get(position);
        return port == null ? null : port.getNode();
    }

    public void createOnFirstTick() {
        GridHelper.onFirstTick(this.ownerTile, tile -> create());
    }

    void create() {
        if (this.ownerTile.isRemoved() || this.ownerTile.getLevel() == null || this.ownerTile.getLevel().isClientSide()) {
            return;
        }
        create(this.ownerTile.getLevel(), this.owner.getGridNodePosition());
    }

    public void create(Level level, BlockPos pos) {
        if (level == null || level.isClientSide() || this.ownerTile.isRemoved()) {
            return;
        }
        if (this.nodeState == NodeState.DESTROYED) {
            this.mainNode = createManagedNode();
            if (this.retainedNodeData != null) {
                this.mainNode.deserialize(MeStorageTags.input(level.registryAccess(), this.retainedNodeData));
            }
            this.nodeState = NodeState.NEW;
        }
        if (this.nodeState == NodeState.NEW) {
            // The native constructor registers the actual ICraftingProvider. Only the ticker
            // is shared with the machine, which also returns outputs and stocks the interface.
            if (this.owner instanceof MeAeMachine machine) {
                int priority = machine.getPatternPriority();
                this.provider = new MeMachinePatternProvider(this.mainNode, machine).getLogic();
                if (this.retainedProviderData != null) {
                    this.provider.readFromNBT(MeStorageTags.input(level.registryAccess(), this.retainedProviderData));
                    this.retainedProviderData = null;
                } else if (priority != 0) {
                    this.provider.setPriority(priority);
                }
            } else {
                this.mainNode.addService(ICraftingProvider.class, this.owner);
            }
            this.mainNode.addService(ICraftingRequester.class, this.requester)
                    .addService(IGridTickable.class, this.tickerFactory.get());
            this.mainNode.setInWorldNode(true);
            if (this.owner.getMachine().isMekmmLargeMachine()) {
                createLargeMachineNodes(level, pos);
            } else {
                this.mainNode.create(level, pos);
            }
            this.nodeState = NodeState.ACTIVE;
            this.rebuildPatternCache.run();
        }
    }

    /**
     * Places a node on every block the machine occupies so a cable can attach anywhere along its
     * surface. The controller keeps the main node — which carries the crafting and ticking services —
     * while the bounding blocks get bare nodes wired back to it.
     *
     * <p>Each node is exposed only on the faces that lead out of the machine, so two nodes of the same
     * machine never face each other and AE2's in-world scan cannot duplicate the direct connections
     * made here.
     */
    private void createLargeMachineNodes(Level level, BlockPos controllerPos) {
        this.largeMachinePortNodes.clear();
        MeLargeMachineFootprint footprint =
                MeLargeMachineFootprint.of(level, controllerPos, this.ownerTile.getBlockState());
        this.mainNode.setExposedOnSides(footprint.exposedFaces(controllerPos));
        this.mainNode.create(level, controllerPos);
        IGridNode mainGridNode = this.mainNode.getNode();
        if (mainGridNode == null) {
            return;
        }
        int owningPlayerId = mainGridNode.getOwningPlayerId();
        footprint.forEachExposedPosition((position, exposed) -> {
            if (position.equals(controllerPos)) {
                return;
            }
            IManagedGridNode portNode = GridHelper.createManagedNode(this.owner, new PortNodeListener())
                    .setInWorldNode(true)
                    .setExposedOnSides(exposed)
                    .setIdlePowerUsage(0);
            portNode.setOwningPlayerId(owningPlayerId);
            portNode.create(level, position);
            GridHelper.createConnection(mainGridNode, portNode.getNode());
            this.largeMachinePortNodes.put(position, portNode);
            // The bounding block had no grid node when its capability was last resolved.
            level.invalidateCapabilities(position);
        });
    }

    /** Keeps every node of the machine attributed to the same player for AE2's security checks. */
    public void setOwningPlayer(ServerPlayer player) {
        this.mainNode.setOwningPlayer(player);
        for (IManagedGridNode port : this.largeMachinePortNodes.values()) {
            port.setOwningPlayer(player);
        }
    }

    public void destroyNode() {
        if (this.nodeState == NodeState.DESTROYED) {
            return;
        }
        retainNodeData();
        this.craftingUpdateState.markPending();
        Level level = this.ownerTile.getLevel();
        for (Map.Entry<BlockPos, IManagedGridNode> port : this.largeMachinePortNodes.entrySet()) {
            port.getValue().destroy();
            if (level != null) {
                level.invalidateCapabilities(port.getKey());
            }
        }
        this.largeMachinePortNodes.clear();
        if (this.provider != null && level != null) {
            this.retainedProviderData = providerState(level.registryAccess());
            this.provider = null;
        }
        this.mainNode.destroy();
        this.nodeState = NodeState.DESTROYED;
    }

    public IGrid getGrid() {
        IGridNode node = this.mainNode.getNode();
        return node == null || !node.isActive() ? null : node.getGrid();
    }

    public void saveNode(CompoundTag tag, HolderLookup.Provider registries) {
        boolean nodeMissing = this.nodeState == NodeState.DESTROYED || this.mainNode.getNode() == null;
        if (nodeMissing && this.retainedNodeData != null) {
            // Before the first tick (or after destruction) AE2 has no live node to serialize. A
            // chunk saved in that window must keep the loaded node data, including the owning
            // player, instead of writing nothing.
            if (this.retainedNodeData.contains(TAG_NODE)) {
                tag.put(TAG_NODE, this.retainedNodeData.getCompoundOrEmpty(TAG_NODE).copy());
            }
            return;
        }
        var output = MeStorageTags.output(registries);
        this.mainNode.serialize(output);
        tag.merge(output.buildResult());
    }

    public void loadNode(CompoundTag tag, HolderLookup.Provider registries) {
        this.retainedNodeData = copyNodeData(tag);
        if (this.nodeState == NodeState.DESTROYED) {
            this.mainNode = createManagedNode();
            this.nodeState = NodeState.NEW;
        }
        this.mainNode.deserialize(MeStorageTags.input(registries, this.retainedNodeData));
    }

    private void retainNodeData() {
        if (this.mainNode.getNode() == null && this.retainedNodeData != null) {
            // Never created (destroyed before its first tick): keep what was loaded.
            return;
        }
        var level = this.ownerTile.getLevel();
        if (level == null) return;
        var output = MeStorageTags.output(level.registryAccess());
        this.mainNode.serialize(output);
        this.retainedNodeData = output.buildResult();
    }

    private static CompoundTag copyNodeData(CompoundTag source) {
        CompoundTag result = new CompoundTag();
        if (source.contains(TAG_NODE)) {
            result.put(TAG_NODE, source.getCompoundOrEmpty(TAG_NODE).copy());
        }
        return result;
    }

    private CompoundTag providerState(HolderLookup.Provider registries) {
        if (provider == null) return retainedProviderData;
        var output = MeStorageTags.output(registries);
        provider.writeToNBT(output);
        CompoundTag state = output.buildResult();
        // The machine persists its own slots, including slots hidden by a page-count change.
        state.remove("patterns");
        return state;
    }

    void saveProvider(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag state = providerState(registries);
        if (state != null) tag.put(PROVIDER_STATE, state.copy());
        else tag.remove(PROVIDER_STATE);
    }

    void loadProvider(CompoundTag tag, HolderLookup.Provider registries) {
        retainedProviderData = tag.contains(PROVIDER_STATE) ? tag.getCompoundOrEmpty(PROVIDER_STATE).copy() : null;
        if (provider != null) {
            // AE2 appends restored send-list entries. Loading a live machine must replace them.
            provider.clearContent();
            if (retainedProviderData != null) provider.readFromNBT(MeStorageTags.input(registries, retainedProviderData));
            retainedProviderData = null;
        }
    }

    int providerPriority(int fallback) {
        if (provider != null) return provider.getPriority();
        return retainedProviderData == null ? fallback : retainedProviderData.getIntOr("priority", fallback);
    }

    boolean hasPendingInputs() {
        return provider != null && !((PatternProviderWorkAccessor) provider).mekenergistics$pendingInputs().isEmpty();
    }

    void returnPendingInputs(LegacyPatternRefunds refunds) {
        if (!hasPendingInputs()) return;
        var accessor = (PatternProviderWorkAccessor) provider;
        var pending = accessor.mekenergistics$pendingInputs();
        for (var stack : pending) refunds.enqueue(stack.what(), stack.amount());
        pending.clear();
        accessor.mekenergistics$setSendDirection(null);
    }

    boolean hasProviderWork() {
        if (provider != null) return ((PatternProviderWorkAccessor) provider).mekenergistics$hasWork();
        return retainedProviderData != null && (!retainedProviderData.getListOrEmpty("sendList").isEmpty()
                || !retainedProviderData.getListOrEmpty("returnInv").isEmpty());
    }

    boolean processProviderWork() {
        if (provider == null || !hasProviderWork()) return false;
        boolean changed = ((PatternProviderWorkAccessor) provider).mekenergistics$doWork();
        if (changed) owner.saveChanges();
        return changed;
    }

    @Nullable
    List<IPatternDetails> refreshProviderPatterns() {
        if (provider == null) return null;
        provider.updatePatterns();
        return provider.getAvailablePatterns();
    }

    void markCraftingUpdatePending() {
        this.craftingUpdateState.markPending();
    }

    void requestCraftingUpdate() {
        IGridNode node = this.mainNode.getNode();
        this.craftingUpdateState.request(node != null && node.isActive(),
                () -> ICraftingProvider.requestUpdate(this.mainNode));
    }

    void alertAeTicker() {
        this.mainNode.ifPresent((grid, node) -> grid.getTickManager().alertDevice(node));
    }

    enum NodeState {
        NEW,
        ACTIVE,
        DESTROYED
    }

    private final class PortNodeListener implements IGridNodeListener<O> {
        @Override
        public void onSaveChanges(O nodeOwner, IGridNode node) {
            // Port nodes contain no persistent services or state of their own.
        }
    }

    private final class NodeListener implements IGridNodeListener<O> {
        @Override
        public void onSaveChanges(O nodeOwner, IGridNode node) {
            nodeOwner.saveChanges();
        }

        @Override
        public void onStateChanged(O nodeOwner, IGridNode node, State state) {
            if (node.isActive()) {
                craftingUpdateState.flush(() -> ICraftingProvider.requestUpdate(mainNode));
                node.getGrid().getTickManager().alertDevice(node);
            }
        }
    }

    static class CraftingUpdateState {
        private boolean pending;

        void request(boolean nodeActive, Runnable update) {
            if (nodeActive) {
                update.run();
                this.pending = false;
            } else {
                this.pending = true;
            }
        }

        void markPending() {
            this.pending = true;
        }

        void flush(Runnable update) {
            if (this.pending) {
                update.run();
                this.pending = false;
            }
        }

        boolean isPending() {
            return this.pending;
        }
    }
}
