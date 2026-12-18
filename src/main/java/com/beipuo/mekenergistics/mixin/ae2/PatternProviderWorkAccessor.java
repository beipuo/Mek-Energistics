package com.beipuo.mekenergistics.mixin.ae2;

import appeng.helpers.patternprovider.PatternProviderLogic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Run AE2's pending transfers from the machine's existing grid ticker. */
@Mixin(value = PatternProviderLogic.class, remap = false)
public interface PatternProviderWorkAccessor {
    @Invoker("hasWorkToDo") boolean mekenergistics$hasWork();
    @Invoker("doWork") boolean mekenergistics$doWork();
}
