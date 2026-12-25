package com.beipuo.mekenergistics.client.overlay;

import appeng.api.behaviors.ContainerItemStrategies;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKeyType;
import appeng.api.stacks.AmountFormat;
import appeng.api.stacks.GenericStack;
import appeng.client.api.AEKeyRendering;
import appeng.client.gui.me.common.StackSizeRenderer;
import com.beipuo.mekenergistics.MekEnergistics;
import com.beipuo.mekenergistics.blockentity.api.MeAeMachine;
import com.beipuo.mekenergistics.blockentity.support.AbstractMeAeSupport;
import com.beipuo.mekenergistics.config.MekEnergisticsConfig;
import com.beipuo.mekenergistics.network.packet.InterfaceConfigSyncPacket;
import com.beipuo.mekenergistics.network.packet.RequestInterfaceConfigPacket;
import com.beipuo.mekenergistics.network.packet.SetInterfaceAutoCraftingPacket;
import com.beipuo.mekenergistics.network.packet.SetInterfaceConfigPacket;
import com.beipuo.mekenergistics.upgrade.MeInterfaceConfig;
import com.beipuo.mekenergistics.upgrade.MeMachineMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import mekanism.client.gui.GuiMekanism;
import mekanism.client.gui.GuiUtils;
import mekanism.client.gui.IGuiWrapper;
import mekanism.client.gui.element.button.MekanismButton;
import mekanism.client.gui.element.slot.GuiSlot;
import mekanism.client.gui.element.slot.SlotType;
import mekanism.client.gui.element.text.GuiTextField;
import mekanism.client.gui.element.window.GuiWindow;
import mekanism.client.recipe_viewer.interfaces.IRecipeViewerGhostTarget.IGhostIngredientConsumer;
import mekanism.client.render.IFancyFontRenderer.TextAlignment;
import mekanism.common.inventory.container.SelectedWindowData;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.fluids.FluidStack;
import org.jetbrains.annotations.Nullable;

/**
 * Client overlay for the ME output interface upgrade. When a machine runs in interface mode the
 * pattern tab is replaced by a nine-column interface window. Each column contains an amount
 * button, a virtual configuration slot, and a read-only stocked inventory slot.
 */
@EventBusSubscriber(modid = MekEnergistics.MODID, value = Dist.CLIENT)
public final class MeInterfaceWindowOverlay {
    private static final Component INTERFACE_BUTTON_TOOLTIP = Component.translatable("gui.mekenergistics.me_interface.button");
    private static final Component INTERFACE_WINDOW_TITLE = Component.translatable("gui.mekenergistics.me_interface.title");
    private static final Component INTERFACE_SLOT_HINT = Component.translatable("gui.mekenergistics.me_interface.slot_hint");
    private static final Component INTERFACE_AMOUNT_TOOLTIP = Component.translatable("gui.mekenergistics.me_interface.amount");
    private static final int TAB_Y = 62;
    private static final int TAB_Y_BELOW_PATTERNS = TAB_Y + 28;
    private static final int WINDOW_WIDTH = 178;
    private static final int WINDOW_HEIGHT = 125;
    private static final int SLOT_COLUMNS = MekEnergisticsConfig.PATTERN_SLOT_COLUMNS;
    private static final int CONFIG_SLOTS = MeInterfaceConfig.SLOT_COUNT;
    private static final int NAME_FIELD_HEIGHT = 12;
    private static final int ROW_Y = 18;
    private static final int CONFIG_ROW_Y = ROW_Y + 18;
    private static final int INVENTORY_ROW_Y = CONFIG_ROW_Y + 18;
    private static final int AMOUNT_FIELD_Y = 96;
    private static final int STATUS_Y = 78;
    private static final int AUTO_BUTTON_WIDTH = 80;
    private static final Identifier INTERFACE_BUTTON_ICON = Identifier.fromNamespaceAndPath(
            MekEnergistics.MODID, "textures/item/upgrade/me_output_interface.png");
    private static final Identifier AMOUNT_ICON = Identifier.fromNamespaceAndPath("ae2", "icon/cog");

    private MeInterfaceWindowOverlay() {
    }

    /** Applies a server config snapshot to the matching open interface window. */
    public static void handleConfigSync(InterfaceConfigSyncPacket packet) {
        if (!(Minecraft.getInstance().gui.screen() instanceof GuiMekanism<?> gui)) {
            return;
        }
        for (GuiWindow window : gui.getWindows()) {
            if (window instanceof MeInterfaceWindow interfaceWindow && interfaceWindow.matches(packet.pos())) {
                interfaceWindow.applyState(packet.config(), packet.inventory());
                interfaceWindow.autoCrafting = packet.autoCrafting();
                interfaceWindow.status = visibleStatus(packet.status());
                return;
            }
        }
    }

    private static Component visibleStatus(Component status) {
        if (status.getContents() instanceof TranslatableContents translation
                && (translation.getKey().equals("status.mekenergistics.missing")
                        || translation.getKey().equals("status.mekenergistics.no_pattern_for"))) {
            return Component.empty();
        }
        return status;
    }

    @SubscribeEvent
    public static void render(ScreenEvent.Render.Foreground event) {
        Target target = findTarget(event.getScreen());
        if (target == null) {
            if (event.getScreen() instanceof GuiMekanism<?> gui) {
                closeOpenInterfaceWindows(gui);
            }
            return;
        }
        buttonBounds(target.gui()).draw(event.getGuiGraphics(), hasInterfaceWindow(target.gui()), INTERFACE_BUTTON_ICON, INTERFACE_BUTTON_TOOLTIP);
    }

    @SubscribeEvent
    public static void mouseClicked(ScreenEvent.MouseButtonPressed.Pre event) {
        if (!event.getMouseButtonEvent().isLeftMouse()) {
            return;
        }
        Target target = findTarget(event.getScreen());
        if (target != null && buttonBounds(target.gui()).contains(event.getMouseX(), event.getMouseY())) {
            openInterfaceWindow(target.gui(), target);
            event.setCanceled(true);
        }
    }

    public static boolean isInterfaceMachine(Screen screen) {
        return findTarget(screen) != null;
    }

    /** The machine runs no patterns, so the pattern window has no button. */
    public static boolean isInterfaceOnly(Screen screen) {
        return screen instanceof GuiMekanism<?> gui && gui.getMenu() instanceof MekanismTileContainer<?> container
                && container.getTileEntity() instanceof MeAeMachine machine
                && canRunInterface(machine)
                && machine.getRecipeAeSupport().getClientMachineMode() == MeMachineMode.OUTPUT_INTERFACE;
    }

    private static boolean canRunInterface(MeAeMachine machine) {
        return machine instanceof com.beipuo.mekenergistics.blockentity.api.MeUpgradeableMachine upgradeable
                && upgradeable.isMeUpgradeTarget();
    }

    public static Rect2i jeiButtonArea(GuiMekanism<?> gui) {
        return buttonBounds(gui).area();
    }

    private static Target findTarget(Screen screen) {
        if (!(screen instanceof GuiMekanism<?> gui) || !(gui.getMenu() instanceof MekanismTileContainer<?> container)) {
            return null;
        }
        if (!(container.getTileEntity() instanceof MeAeMachine machine) || !canRunInterface(machine)) {
            return null;
        }
        AbstractMeAeSupport<?> support = machine.getRecipeAeSupport();
        MeMachineMode mode = support.getClientMachineMode();
        if (mode == null || !mode.isOutputInterface()) {
            return null;
        }
        return new Target(gui, container, machine);
    }

    private static void openInterfaceWindow(GuiMekanism<?> gui, Target target) {
        if (hasInterfaceWindow(gui)) {
            return;
        }
        gui.addWindow(new MeInterfaceWindow(gui, (gui.getImageWidth() - WINDOW_WIDTH) / 2, 8, target));
    }

    private static boolean hasInterfaceWindow(GuiMekanism<?> gui) {
        for (GuiWindow window : gui.getWindows()) {
            if (window instanceof MeInterfaceWindow) {
                return true;
            }
        }
        return false;
    }

    private static void closeOpenInterfaceWindows(GuiMekanism<?> gui) {
        if (!hasInterfaceWindow(gui)) {
            return; // the common case, every frame: avoid copying the window list
        }
        for (GuiWindow window : new ArrayList<>(gui.getWindows())) {
            if (window instanceof MeInterfaceWindow interfaceWindow) {
                interfaceWindow.close();
            }
        }
    }

    private static MeWindowTab buttonBounds(GuiMekanism<?> gui) {
        return MeWindowTab.at(gui, isInterfaceOnly(gui) ? TAB_Y : TAB_Y_BELOW_PATTERNS);
    }

    private record Target(GuiMekanism<?> gui, MekanismTileContainer<?> container, MeAeMachine machine) {
    }

    private static final class MeInterfaceWindow extends GuiWindow {
        private final Target target;
        private final List<GenericStack> config = new ArrayList<>();
        private final List<GenericStack> inventory = new ArrayList<>();
        private int editingSlot = -1;
        private int refreshTicks;
        private final GuiTextField amountField;
        private boolean autoCrafting;
        private Component status = Component.empty();

        private MeInterfaceWindow(IGuiWrapper gui, int x, int y, Target target) {
            super(gui, x, y, WINDOW_WIDTH, WINDOW_HEIGHT, SelectedWindowData.UNSPECIFIED);
            this.target = target;
            interactionStrategy = InteractionStrategy.ALL;
            for (int i = 0; i < CONFIG_SLOTS; i++) {
                this.config.add(null);
                this.inventory.add(null);
                int slot = i;
                addChild(new GuiSlot(SlotType.NORMAL, gui, getRelativeX() + 8 + slot * 18,
                        getRelativeY() + CONFIG_ROW_Y).setGhostHandler(new IGhostIngredientConsumer() {
                    @Override
                    public Object supportedTarget(Object ingredient) {
                        return ghostStack(ingredient);
                    }

                    @Override
                    public void accept(Object ingredient) {
                        if (ingredient instanceof GenericStack stack) {
                            setSlot(slot, stack);
                        }
                    }
                }));
            }
            this.amountField = addChild(new GuiTextField(gui, this, getRelativeX() + 92,
                    getRelativeY() + AMOUNT_FIELD_Y, 78, NAME_FIELD_HEIGHT));
            this.amountField.setMaxLength(12);
            this.amountField.setInputValidator(value -> value >= '0' && value <= '9');
            this.amountField.setEnterHandler(_ -> commitAmount());
            this.amountField.setVisible(false);
            addChild(new MekanismButton(MekanismButton.builder(gui, Component.empty(), _ -> toggleAutoCrafting())
                    .bounds(getRelativeX() + 8, getRelativeY() + AMOUNT_FIELD_Y - 1, AUTO_BUTTON_WIDTH, 14)
                    .tooltip(() -> Tooltip.create(Component.translatable(autoCraftingKey() + ".tooltip")))) {
                @Override
                public Component getMessage() {
                    return Component.translatable(autoCraftingKey());
                }
            });
            requestState();
        }

        private boolean matches(net.minecraft.core.BlockPos pos) {
            return this.target.machine().getAeOwnerTile().getBlockPos().equals(pos);
        }

        private void applyState(List<GenericStack> configuredStacks, List<GenericStack> inventoryStacks) {
            this.config.clear();
            this.inventory.clear();
            for (int i = 0; i < CONFIG_SLOTS; i++) {
                this.config.add(i < configuredStacks.size() ? configuredStacks.get(i) : null);
                this.inventory.add(i < inventoryStacks.size() ? inventoryStacks.get(i) : null);
            }
        }

        private String autoCraftingKey() {
            return "gui.mekenergistics.me_interface.auto_crafting." + (this.autoCrafting ? "on" : "off");
        }

        private boolean toggleAutoCrafting() {
            this.autoCrafting = !this.autoCrafting;
            ClientPacketDistributor.sendToServer(new SetInterfaceAutoCraftingPacket(
                    this.target.machine().getAeOwnerTile().getBlockPos(), this.autoCrafting));
            return true;
        }

        private void requestState() {
            ClientPacketDistributor.sendToServer(new RequestInterfaceConfigPacket(
                    this.target.machine().getAeOwnerTile().getBlockPos()));
        }

        @Override
        public void tick() {
            super.tick();
            if (++this.refreshTicks >= 10) {
                this.refreshTicks = 0;
                requestState();
            }
        }

        private void setSlot(int slot, @Nullable GenericStack stack) {
            if (slot < 0 || slot >= this.config.size()) {
                return;
            }
            if (this.editingSlot == slot) {
                cancelEditing();
            }
            this.config.set(slot, stack);
            ClientPacketDistributor.sendToServer(new SetInterfaceConfigPacket(
                    this.target.machine().getAeOwnerTile().getBlockPos(), slot,
                    stack == null ? null : stack.what(), stack == null ? 0 : stack.amount()));
        }

        private boolean markSlot(int slot) {
            if (Minecraft.getInstance().player == null) {
                return false;
            }
            ItemStack carried = Minecraft.getInstance().player.containerMenu.getCarried();
            if (carried.isEmpty()) {
                return false;
            }
            setSlot(slot, ghostStack(carried));
            return true;
        }

        @Nullable
        private static GenericStack ghostStack(Object ingredient) {
            if (ingredient instanceof ItemStack item && !item.isEmpty()) {
                AEItemKey key = AEItemKey.of(item);
                return MeInterfaceConfig.normalize(key, key.getMaxStackSize());
            }
            if (ingredient instanceof FluidStack fluid && !fluid.isEmpty()) {
                AEFluidKey key = AEFluidKey.of(fluid);
                return key == null ? null : MeInterfaceConfig.normalize(key, key.getAmountPerUnit());
            }
            return null;
        }

        /** Marks the fluid inside the carried container; clears the slot otherwise. */
        private boolean markContentsOrClear(int slot) {
            ItemStack carried = Minecraft.getInstance().player == null ? ItemStack.EMPTY
                    : Minecraft.getInstance().player.containerMenu.getCarried();
            GenericStack contained = carried.isEmpty() ? null : ContainerItemStrategies.getContainedStack(carried, AEKeyType.fluids());
            if (contained == null) {
                return clearSlot(slot);
            }
            setSlot(slot, MeInterfaceConfig.normalize(contained.what(), contained.what().getAmountPerUnit()));
            return true;
        }

        private boolean clearSlot(int slot) {
            setSlot(slot, null);
            return true;
        }

        private boolean startEditing(int slot) {
            GenericStack current = this.config.get(slot);
            if (current == null || current.what() == null) {
                return false;
            }
            this.editingSlot = slot;
            this.amountField.setText(Long.toString(current.amount()));
            this.amountField.setVisible(true);
            setFocused(this.amountField);
            return true;
        }

        private boolean cancelEditing() {
            this.editingSlot = -1;
            this.amountField.setVisible(false);
            if (getFocused() == this.amountField) {
                setFocused(null);
            }
            return true;
        }

        private boolean commitAmount() {
            if (this.editingSlot < 0) {
                return true;
            }
            int slot = this.editingSlot;
            GenericStack current = this.config.get(slot);
            cancelEditing();
            if (current == null || current.what() == null) {
                return true;
            }
            long amount = parseLong(this.amountField.getText(), -1);
            if (amount <= 0) {
                setSlot(slot, null);
            } else {
                setSlot(slot, new GenericStack(current.what(), Math.min(amount, Long.MAX_VALUE)));
            }
            return true;
        }

        @Override
        public ClickProcessing mouseClickedPre(MouseButtonEvent event, boolean isDoubleClick) {
            if (gui().getWindowHovering() != this) {
                return super.mouseClickedPre(event, isDoubleClick);
            }
            double mouseX = event.x();
            double mouseY = event.y();
            int configSlot = configSlotAt(mouseX, mouseY);
            int amountColumn = columnAt(mouseX, mouseY, ROW_Y, 18);
            int amountSlot = amountButtonAt(mouseX, mouseY);
            int inventorySlot = columnAt(mouseX, mouseY, INVENTORY_ROW_Y, 18);
            if (amountSlot >= 0 && event.isLeftMouse()) {
                if (this.editingSlot == amountSlot) {
                    setFocused(this.amountField);
                    return ClickProcessing.SUCCESS;
                }
                if (this.editingSlot >= 0) {
                    commitAmount();
                }
                startEditing(amountSlot);
                return ClickProcessing.SUCCESS;
            }
            if (configSlot >= 0) {
                if (event.isLeftMouse()) {
                    markSlot(configSlot);
                } else if (event.isRightMouse()) {
                    markContentsOrClear(configSlot);
                }
            }
            if (amountColumn >= 0 || configSlot >= 0 || inventorySlot >= 0) {
                return ClickProcessing.SUCCESS;
            }
            return super.mouseClickedPre(event, isDoubleClick);
        }

        @Override
        public boolean keyPressed(KeyEvent event) {
            if (this.editingSlot >= 0 && event.isEscape()) {
                return cancelEditing();
            }
            return super.keyPressed(event);
        }

        @Override
        protected void extractChildrenRenderState(GuiGraphicsExtractor guiGraphics) {
            super.extractChildrenRenderState(guiGraphics);
            drawTitleText(guiGraphics, INTERFACE_WINDOW_TITLE, getX(), getY() + 6);
            Minecraft minecraft = Minecraft.getInstance();
            int mouseX = guiGraphics.mouseX();
            int mouseY = guiGraphics.mouseY();
            boolean hoveredWindow = gui().getWindowHovering() == this;
            int hoveredAmount = hoveredWindow ? amountButtonAt(mouseX, mouseY) : -1;
            for (int column = 0; column < SLOT_COLUMNS; column++) {
                int slotX = getX() + 8 + column * 18;
                GenericStack configured = this.config.get(column);
                if (configured != null && configured.what() != null) {
                    guiGraphics.blitSprite(GuiPipeline.TEXTURED, GuiUtils.DEFAULT_BUTTON_BACKGROUND.get(true, hoveredAmount == column),
                            slotX + 1, getY() + ROW_Y + 1, 16, 16);
                    guiGraphics.blitSprite(GuiPipeline.TEXTURED, AMOUNT_ICON, slotX + 1, getY() + ROW_Y + 1, 16, 16);
                }
                drawSlot(guiGraphics, minecraft, slotX, getY() + CONFIG_ROW_Y, configured, true);
                drawSlot(guiGraphics, minecraft, slotX, getY() + INVENTORY_ROW_Y, this.inventory.get(column), false);
            }
            drawScrollingString(guiGraphics, this.status, getX() + 8, getY() + STATUS_Y, TextAlignment.LEFT,
                    titleTextColor(), width - 16, 0, false);
            drawScrollingString(guiGraphics, INTERFACE_SLOT_HINT, getX() + 8, getY() + 112, TextAlignment.LEFT,
                    titleTextColor(), width - 16, 0, false);
            if (!hoveredWindow) {
                return;
            }
            if (hoveredAmount >= 0) {
                guiGraphics.setTooltipForNextFrame(INTERFACE_AMOUNT_TOOLTIP, mouseX, mouseY);
            }
            GenericStack hovered = hoveredStack(mouseX, mouseY);
            if (hovered != null) {
                List<Component> lines = new ArrayList<>();
                if (hovered.what() instanceof AEItemKey item) {
                    lines.addAll(Screen.getTooltipFromItem(Minecraft.getInstance(), item.toStack()));
                } else {
                    lines.add(hovered.what().getDisplayName());
                }
                lines.add(Component.literal(hovered.what().formatAmount(hovered.amount(), AmountFormat.FULL)));
                guiGraphics.setTooltipForNextFrame(font(), lines, Optional.empty(), mouseX, mouseY);
            }
        }

        private void drawSlot(GuiGraphicsExtractor guiGraphics, Minecraft minecraft, int slotX, int slotY,
                @Nullable GenericStack stack, boolean showConfiguredAmount) {
            if (!showConfiguredAmount) {
                guiGraphics.blitSprite(GuiPipeline.TEXTURED, SlotType.NORMAL.getTexture(), slotX, slotY,
                        SlotType.SLOT_SIZE, SlotType.SLOT_SIZE);
            }
            if (stack == null || stack.what() == null) {
                return;
            }
            AEKeyRendering.drawInGui(minecraft, guiGraphics, slotX + 1, slotY + 1, stack.what());
            if (stack.amount() > 0 && (showConfiguredAmount || stack.amount() > 1)) {
                String amountText = stack.what().formatAmount(stack.amount(), AmountFormat.SLOT);
                StackSizeRenderer.renderSizeLabel(guiGraphics, minecraft.font,
                        slotX + 1, slotY + 1, amountText, false);
            }
        }

        @Nullable
        private GenericStack hoveredStack(int mouseX, int mouseY) {
            int configSlot = configSlotAt(mouseX, mouseY);
            if (configSlot >= 0) {
                return this.config.get(configSlot);
            }
            int inventorySlot = columnAt(mouseX, mouseY, INVENTORY_ROW_Y, 18);
            return inventorySlot >= 0 ? this.inventory.get(inventorySlot) : null;
        }

        private int configSlotAt(double mouseX, double mouseY) {
            return columnAt(mouseX, mouseY, CONFIG_ROW_Y, 18);
        }

        private int amountButtonAt(double mouseX, double mouseY) {
            int column = columnAt(mouseX, mouseY, ROW_Y, 18);
            return column >= 0 && this.config.get(column) != null ? column : -1;
        }

        private int columnAt(double mouseX, double mouseY, int rowY, int rowHeight) {
            int slotX = (int) mouseX - (getX() + 8);
            int slotY = (int) mouseY - (getY() + rowY);
            if (slotX < 0 || slotY < 0 || slotX >= SLOT_COLUMNS * 18 || slotY >= rowHeight) {
                return -1;
            }
            int column = slotX / 18;
            return column < CONFIG_SLOTS ? column : -1;
        }

        private static long parseLong(String value, long fallback) {
            try {
                return Long.parseLong(value);
            } catch (NumberFormatException ignored) {
                return fallback;
            }
        }
    }
}
