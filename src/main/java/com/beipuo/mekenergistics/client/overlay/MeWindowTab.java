package com.beipuo.mekenergistics.client.overlay;

import mekanism.client.SpecialColors;
import mekanism.client.gui.GuiMekanism;
import mekanism.client.gui.GuiUtils;
import mekanism.client.gui.element.GuiSideHolder;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** Same bounds for rendering, mouse handling and JEI exclusions on both ME tabs. */
record MeWindowTab(int x, int y) {
    private static final int SIZE = 26;
    private static final int BUTTON_SIZE = 18;

    static MeWindowTab at(GuiMekanism<?> gui, int offsetY) {
        return new MeWindowTab(gui.getLeftPos() + gui.getImageWidth(), gui.getTopPos() + offsetY);
    }

    Rect2i area() {
        return new Rect2i(x, y, SIZE, SIZE);
    }

    boolean contains(double mouseX, double mouseY) {
        return mouseX >= x + 3 && mouseX < x + 3 + BUTTON_SIZE
                && mouseY >= y + 4 && mouseY < y + 4 + BUTTON_SIZE;
    }

    void draw(GuiGraphicsExtractor graphics, boolean open, Identifier icon, Component tooltip) {
        boolean hovered = contains(graphics.mouseX(), graphics.mouseY());
        graphics.blitSprite(GuiPipeline.TEXTURED, GuiSideHolder.HOLDER_RIGHT,
                x, y, SIZE, SIZE, SpecialColors.TAB_UPGRADE.argb());
        graphics.blitSprite(GuiPipeline.TEXTURED, GuiUtils.DEFAULT_BUTTON_BACKGROUND.get(true, open || hovered),
                x + 3, y + 4, BUTTON_SIZE, BUTTON_SIZE);
        graphics.blit(GuiPipeline.TEXTURED, icon, x + 4, y + 5, 0, 0, 16, 16, 16, 16);
        if (hovered) {
            graphics.setTooltipForNextFrame(tooltip, graphics.mouseX(), graphics.mouseY());
        }
    }
}
