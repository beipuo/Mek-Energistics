package com.beipuo.mekenergistics.mixin.ae2;

import appeng.helpers.patternprovider.PatternProviderLogic;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Run AE2's pending transfers from the machine's existing grid ticker. */
@Mixin(value = PatternProviderLogic.class, remap = false)
public interface PatternProviderWorkAccessor {
    @org.spongepowered.asm.mixin.gen.Accessor("sendList")
    java.util.List<appeng.api.stacks.GenericStack> mekenergistics$pendingInputs();

    @org.spongepowered.asm.mixin.gen.Accessor("sendDirection")
    void mekenergistics$setSendDirection(net.minecraft.core.Direction direction);

    @Invoker("hasWorkToDo") boolean mekenergistics$hasWork();
    @Invoker("doWork") boolean mekenergistics$doWork();
}
