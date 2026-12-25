package com.beipuo.mekenergistics.blockentity.support;

import appeng.api.config.Actionable;
import appeng.api.networking.IGrid;
import appeng.api.networking.crafting.ICraftingService;
import appeng.api.networking.storage.IStorageService;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.storage.MEStorage;
import appeng.api.storage.StorageHelper;
import org.jetbrains.annotations.Nullable;

final class MeNetworkServices {
    private MeNetworkServices() {}

    @Nullable
    static MEStorage storage(@Nullable IGrid grid) {
        IStorageService service = grid == null ? null : grid.getService(IStorageService.class);
        return service == null ? null : service.getInventory();
    }

    static long export(@Nullable IGrid grid, AEKey key, long amount, IActionSource source) {
        MEStorage network = storage(grid);
        return network == null || key == null || amount <= 0 ? 0
                : StorageHelper.poweredInsert(grid.getEnergyService(), network, key, amount, source);
    }

    static ICraftingService crafting(IGrid grid) {
        return grid.getCraftingService();
    }

    static long withdraw(IGrid grid, MEStorage network, AEKey key, long amount, IActionSource source) {
        return StorageHelper.poweredExtraction(grid.getEnergyService(), network, key, amount, source);
    }

    static long deposit(@Nullable MEStorage network, AEKey key, long amount, IActionSource source) {
        return network == null ? 0 : network.insert(key, amount, Actionable.MODULATE, source);
    }

    static boolean available(MEStorage network, AEKey key, IActionSource source) {
        return network.extract(key, 1, Actionable.SIMULATE, source) > 0;
    }
}
