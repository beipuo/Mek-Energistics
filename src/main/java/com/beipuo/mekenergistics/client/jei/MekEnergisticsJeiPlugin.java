package com.beipuo.mekenergistics.client.jei;

import com.beipuo.mekenergistics.MekEnergistics;
import com.beipuo.mekenergistics.client.overlay.MePatternWindowOverlay;
import com.beipuo.mekenergistics.client.overlay.MeInterfaceWindowOverlay;
import com.beipuo.mekenergistics.registry.ModItems;
import java.util.ArrayList;
import java.util.List;
import mekanism.client.gui.GuiMekanism;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.api.registration.IExtraIngredientRegistration;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;

@JeiPlugin
public class MekEnergisticsJeiPlugin implements IModPlugin {
    private static final ResourceLocation UID = ResourceLocation.fromNamespaceAndPath(MekEnergistics.MODID, "jei_plugin");

    @Override
    public @NotNull ResourceLocation getPluginUid() {
        return UID;
    }

    @Override
    public void registerGuiHandlers(@NotNull IGuiHandlerRegistration registration) {
        registration.addGenericGuiContainerHandler(GuiMekanism.class, new PatternButtonExclusionHandler());
    }

    @Override
    public void registerExtraIngredients(@NotNull IExtraIngredientRegistration registration) {
        registration.addExtraItemStacks(List.of(ModItems.ME_PASSIVE_CRAFTING_UPGRADE.get().getDefaultInstance()));
    }

    private static final class PatternButtonExclusionHandler implements IGuiContainerHandler<GuiMekanism<?>> {
        @Override
        public @NotNull List<Rect2i> getGuiExtraAreas(@NotNull GuiMekanism<?> gui) {
            List<Rect2i> areas = new ArrayList<>();
            if (MePatternWindowOverlay.hasPatternTarget(gui)) {
                areas.add(MePatternWindowOverlay.jeiButtonArea(gui));
            }
            if (MeInterfaceWindowOverlay.isInterfaceMachine(gui)) {
                areas.add(MeInterfaceWindowOverlay.jeiButtonArea(gui));
            }
            return areas;
        }
    }
}
