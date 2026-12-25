package com.beipuo.mekenergistics.blockentity.support;

import appeng.api.crafting.IPatternDetails;
import appeng.api.networking.IGrid;
import appeng.api.networking.energy.IEnergySource;
import appeng.api.networking.security.IActionSource;
import appeng.api.networking.storage.IStorageService;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import com.beipuo.mekenergistics.blockentity.support.io.MeInputLayout;
import com.beipuo.mekenergistics.config.MekEnergisticsConfig;
import com.beipuo.mekenergistics.upgrade.MePassiveCraftingDispatcher;
import com.beipuo.mekenergistics.upgrade.MePassiveCraftingSettings;
import java.util.List;
import net.minecraft.world.level.Level;

final class MePassiveFeature {
    interface Context {
        boolean isEnabledByRedstone();
        MePassiveCraftingSettings settings();
        Level level();
        boolean isPatternBusy();
        IGrid getGrid();
        List<IPatternDetails> patternsView();
        IActionSource source();
        void dirty();
        MeInputLayout patternInputLayout();
        KeyCounter machineContents();
        boolean routePatternInputs(IPatternDetails pattern, KeyCounter[] inputs);
        boolean active();
    }

    private final Context host;

    MePassiveFeature(Context host) {
        this.host = host;
    }


    boolean processPassiveCrafting(int cards) {
        // A machine switched off by its redstone setting must not keep pulling inputs.
        if (!host.isEnabledByRedstone() || !host.settings().tick() || host.level() == null
                || host.level().isClientSide() || host.isPatternBusy()) {
            return false;
        }
        IGrid grid = host.getGrid();
        MEStorage storage = MeNetworkServices.storage(grid);
        if (storage == null) {
            return false;
        }
        if (MekEnergisticsConfig.passiveCraftingUsesEnergy()) {
            storage = new MePoweredStorage(storage, grid.getEnergyService());
        }
        boolean changed = MePassiveCraftingDispatcher.submitAvailable(
                host.patternsView(),
                Math.min(host.settings().multiplier(), MePassiveCraftingSettings.copyLimit(cards)), host.level(), storage,
                host.source(), passiveMachine(grid.getEnergyService(),
                        grid.getStorageService()), host.settings());
        // A run that only moved leftovers into the recovery buffer must be saved as well.
        if (changed || host.settings().hasRecoverableRemainders()) {
            host.dirty();
        }
        return changed;
    }

    MePassiveCraftingDispatcher.Machine passiveMachine(IEnergySource energy, IStorageService network) {
        MeInputLayout layout = host.patternInputLayout();
        return new MePassiveCraftingDispatcher.Machine() {
            private KeyCounter held;

            @Override
            public long capacity(KeyCounter[] oneCraftInputs) {
                return layout.maxAcceptedCopies(oneCraftInputs);
            }

            @Override
            public KeyCounter contents() {
                return host.machineContents();
            }

            @Override
            public boolean canPay(KeyCounter[] inputs) {
                return !MekEnergisticsConfig.passiveCraftingUsesEnergy() || MePoweredStorage.canPay(energy, inputs);
            }

            @Override
            public boolean submit(KeyCounter[] inputs) {
                return host.routePatternInputs(null, inputs);
            }

            @Override
            public boolean submit(IPatternDetails pattern, KeyCounter[] inputs) {
                return host.routePatternInputs(pattern, inputs);
            }

            @Override
            public boolean isWorking() {
                return host.active();
            }

            @Override
            public double stock(AEKey product) {
                if (this.held == null) {
                    this.held = host.machineContents();
                }
                return ((double) network.getCachedInventory().get(product) + this.held.get(product)) / Math.max(1, product.getAmountPerUnit());
            }
        };
    }
}
