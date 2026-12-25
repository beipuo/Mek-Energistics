package com.beipuo.mekenergistics.blockentity.support;

import appeng.api.config.Actionable;
import appeng.api.networking.IGrid;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import com.beipuo.mekenergistics.blockentity.api.AeOutputMode;
import com.beipuo.mekenergistics.blockentity.support.io.MeOutputPort;
import com.beipuo.mekenergistics.upgrade.MeAutomationStatus;
import com.beipuo.mekenergistics.upgrade.MeMachineMode;
import com.beipuo.mekenergistics.upgrade.MePassiveCraftingSettings;
import java.util.List;

final class MeAutomationDiagnostics {
    interface Context {
        boolean isInterfaceOnly();
        boolean hasPassiveCrafting();
        MePassiveCraftingSettings settings();
        boolean isInterfaceMode();
        MeInterfaceStock stock();
        boolean online();
        IGrid getGrid();
        AeOutputMode effectiveOutputMode();
        List<? extends MeOutputPort> returnedOutputPorts();
        boolean allows(AeOutputMode mode, AEKey key);
        IActionSource source();
        boolean isEnabledByRedstone();
    }

    private final Context host;

    MeAutomationDiagnostics(Context host) {
        this.host = host;
    }

    MeMachineMode clientMachineMode;
    Integer clientPassiveCraftingCards;

    MeAutomationStatus automationStatus() {
        MeAutomationStatus common = machineStatus();
        if (common != null) return common;
        MeAutomationStatus patterns = !host.isInterfaceOnly() && host.hasPassiveCrafting()
                ? host.settings().status() : null;
        if (!host.isInterfaceMode()) {
            return patterns;
        }
        MeAutomationStatus supply = host.stock().status();
        return patterns == null || supply.kind().isProblem() ? supply : patterns;
    }

    MeAutomationStatus interfaceStatus() {
        MeAutomationStatus shared = machineStatus();
        return shared != null ? shared : host.stock().status();
    }

    MeAutomationStatus patternStatus() {
        MeAutomationStatus shared = machineStatus();
        if (shared != null) {
            return shared;
        }
        return host.hasPassiveCrafting() ? host.settings().status() : null;
    }

    MeAutomationStatus machineStatus() {
        var storage = host.online() ? MeNetworkServices.storage(host.getGrid()) : null;
        if (storage == null) {
            return MeAutomationStatus.of(MeAutomationStatus.Kind.OFFLINE);
        }
        AeOutputMode mode = host.isInterfaceOnly() ? AeOutputMode.ITEMS_FLUIDS : host.effectiveOutputMode();
        for (MeOutputPort output : host.returnedOutputPorts()) {
            AEKey key = output.amount() > 0 ? output.key() : null;
            if (key != null && host.allows(mode, key) && storage
                    .insert(key, output.amount(), Actionable.SIMULATE, host.source()) <= 0) {
                return MeAutomationStatus.of(MeAutomationStatus.Kind.OUTPUT_BLOCKED, key, output.amount());
            }
        }
        return (host.isInterfaceMode() || host.hasPassiveCrafting()) && !host.isEnabledByRedstone()
                ? MeAutomationStatus.of(MeAutomationStatus.Kind.REDSTONE) : null;
    }
}
