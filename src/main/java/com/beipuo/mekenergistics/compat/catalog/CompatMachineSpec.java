package com.beipuo.mekenergistics.compat.catalog;

import com.beipuo.mekenergistics.common.machine.MeMekanismMachine;
import java.util.Set;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

public record CompatMachineSpec(
        CompatMod provider,
        MeMekanismMachine machine,
        Identifier sourceBlockId,
        CompatMachineKind kind,
        @Nullable String tierId,
        String machineTypeId,
        CompatRegistrationRoute route,
        CompatMachineFamily family,
        Set<CompatRequirement> requirements) {

    public CompatMachineSpec {
        requirements = Set.copyOf(requirements);
    }
}
