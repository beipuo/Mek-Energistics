package com.beipuo.mekenergistics.client.overlay;

import appeng.api.behaviors.ContainerItemStrategies;
import appeng.api.client.AEKeyRendering;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.AmountFormat;
import appeng.api.stacks.GenericStack;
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
import mekanism.client.SpecialColors;
import mekanism.client.gui.GuiMekanism;
import mekanism.client.gui.GuiUtils;
import mekanism.client.gui.IGuiWrapper;
import mekanism.client.gui.element.button.MekanismButton;
import mekanism.client.gui.element.button.MekanismImageButton;
import mekanism.client.gui.element.slot.SlotType;
import mekanism.client.gui.element.slot.GuiSlot;
import mekanism.client.recipe_viewer.interfaces.IRecipeViewerGhostTarget.IGhostIngredientConsumer;
import mekanism.api.chemical.ChemicalStack;
import me.ramidzkh.mekae2.ae2.MekanismKey;
import mekanism.client.gui.element.text.GuiTextField;
import mekanism.client.gui.element.window.GuiWindow;
import mekanism.client.render.IFancyFontRenderer.TextAlignment;
import mekanism.client.render.MekanismRenderer;
import mekanism.common.inventory.container.SelectedWindowData;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import mekanism.common.util.MekanismUtils;
import mekanism.common.util.MekanismUtils.ResourceType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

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
    private static final int TAB_X = 0;
    private static final int TAB_Y = 62;
    private static final int TAB_Y_BELOW_PATTERNS = TAB_Y + 28;
    private static final int TAB_SIZE = 26;
    private static final int INNER_SIZE = 18;
    private static final int INNER_X_OFFSET = 3;
    private static final int INNER_Y_OFFSET = 4;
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
    private static final ResourceLocation HOLDER_RIGHT = MekanismUtils.getResource(ResourceType.GUI, "holder_right.png");
    private static final ResourceLocation BUTTON = MekanismUtils.getResource(ResourceType.GUI, "button.png");
    private static final ResourceLocation LEFT_BUTTON = MekanismUtils.getResource(ResourceType.GUI_BUTTON, "left.png");
    private static final ResourceLocation RIGHT_BUTTON = MekanismUtils.getResource(ResourceType.GUI_BUTTON, "right.png");
    private static final ResourceLocation INTERFACE_BUTTON_ICON = ResourceLocation.fromNamespaceAndPath(
            MekEnergistics.MODID, "textures/item/upgrade_me_output_interface.png");
    private static final ResourceLocation EMPTY_INTERFACE_ICON = ResourceLocation.fromNamespaceAndPath(
            MekEnergistics.MODID, "textures/gui/slot/pattern_empty.png");
    private static final ResourceLocation AE2_STATES = ResourceLocation.fromNamespaceAndPath("ae2", "textures/guis/states.png");

    private MeInterfaceWindowOverlay() {
    }

    /** Applies a server config snapshot to the matching open interface window. */
    public static void handleConfigSync(InterfaceConfigSyncPacket packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            Minecraft minecraft = Minecraft.getInstance();
            if (!(minecraft.screen instanceof GuiMekanism<?> gui)) {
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
        });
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
    public static void render(ScreenEvent.Render.Post event) {
        Target target = findTarget(event.getScreen());
        if (target == null) {
            if (event.getScreen() instanceof GuiMekanism<?> gui) {
                closeOpenInterfaceWindows(gui);
            }
            return;
        }
        ButtonBounds bounds = buttonBounds(target.gui());
        GuiGraphics graphics = event.getGuiGraphics();
        boolean windowOpen = hasInterfaceWindow(target.gui());
        MekanismRenderer.color(graphics, SpecialColors.TAB_UPGRADE);
        GuiUtils.blitNineSlicedSized(graphics, HOLDER_RIGHT, bounds.tabX(), bounds.tabY(), TAB_SIZE, TAB_SIZE, 4, 26, 9, 0, 0, 26, 9);
        MekanismRenderer.resetColor(graphics);
        int buttonTextureY = windowOpen || bounds.contains(event.getMouseX(), event.getMouseY()) ? 40 : 20;
        GuiUtils.blitNineSlicedSized(graphics, BUTTON, bounds.buttonX(), bounds.buttonY(), INNER_SIZE, INNER_SIZE, 20, 4, 200, 20, 0, buttonTextureY, 200, 60);
        graphics.blit(INTERFACE_BUTTON_ICON, bounds.buttonX() + 1, bounds.buttonY() + 1, 0, 0, 16, 16, 16, 16);
        if (bounds.contains(event.getMouseX(), event.getMouseY())) {
            graphics.renderTooltip(target.gui().font(), INTERFACE_BUTTON_TOOLTIP, event.getMouseX(), event.getMouseY());
        }
    }

    @SubscribeEvent
    public static void mouseClicked(ScreenEvent.MouseButtonPressed.Pre event) {
        if (event.getButton() != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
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
        ButtonBounds bounds = buttonBounds(gui);
        return new Rect2i(bounds.tabX(), bounds.tabY(), TAB_SIZE, TAB_SIZE);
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
        gui.addWindow(new MeInterfaceWindow(gui, (gui.getXSize() - WINDOW_WIDTH) / 2, 8, target));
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

    private static ButtonBounds buttonBounds(GuiMekanism<?> gui) {
        return new ButtonBounds(gui.getGuiLeft() + gui.getXSize() + TAB_X,
                gui.getGuiTop() + (isInterfaceOnly(gui) ? TAB_Y : TAB_Y_BELOW_PATTERNS));
    }

    private record Target(GuiMekanism<?> gui, MekanismTileContainer<?> container, MeAeMachine machine) {
    }

    private record ButtonBounds(int x, int y) {
        private int tabX() {
            return this.x;
        }

        private int tabY() {
            return this.y;
        }

        private int buttonX() {
            return this.x + INNER_X_OFFSET;
        }

        private int buttonY() {
            return this.y + INNER_Y_OFFSET;
        }

        private boolean contains(double mouseX, double mouseY) {
            return mouseX >= buttonX() && mouseX < buttonX() + INNER_SIZE && mouseY >= buttonY() && mouseY < buttonY() + INNER_SIZE;
        }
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
                addChild(new GuiSlot(SlotType.NORMAL, gui, relativeX + 8 + slot * 18,
                        relativeY + CONFIG_ROW_Y).setGhostHandler(new IGhostIngredientConsumer() {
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
            this.amountField = addChild(new GuiTextField(gui, this, relativeX + 92,
                    relativeY + AMOUNT_FIELD_Y, 78, NAME_FIELD_HEIGHT));
            this.amountField.setMaxLength(12);
            this.amountField.setInputValidator(value -> value >= '0' && value <= '9');
            this.amountField.setEnterHandler(this::commitAmount);
            showAmountField(false);
            addChild(new MekanismButton(gui, relativeX + 8, relativeY + AMOUNT_FIELD_Y - 1, AUTO_BUTTON_WIDTH, 14,
                    Component.empty(), (element, mouseX, mouseY) -> toggleAutoCrafting()) {
                private String key() {
                    return "gui.mekenergistics.me_interface.auto_crafting." + (MeInterfaceWindow.this.autoCrafting ? "on" : "off");
                }

                @Override
                public Component getMessage() {
                    return Component.translatable(key());
                }

                @Override
                public void updateTooltip(int mouseX, int mouseY) {
                    setTooltip(Tooltip.create(Component.translatable(key() + ".tooltip")));
                    super.updateTooltip(mouseX, mouseY);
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

        /** Mekanism draws the field's frame by {@code visible}, the text by the inner widget's own flag. */
        private void showAmountField(boolean visible) {
            this.amountField.visible = visible;
            this.amountField.setVisible(visible);
        }

        private boolean toggleAutoCrafting() {
            this.autoCrafting = !this.autoCrafting;
            PacketDistributor.sendToServer(new SetInterfaceAutoCraftingPacket(
                    this.target.machine().getAeOwnerTile().getBlockPos(), this.autoCrafting));
            return true;
        }

        private void requestState() {
            PacketDistributor.sendToServer(new RequestInterfaceConfigPacket(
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
            PacketDistributor.sendToServer(new SetInterfaceConfigPacket(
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
            AEKey key = null;
            if (ingredient instanceof FluidStack fluid && !fluid.isEmpty()) {
                key = AEFluidKey.of(fluid);
            } else if (ingredient instanceof ChemicalStack chemical && !chemical.isEmpty()) {
                key = MekanismKey.of(chemical);
            }
            return key == null ? null : MeInterfaceConfig.normalize(key, key.getAmountPerUnit());
        }

        /** Marks the fluid or chemical inside the carried container; clears the slot otherwise. */
        private boolean markContentsOrClear(int slot) {
            ItemStack carried = Minecraft.getInstance().player == null ? ItemStack.EMPTY
                    : Minecraft.getInstance().player.containerMenu.getCarried();
            GenericStack contained = carried.isEmpty() ? null : ContainerItemStrategies.getContainedStack(carried);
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
            showAmountField(true);
            setFocused(this.amountField);
            return true;
        }

        private boolean cancelEditing() {
            this.editingSlot = -1;
            showAmountField(false);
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
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            int configSlot = configSlotAt(mouseX, mouseY);
            int amountColumn = columnAt(mouseX, mouseY, ROW_Y, 18);
            int amountSlot = amountButtonAt(mouseX, mouseY);
            int inventorySlot = columnAt(mouseX, mouseY, INVENTORY_ROW_Y, 18);
            if (amountSlot >= 0 && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                if (this.editingSlot == amountSlot) {
                    setFocused(this.amountField);
                    return true;
                }
                if (this.editingSlot >= 0) {
                    commitAmount();
                }
                return startEditing(amountSlot);
            }
            if (configSlot >= 0) {
                if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                    markSlot(configSlot);
                    return true;
                }
                if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
                    return markContentsOrClear(configSlot);
                }
            }
            if (amountColumn >= 0 || configSlot >= 0 || inventorySlot >= 0) {
                return true;
            }
            return super.mouseClicked(mouseX, mouseY, button);
        }

        @Override
        public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
            if (this.editingSlot >= 0 && keyCode == GLFW.GLFW_KEY_ESCAPE) {
                return cancelEditing();
            }
            return super.keyPressed(keyCode, scanCode, modifiers);
        }

        @Override
        public void renderForeground(GuiGraphics guiGraphics, int mouseX, int mouseY) {
            super.renderForeground(guiGraphics, mouseX, mouseY);
            int titleWidth = font().width(INTERFACE_WINDOW_TITLE);
            int titleX = (width - titleWidth) / 2;
            drawScrollingString(guiGraphics, INTERFACE_WINDOW_TITLE, titleX, 6, TextAlignment.LEFT,
                    titleTextColor(), titleWidth, 0, false);
            Minecraft minecraft = Minecraft.getInstance();
            int slotWidth = SlotType.NORMAL.getWidth();
            int slotHeight = SlotType.NORMAL.getHeight();
            for (int column = 0; column < SLOT_COLUMNS; column++) {
                int slotX = relativeX + 8 + column * 18;
                GenericStack configured = this.config.get(column);
                boolean buttonHovered = amountButtonAt(mouseX, mouseY) == column;
                if (configured != null && configured.what() != null) {
                    guiGraphics.blit(AE2_STATES, slotX + 1, relativeY + ROW_Y + 1,
                            buttonHovered ? 32 : 48, 64, 16, 16, 256, 256);
                }
                drawSlot(guiGraphics, minecraft, slotX, relativeY + CONFIG_ROW_Y,
                        slotWidth, slotHeight, configured, true);
                drawSlot(guiGraphics, minecraft, slotX, relativeY + INVENTORY_ROW_Y,
                        slotWidth, slotHeight, this.inventory.get(column), false);
            }
            drawScrollingString(guiGraphics, this.status, 8, STATUS_Y, TextAlignment.LEFT,
                    titleTextColor(), width - 16, 0, false);
            drawScrollingString(guiGraphics, INTERFACE_SLOT_HINT, 8, 112, TextAlignment.LEFT,
                    titleTextColor(), width - 16, 0, false);
        }

        @Override
        public void renderToolTip(GuiGraphics guiGraphics, int mouseX, int mouseY) {
            super.renderToolTip(guiGraphics, mouseX, mouseY);
            if (amountButtonAt(mouseX, mouseY) >= 0) {
                guiGraphics.renderTooltip(font(), INTERFACE_AMOUNT_TOOLTIP, mouseX, mouseY);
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
                guiGraphics.renderComponentTooltip(font(), lines, mouseX, mouseY);
            }
        }

        private void drawSlot(GuiGraphics guiGraphics, Minecraft minecraft, int slotX, int slotY,
                int slotWidth, int slotHeight, @Nullable GenericStack stack, boolean showConfiguredAmount) {
            if (!showConfiguredAmount) {
                guiGraphics.blit(SlotType.NORMAL.getTexture(), slotX, slotY, 0, 0,
                        slotWidth, slotHeight, slotWidth, slotHeight);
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
