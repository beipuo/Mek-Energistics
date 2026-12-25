package com.beipuo.mekenergistics.client.overlay;

import appeng.api.stacks.AmountFormat;
import appeng.api.stacks.GenericStack;
import appeng.client.api.AEKeyRendering;
import appeng.client.gui.me.common.StackSizeRenderer;
import com.beipuo.mekenergistics.MekEnergistics;
import com.beipuo.mekenergistics.blockentity.api.AeOutputMode;
import com.beipuo.mekenergistics.blockentity.api.MeAeMachine;
import com.beipuo.mekenergistics.blockentity.api.MeUpgradeableMachine;
import com.beipuo.mekenergistics.blockentity.support.MePatternDecodeHelper;
import com.beipuo.mekenergistics.config.MekEnergisticsConfig;
import com.beipuo.mekenergistics.network.packet.AutomationStatusPacket;
import com.beipuo.mekenergistics.network.packet.RequestAutomationStatusPacket;
import com.beipuo.mekenergistics.network.packet.SetAeOutputModePacket;
import com.beipuo.mekenergistics.network.packet.SetPassiveCraftingSettingsPacket;
import com.beipuo.mekenergistics.network.packet.SetPassiveReservePacket;
import com.beipuo.mekenergistics.network.packet.SetPassiveStockTargetPacket;
import com.beipuo.mekenergistics.network.packet.SetPatternTerminalNamePacket;
import com.beipuo.mekenergistics.network.packet.SetTerminalVisibilityPacket;
import com.beipuo.mekenergistics.upgrade.MePassiveCraftingSettings;
import com.beipuo.mekenergistics.upgrade.MePassiveOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;
import mekanism.client.gui.GuiMekanism;
import mekanism.client.gui.IGuiWrapper;
import mekanism.client.gui.element.button.MekanismButton;
import mekanism.client.gui.element.slot.GuiVirtualSlot;
import mekanism.client.gui.element.slot.SlotType;
import mekanism.client.gui.element.slot.VirtualSlotWidget;
import mekanism.client.gui.element.text.GuiTextField;
import mekanism.client.gui.element.window.GuiWindow;
import mekanism.client.render.IFancyFontRenderer.TextAlignment;
import mekanism.common.Mekanism;
import mekanism.common.inventory.container.IGUIWindow;
import mekanism.common.inventory.container.SelectedWindowData;
import mekanism.common.inventory.container.slot.InventoryContainerSlot;
import mekanism.common.inventory.container.slot.IVirtualSlot;
import mekanism.common.inventory.container.slot.VirtualInventoryContainerSlot;
import mekanism.common.inventory.container.tile.MekanismTileContainer;
import mekanism.common.inventory.slot.BasicInventorySlot;
import mekanism.common.lib.transmitter.TransmissionType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.jetbrains.annotations.Nullable;

@EventBusSubscriber(modid = MekEnergistics.MODID, value = Dist.CLIENT)
public final class MePatternWindowOverlay {
    private static final Component PATTERN_BUTTON_TOOLTIP = Component.translatable("gui.mekenergistics.me_patterns.button");
    private static final Component PATTERN_WINDOW_TITLE = Component.translatable("gui.mekenergistics.me_patterns.title");
    private static final Component RENAME_BUTTON_TOOLTIP = Component.translatable("gui.mekenergistics.me_patterns.rename");
    private static final Component TERMINAL_VISIBLE_TOOLTIP = Component.translatable("gui.mekenergistics.me_patterns.terminal_visibility.shown");
    private static final Component TERMINAL_HIDDEN_TOOLTIP = Component.translatable("gui.mekenergistics.me_patterns.terminal_visibility.hidden");
    private static final Component PASSIVE_INTERVAL_TOOLTIP = Component.translatable("gui.mekenergistics.me_patterns.passive.interval",
            MePassiveCraftingSettings.MIN_INTERVAL_TICKS, MePassiveCraftingSettings.MAX_INTERVAL_TICKS);
    private static final Component STOCK_LOW_TOOLTIP = Component.translatable("gui.mekenergistics.me_patterns.passive.stock_low");
    private static final Component STOCK_HIGH_TOOLTIP = Component.translatable("gui.mekenergistics.me_patterns.passive.stock_high");
    private static final int STOCK_ROW_Y = 112;
    private static final int STOCK_ROW_HEIGHT = 14;
    private static final int RESERVE_ROW_Y = STOCK_ROW_Y + STOCK_ROW_HEIGHT;
    private static final int STATUS_HEIGHT = 12;
    private static final Component RESERVE_LABEL = Component.translatable("gui.mekenergistics.me_patterns.passive.reserve.label");
    private static final Component RESERVE_TOOLTIP = Component.translatable("gui.mekenergistics.me_patterns.passive.reserve");
    private static final int TAB_Y = 62;
    private static final Identifier LEFT_BUTTON = Mekanism.rl("button/left");
    private static final Identifier RIGHT_BUTTON = Mekanism.rl("button/right");
    private static final Identifier CHECK_BUTTON = Mekanism.rl("button/checkmark");
    private static final Identifier PUBLIC_BUTTON = Mekanism.rl("security/public");
    private static final Identifier PRIVATE_BUTTON = Mekanism.rl("security/private");
    private static final Identifier PATTERN_BUTTON_ICON = Identifier.fromNamespaceAndPath(MekEnergistics.MODID, "textures/gui/button/pattern_button.png");
    private static final Identifier EMPTY_PATTERN_ICON = Identifier.fromNamespaceAndPath(MekEnergistics.MODID, "textures/gui/slot/pattern_empty.png");
    private static final int WINDOW_WIDTH = 178;
    private static final int WINDOW_HEIGHT = 118;
    private static final int NAME_FIELD_WIDTH = 24;
    private static final int NAME_FIELD_HEIGHT = 12;
    private static final int SLOT_COLUMNS = MekEnergisticsConfig.PATTERN_SLOT_COLUMNS;
    private static final int SLOT_ROWS = MekEnergisticsConfig.PATTERN_SLOT_ROWS;
    private static final int SLOTS_PER_PAGE = MekEnergisticsConfig.PATTERN_SLOTS_PER_PAGE;

    private MePatternWindowOverlay() {
    }

    /** Shows the server's status line in the matching open pattern window. */
    public static void handleStatus(AutomationStatusPacket packet) {
        if (Minecraft.getInstance().gui.screen() instanceof GuiMekanism<?> gui) {
            for (GuiWindow window : gui.getWindows()) {
                if (window instanceof MePatternWindow patternWindow
                        && patternWindow.target.container().getTileEntity().getBlockPos().equals(packet.pos())) {
                    patternWindow.status = packet.status().orElse(null);
                    patternWindow.cachedSlots = java.util.BitSet.valueOf(packet.cachedSlots());
                    patternWindow.returnButton.active = packet.canReturn();
                }
            }
        }
    }

    @SubscribeEvent
    public static void patternTooltip(net.neoforged.neoforge.event.entity.player.ItemTooltipEvent event) {
        if (!(Minecraft.getInstance().gui.screen() instanceof GuiMekanism<?> gui)
                || !(gui.getRawHoveredSlot() instanceof VirtualInventoryContainerSlot hovered)
                || !ItemStack.isSameItemSameComponents(hovered.getItem(), event.getItemStack())) return;
        for (GuiWindow window : gui.getWindows()) {
            if (!(window instanceof MePatternWindow patterns)) continue;
            int index = patterns.target.patternSlots().indexOf(hovered.getInventorySlot());
            if (index >= 0 && patterns.cachedSlots.get(index)) {
                event.getToolTip().add(Component.translatable("gui.mekenergistics.me_patterns.cached")
                        .withStyle(net.minecraft.ChatFormatting.GREEN));
                return;
            }
        }
    }

    @SubscribeEvent
    public static void render(ScreenEvent.Render.Foreground event) {
        // Runs every frame on every screen: only test whether this is a target here. Building the
        // full Target (records + a dozen lambdas) is deferred until the window is actually opened.
        GuiMekanism<?> targetGui = targetGui(event.getScreen());
        if (targetGui == null) {
            if (event.getScreen() instanceof GuiMekanism<?> gui) {
                closeOpenPatternWindows(gui);
            }
            return;
        }
        buttonBounds(targetGui).draw(event.getGuiGraphics(), hasPatternWindow(targetGui), PATTERN_BUTTON_ICON, PATTERN_BUTTON_TOOLTIP);
    }

    @SubscribeEvent
    public static void mouseClicked(ScreenEvent.MouseButtonPressed.Pre event) {
        if (!event.getMouseButtonEvent().isLeftMouse()) {
            return;
        }
        GuiMekanism<?> targetGui = targetGui(event.getScreen());
        if (targetGui == null || !buttonBounds(targetGui).contains(event.getMouseX(), event.getMouseY())) {
            return;
        }
        Target target = findTarget(event.getScreen());
        if (target != null) {
            openPatternWindow(target.gui(), target);
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void screenOpening(ScreenEvent.Opening event) {
        if (event.getCurrentScreen() instanceof GuiMekanism<?> gui) {
            saveOpenPatternWindows(gui);
        }
    }

    public static boolean hasPatternTarget(Screen screen) {
        return targetGui(screen) != null;
    }

    /**
     * Allocation-free version of the {@link #findTarget} checks: returns the screen when it shows
     * the pattern button. Called every frame (render hook and JEI exclusion areas).
     */
    @org.jetbrains.annotations.Nullable
    private static GuiMekanism<?> targetGui(Screen screen) {
        if (!(screen instanceof GuiMekanism<?> gui) || !(gui.getMenu() instanceof MekanismTileContainer<?> container)) {
            return null;
        }
        if (MeInterfaceWindowOverlay.isInterfaceOnly(screen)) {
            return null;
        }
        if (container.getTileEntity() instanceof MeUpgradeableMachine machine
                && machine.isMeUpgradeTarget() && machine.isMeUpgradeActive()) {
            return gui;
        }
        return null;
    }

    public static Rect2i jeiButtonArea(GuiMekanism<?> gui) {
        return buttonBounds(gui).area();
    }

    private static Target findTarget(Screen screen) {
        if (MeInterfaceWindowOverlay.isInterfaceOnly(screen)) {
            return null;
        }
        if (!(screen instanceof GuiMekanism<?> gui) || !(gui.getMenu() instanceof MekanismTileContainer<?> container)) {
            return null;
        }
        if (container.getTileEntity() instanceof MeUpgradeableMachine machine
                && machine.isMeUpgradeTarget() && machine.isMeUpgradeActive()) {
            return new Target(gui, container, machine.getPatternSlots(), new NameAccess(machine::getCustomPatternTerminalName, machine::setCustomPatternTerminalName),
                    new PassiveCraftingAccess(machine::hasPassiveCraftingUpgrade,
                            () -> machine.getPassiveCraftingSettings().intervalTicks(),
                            () -> Math.min(machine.getPassiveCraftingSettings().multiplier(), copyLimit(machine)),
                            () -> copyLimit(machine), machine::setPassiveCraftingSettings,
                            machine::getPassiveCraftingSettings),
                    new OutputAccess(machine::getAeOutputMode, machine::setAeOutputMode),
                    new TerminalVisibilityAccess(machine::isVisibleInTerminal, machine::setVisibleInPatternAccessTerminal));
        }
        return null;
    }

    private static long copyLimit(MeAeMachine machine) {
        return MePassiveCraftingSettings.copyLimit(machine.getPassiveCraftingCards());
    }

    private static void openPatternWindow(GuiMekanism<?> gui, Target target) {
        if (hasPatternWindow(gui)) {
            return;
        }
        gui.addWindow(new MePatternWindow(gui, (gui.getImageWidth() - WINDOW_WIDTH) / 2, 8, target));
    }

    private static MeWindowTab buttonBounds(GuiMekanism<?> gui) {
        return MeWindowTab.at(gui, TAB_Y);
    }

    private static boolean hasPatternWindow(GuiMekanism<?> gui) {
        for (GuiWindow window : gui.getWindows()) {
            if (window instanceof MePatternWindow) {
                return true;
            }
        }
        return false;
    }

    private static void saveOpenPatternWindows(GuiMekanism<?> gui) {
        for (GuiWindow window : gui.getWindows()) {
            if (window instanceof MePatternWindow patternWindow) {
                patternWindow.saveNameIfDirty();
            }
        }
    }

    private static void closeOpenPatternWindows(GuiMekanism<?> gui) {
        if (!hasPatternWindow(gui)) {
            return; // the common case, every frame: avoid copying the window list
        }
        for (GuiWindow window : new ArrayList<>(gui.getWindows())) {
            if (window instanceof MePatternWindow patternWindow) {
                patternWindow.close();
            }
        }
    }

    private record Target(GuiMekanism<?> gui, MekanismTileContainer<?> container,
                          List<BasicInventorySlot> patternSlots, NameAccess nameAccess,
                          PassiveCraftingAccess passiveCraftingAccess, OutputAccess outputAccess,
                          TerminalVisibilityAccess terminalVisibilityAccess) {
    }

    private record TerminalVisibilityAccess(Supplier<Boolean> getter, Consumer<Boolean> setter) {
        private boolean get() {
            return Boolean.TRUE.equals(this.getter.get());
        }

        private void set(boolean visible) {
            this.setter.accept(visible);
        }
    }

    private record NameAccess(Supplier<String> getter, Consumer<String> setter) {
        private String get() {
            return this.getter.get();
        }

        private void set(String name) {
            this.setter.accept(name);
        }
    }

    private record PassiveCraftingAccess(Supplier<Boolean> enabled, Supplier<Integer> intervalSupplier,
                                        Supplier<Long> multiplierSupplier, Supplier<Long> limitSupplier, PassiveCraftingSetter setter,
                                        Supplier<MePassiveCraftingSettings> settings) {
        private boolean isEnabled() { return Boolean.TRUE.equals(enabled.get()); }
        private int interval() { return intervalSupplier.get(); }
        private long multiplier() { return multiplierSupplier.get(); }
        private long multiplierLimit() { return limitSupplier.get(); }
        private long savedMultiplier() { return settings.get().multiplier(); }
        private long stockLow() { return settings.get().stockLow(); }
        private long stockHigh() { return settings.get().stockHigh(); }
        private long reserve() { return settings.get().reserve(); }
        private MePassiveOrder order() { return settings.get().order(); }
        private void setReserve(long reserve, MePassiveOrder order) {
            settings.get().setReserve(reserve);
            settings.get().setOrder(order);
        }
        private void setStockTarget(long low, long high) { settings.get().setStockTarget(low, high); }
        private void set(int intervalTicks, long value) { setter.set(intervalTicks, value); }
    }

    @FunctionalInterface
    private interface PassiveCraftingSetter {
        void set(int intervalTicks, long multiplier);
    }

    private record OutputAccess(Supplier<AeOutputMode> getter, Consumer<AeOutputMode> setter) {
        private AeOutputMode get() {
            return this.getter.get();
        }

        private void set(AeOutputMode mode) {
            this.setter.accept(mode);
        }
    }

    private static final class MePatternWindow extends GuiWindow {
        private final Target target;
        private final List<PatternGuiVirtualSlot> slots = new ArrayList<>(SLOTS_PER_PAGE);
        private final GuiTextField nameField;
        private final GuiTextField passiveIntervalField;
        private final GuiTextField passiveMultiplierField;
        private final GuiTextField stockLowField;
        private final GuiTextField stockHighField;
        private final GuiTextField reserveField;
        private final MekanismButton orderButton;
        @Nullable
        private Component status;
        private int statusTicks;
        private java.util.BitSet cachedSlots = new java.util.BitSet();
        private final MekanismButton returnButton;
        private long syncedReserve = Long.MIN_VALUE;
        private boolean reserveFocused;
        private int currentPage;
        private boolean nameEditorOpen;
        private String lastSavedName;
        private boolean visibleInTerminal;
        private boolean passiveCraftingEnabled;
        /** Last server values copied into the passive fields; MIN_VALUE forces the first sync. */
        private int syncedPassiveInterval = Integer.MIN_VALUE;
        private long syncedPassiveMultiplier = Long.MIN_VALUE;
        private long shownMultiplierLimit;
        private boolean passiveIntervalFocused;
        private boolean passiveMultiplierFocused;
        private long syncedStockLow = Long.MIN_VALUE;
        private long syncedStockHigh = Long.MIN_VALUE;
        private boolean stockFieldFocused;

        private MePatternWindow(IGuiWrapper gui, int x, int y, Target target) {
            super(gui, x, y, WINDOW_WIDTH, WINDOW_HEIGHT, SelectedWindowData.UNSPECIFIED);
            this.target = target;
            interactionStrategy = InteractionStrategy.ALL;
            for (int row = 0; row < SLOT_ROWS; row++) {
                for (int column = 0; column < SLOT_COLUMNS; column++) {
                    int index = row * SLOT_COLUMNS + column;
                    this.slots.add(addChild(new PatternGuiVirtualSlot(this, SlotType.NORMAL, gui, getRelativeX() + 8 + column * 18, getRelativeY() + 18 + row * 18,
                            getPatternContainerSlot(index))));
                }
            }
            this.passiveCraftingEnabled = this.target.passiveCraftingAccess().isEnabled();
            this.visibleInTerminal = this.target.terminalVisibilityAccess().get();
            addChild(MekanismButton.iconBuilder(gui, _ -> toggleTerminalVisibility())
                    .squareBounds(getRelativeX() + 18, getRelativeY() + 4, 12)
                    .toggleIcon(() -> this.visibleInTerminal, PRIVATE_BUTTON, PUBLIC_BUTTON)
                    .toggleTooltip(() -> this.visibleInTerminal, TERMINAL_VISIBLE_TOOLTIP, TERMINAL_HIDDEN_TOOLTIP)
                    .build());
            addChild(MekanismButton.iconBuilder(gui, _ -> toggleNameEditor())
                    .squareBounds(getRelativeX() + 158, getRelativeY() + 4, 12)
                    .icon(CHECK_BUTTON).tooltip(RENAME_BUTTON_TOOLTIP).build());
            this.lastSavedName = this.target.nameAccess().get();
            this.nameField = addChild(new GuiTextField(gui, this, getRelativeX() + 132, getRelativeY() + 4, NAME_FIELD_WIDTH, NAME_FIELD_HEIGHT));
            this.nameField.setMaxLength(MeAeMachine.MAX_PATTERN_TERMINAL_NAME_LENGTH);
            this.nameField.setEnterHandler(_ -> saveName());
            this.nameField.setText(this.lastSavedName);
            setNameFieldVisible(false);
            this.passiveIntervalField = addChild(new GuiTextField(gui, this, getRelativeX() + 22, getRelativeY() + 96, 21, NAME_FIELD_HEIGHT));
            this.passiveMultiplierField = addChild(new GuiTextField(gui, this, getRelativeX() + 45, getRelativeY() + 96, 21, NAME_FIELD_HEIGHT));
            this.passiveIntervalField.setTooltip(Tooltip.create(PASSIVE_INTERVAL_TOOLTIP));
            this.passiveIntervalField.setMaxLength(Integer.toString(MePassiveCraftingSettings.MAX_INTERVAL_TICKS).length());
            this.passiveMultiplierField.setMaxLength(Long.toString(MePassiveCraftingSettings.MAX_COPIES_PER_TICK).length());
            this.passiveIntervalField.setEnterHandler(_ -> savePassiveCraftingSettings());
            this.passiveMultiplierField.setEnterHandler(_ -> savePassiveCraftingSettings());
            this.stockLowField = addAmountField(gui, 22, STOCK_ROW_Y, 60, STOCK_LOW_TOOLTIP, this::saveStockTarget);
            this.stockHighField = addAmountField(gui, 98, STOCK_ROW_Y, 60, STOCK_HIGH_TOOLTIP, this::saveStockTarget);
            this.reserveField = addAmountField(gui, 50, RESERVE_ROW_Y, 42, RESERVE_TOOLTIP, () -> saveReserve(currentOrder()));
            this.orderButton = addChild(new OrderButton(gui, getRelativeX() + 96, getRelativeY() + RESERVE_ROW_Y, target,
                    () -> saveReserve(currentOrder().next())));
            this.returnButton = addChild(MekanismButton.builder(gui, Component.translatable("gui.mekenergistics.me_patterns.return"),
                    _ -> ClientPacketDistributor.sendToServer(new RequestAutomationStatusPacket(
                            target.container().getTileEntity().getBlockPos(), true)))
                    .bounds(getRelativeX() + 68, getRelativeY() + 96, 46, 12)
                    .tooltip(Component.translatable("gui.mekenergistics.me_patterns.return.tooltip")).build());
            this.returnButton.active = false;
            requestStatus();
            syncPassiveCraftingFields();
            addChild(MekanismButton.iconBuilder(gui, _ -> previousPage())
                    .squareBounds(getRelativeX() + 8, getRelativeY() + 96, 12).icon(LEFT_BUTTON).build());
            addChild(new AeOutputButton(gui, getRelativeX() + 123, getRelativeY() + 96,
                    Component.translatable("gui.mekenergistics.me_patterns.ae_output.item.short"), TransmissionType.ITEM, target));
            addChild(new AeOutputButton(gui, getRelativeX() + 137, getRelativeY() + 96,
                    Component.translatable("gui.mekenergistics.me_patterns.ae_output.fluid.short"), TransmissionType.FLUID, target));
            addChild(MekanismButton.iconBuilder(gui, _ -> nextPage())
                    .squareBounds(getRelativeRight() - 20, getRelativeY() + 96, 12).icon(RIGHT_BUTTON).build());
        }

        private GuiTextField addAmountField(IGuiWrapper gui, int x, int y, int width, Component tooltip, Runnable onEnter) {
            GuiTextField field = addChild(new GuiTextField(gui, this, getRelativeX() + x, getRelativeY() + y, width, NAME_FIELD_HEIGHT));
            field.setTooltip(Tooltip.create(tooltip));
            field.setMaxLength(12);
            field.setInputValidator(value -> value >= '0' && value <= '9');
            field.setEnterHandler(_ -> onEnter.run());
            return field;
        }

        /** An empty field means "not set", which is stored as 0. */
        private static long stockValue(GuiTextField field) {
            return field.getText().isBlank() ? 0 : parseLong(field.getText(), 0);
        }

        private boolean stockFieldsDirty() {
            return this.passiveCraftingEnabled
                    && (stockValue(this.stockLowField) != this.target.passiveCraftingAccess().stockLow()
                    || stockValue(this.stockHighField) != this.target.passiveCraftingAccess().stockHigh());
        }

        private MePassiveOrder currentOrder() {
            return this.target.passiveCraftingAccess().order();
        }

        private boolean saveReserve(MePassiveOrder order) {
            if (!this.passiveCraftingEnabled) return true;
            long reserve = stockValue(this.reserveField);
            this.syncedReserve = reserve;
            this.target.passiveCraftingAccess().setReserve(reserve, order);
            ClientPacketDistributor.sendToServer(new SetPassiveReservePacket(
                    this.target.container().getTileEntity().getBlockPos(), reserve, order.ordinal()));
            return true;
        }

        private boolean reserveDirty() {
            return this.passiveCraftingEnabled
                    && stockValue(this.reserveField) != this.target.passiveCraftingAccess().reserve();
        }

        private void requestStatus() {
            ClientPacketDistributor.sendToServer(new RequestAutomationStatusPacket(
                    this.target.container().getTileEntity().getBlockPos(), false));
        }

        @Override
        public void tick() {
            super.tick();
            if (++this.statusTicks >= 10) {
                this.statusTicks = 0;
                requestStatus();
            }
        }

        private int statusY() {
            return this.passiveCraftingEnabled ? RESERVE_ROW_Y + STOCK_ROW_HEIGHT + 2 : STOCK_ROW_Y;
        }

        private boolean saveStockTarget() {
            if (!this.passiveCraftingEnabled) return true;
            long low = stockValue(this.stockLowField);
            long high = stockValue(this.stockHighField);
            this.syncedStockLow = low;
            this.syncedStockHigh = high;
            this.target.passiveCraftingAccess().setStockTarget(low, high);
            ClientPacketDistributor.sendToServer(new SetPassiveStockTargetPacket(
                    this.target.container().getTileEntity().getBlockPos(), low, high));
            return true;
        }

        private void syncStockFields() {
            this.orderButton.setVisible(this.passiveCraftingEnabled);
            this.reserveField.setVisible(this.passiveCraftingEnabled);
            if (this.passiveCraftingEnabled && !this.reserveField.isFocused()
                    && this.syncedReserve != this.target.passiveCraftingAccess().reserve()) {
                this.syncedReserve = this.target.passiveCraftingAccess().reserve();
                this.reserveField.setText(this.syncedReserve == 0 ? "" : Long.toString(this.syncedReserve));
            }
            this.stockLowField.setVisible(this.passiveCraftingEnabled);
            this.stockHighField.setVisible(this.passiveCraftingEnabled);
            // Both fields belong together: while one is edited the other keeps its unsaved text too.
            if (!this.passiveCraftingEnabled || this.stockLowField.isFocused() || this.stockHighField.isFocused()) {
                return;
            }
            long low = this.target.passiveCraftingAccess().stockLow();
            long high = this.target.passiveCraftingAccess().stockHigh();
            if (low != this.syncedStockLow || high != this.syncedStockHigh) {
                this.stockLowField.setText(low == 0 ? "" : Long.toString(low));
                this.stockHighField.setText(high == 0 ? "" : Long.toString(high));
                this.syncedStockLow = low;
                this.syncedStockHigh = high;
            }
        }

        private boolean savePassiveCraftingSettings() {
            if (!this.passiveCraftingEnabled) return true;
            int interval = parseInt(this.passiveIntervalField.getText(), this.target.passiveCraftingAccess().interval());
            long multiplier = parseMultiplier(this.passiveMultiplierField.getText(), this.target.passiveCraftingAccess().multiplier());
            // Mirror the server's limits so the field shows the value that will actually be used
            // instead of silently accepting e.g. 1000 and running at the per-tick cap.
            interval = Math.clamp(interval, MePassiveCraftingSettings.MIN_INTERVAL_TICKS, MePassiveCraftingSettings.MAX_INTERVAL_TICKS);
            multiplier = Math.clamp(multiplier, 1, this.target.passiveCraftingAccess().multiplierLimit());
            this.passiveIntervalField.setText(Integer.toString(interval));
            this.passiveMultiplierField.setText(multiplier == 1 ? "" : Long.toString(multiplier));
            this.syncedPassiveInterval = interval;
            this.syncedPassiveMultiplier = multiplier;
            // A higher value saved with more cards installed comes back with them unless it was edited.
            long saved = multiplier == this.target.passiveCraftingAccess().multiplier()
                    ? this.target.passiveCraftingAccess().savedMultiplier() : multiplier;
            this.target.passiveCraftingAccess().set(interval, saved);
            ClientPacketDistributor.sendToServer(new SetPassiveCraftingSettingsPacket(
                    this.target.container().getTileEntity().getBlockPos(), interval, saved));
            return true;
        }

        /**
         * Shows/hides the passive crafting fields and pulls server values into them. Server values
         * are only copied when they actually change and the field is not being edited, so a value
         * the player is typing is never overwritten by the next frame.
         */
        private void syncPassiveCraftingFields() {
            this.passiveIntervalField.setVisible(this.passiveCraftingEnabled);
            this.passiveMultiplierField.setVisible(this.passiveCraftingEnabled);
            if (this.passiveCraftingEnabled) {
                int interval = this.target.passiveCraftingAccess().interval();
                long multiplier = this.target.passiveCraftingAccess().multiplier();
                long limit = this.target.passiveCraftingAccess().multiplierLimit();
                if (limit != this.shownMultiplierLimit) {
                    this.shownMultiplierLimit = limit;
                    this.passiveMultiplierField.setTooltip(Tooltip.create(
                            Component.translatable("gui.mekenergistics.me_patterns.passive.multiplier", limit)));
                }
                if (!this.passiveIntervalField.isFocused() && interval != this.syncedPassiveInterval) {
                    this.passiveIntervalField.setText(Integer.toString(interval));
                    this.syncedPassiveInterval = interval;
                }
                if (!this.passiveMultiplierField.isFocused() && multiplier != this.syncedPassiveMultiplier) {
                    this.passiveMultiplierField.setText(multiplier == 1 ? "" : Long.toString(multiplier));
                    this.syncedPassiveMultiplier = multiplier;
                }
            }
            syncStockFields();
        }

        /** Commits passive crafting edits when a field loses focus, not only on Enter. */
        private void commitPassiveFieldsOnFocusLoss() {
            boolean intervalFocused = this.passiveIntervalField.isFocused();
            boolean multiplierFocused = this.passiveMultiplierField.isFocused();
            boolean lostFocus = this.passiveIntervalFocused && !intervalFocused
                    || this.passiveMultiplierFocused && !multiplierFocused;
            this.passiveIntervalFocused = intervalFocused;
            this.passiveMultiplierFocused = multiplierFocused;
            if (lostFocus && passiveFieldsDirty()) {
                savePassiveCraftingSettings();
            }
            boolean stockFocused = this.stockLowField.isFocused() || this.stockHighField.isFocused();
            if (this.stockFieldFocused && !stockFocused && stockFieldsDirty()) {
                saveStockTarget();
            }
            this.stockFieldFocused = stockFocused;
            if (this.reserveFocused && !this.reserveField.isFocused() && reserveDirty()) {
                saveReserve(currentOrder());
            }
            this.reserveFocused = this.reserveField.isFocused();
        }

        private boolean passiveFieldsDirty() {
            if (!this.passiveCraftingEnabled) {
                return false;
            }
            int interval = this.target.passiveCraftingAccess().interval();
            long multiplier = this.target.passiveCraftingAccess().multiplier();
            return parseInt(this.passiveIntervalField.getText(), interval) != interval
                    || parseMultiplier(this.passiveMultiplierField.getText(), multiplier) != multiplier;
        }

        private static int parseInt(String value, int fallback) {
            try { return Integer.parseInt(value); } catch (NumberFormatException ignored) { return fallback; }
        }

        /** The multiplier field shows 1 as an empty field, so an empty field means 1, not "unchanged". */
        private static long parseMultiplier(String value, long fallback) {
            return value == null || value.isBlank() ? 1 : parseLong(value.trim(), fallback);
        }

        private static long parseLong(String value, long fallback) {
            try { return Long.parseLong(value); } catch (NumberFormatException ignored) { return fallback; }
        }

        private boolean toggleTerminalVisibility() {
            this.visibleInTerminal = !this.visibleInTerminal;
            this.target.terminalVisibilityAccess().set(this.visibleInTerminal);
            ClientPacketDistributor.sendToServer(new SetTerminalVisibilityPacket(this.target.container().getTileEntity().getBlockPos(), this.visibleInTerminal));
            return true;
        }

        private boolean toggleNameEditor() {
            this.nameEditorOpen = !this.nameEditorOpen;
            setNameFieldVisible(this.nameEditorOpen);
            if (this.nameEditorOpen) {
                setFocused(this.nameField);
            } else {
                saveNameIfDirty();
            }
            return true;
        }

        private boolean saveName() {
            saveNameIfDirty();
            this.nameEditorOpen = false;
            setNameFieldVisible(false);
            return true;
        }

        private void setNameFieldVisible(boolean visible) {
            this.nameField.setVisible(visible);
            if (!visible && getFocused() == this.nameField) {
                setFocused(null);
            }
        }

        private void saveNameIfDirty() {
            String name = MeAeMachine.sanitizePatternTerminalName(this.nameField.getText());
            if (name.equals(this.lastSavedName)) {
                return;
            }
            this.target.nameAccess().set(name);
            ClientPacketDistributor.sendToServer(new SetPatternTerminalNamePacket(this.target.container().getTileEntity().getBlockPos(), name));
            this.lastSavedName = name;
        }

        @Override
        public void close() {
            saveNameIfDirty();
            if (passiveFieldsDirty()) {
                savePassiveCraftingSettings();
            }
            if (stockFieldsDirty()) {
                saveStockTarget();
            }
            if (reserveDirty()) {
                saveReserve(currentOrder());
            }
            for (PatternGuiVirtualSlot slot : this.slots) {
                slot.updateVirtualSlot(this, null);
            }
            super.close();
        }

        private VirtualInventoryContainerSlot getPatternContainerSlot(int index) {
            if (index < 0 || index >= this.target.patternSlots().size()) {
                return null;
            }
            BasicInventorySlot patternSlot = this.target.patternSlots().get(index);
            for (InventoryContainerSlot containerSlot : this.target.container().getInventoryContainerSlots()) {
                if (containerSlot.getInventorySlot() == patternSlot && containerSlot instanceof VirtualInventoryContainerSlot virtualSlot) {
                    return virtualSlot;
                }
            }
            return null;
        }

        private int pageCount() {
            return Math.max(1, (this.target.patternSlots().size() + SLOTS_PER_PAGE - 1) / SLOTS_PER_PAGE);
        }

        private boolean previousPage() {
            if (this.currentPage <= 0) {
                return false;
            }
            this.currentPage--;
            updatePageSlots();
            return true;
        }

        private boolean nextPage() {
            if (this.currentPage + 1 >= pageCount()) {
                return false;
            }
            this.currentPage++;
            updatePageSlots();
            return true;
        }

        private void updatePageSlots() {
            int pageOffset = this.currentPage * SLOTS_PER_PAGE;
            for (int i = 0; i < this.slots.size(); i++) {
                this.slots.get(i).updateVirtualSlot(this, getPatternContainerSlot(pageOffset + i));
            }
        }

        @Override
        protected void extractElementRenderState(GuiGraphicsExtractor guiGraphics) {
            boolean syncedPassiveCrafting = this.target.passiveCraftingAccess().isEnabled();
            if (syncedPassiveCrafting != this.passiveCraftingEnabled) {
                this.passiveCraftingEnabled = syncedPassiveCrafting;
                syncPassiveCraftingFields();
            } else if (this.passiveCraftingEnabled) {
                commitPassiveFieldsOnFocusLoss();
                syncPassiveCraftingFields();
            }
            this.visibleInTerminal = this.target.terminalVisibilityAccess().get();
            setHeight(WINDOW_HEIGHT + (this.passiveCraftingEnabled ? 2 * STOCK_ROW_HEIGHT : 0)
                    + (this.status == null ? 0 : STATUS_HEIGHT));
            super.extractElementRenderState(guiGraphics);
            if (this.status != null) {
                drawScrollingString(guiGraphics, this.status, getX() + 8, getY() + statusY(), TextAlignment.LEFT, titleTextColor(),
                        width - 16, 0, false);
            }
            int titleWidth = Math.min(76, font().width(PATTERN_WINDOW_TITLE));
            int titleX = (width - titleWidth) / 2;
            drawScrollingString(guiGraphics, PATTERN_WINDOW_TITLE, getX() + titleX, getY() + 6, TextAlignment.LEFT,
                    titleTextColor(), titleWidth, 0, false);
            drawScrollingString(guiGraphics, Component.literal((this.currentPage + 1) + "/" + pageCount()),
                    getX() + 32, getY() + 6, TextAlignment.LEFT, titleTextColor(), titleX - 34, 0, false);
            if (this.passiveCraftingEnabled) {
                drawScrollingString(guiGraphics, RESERVE_LABEL, getX() + 8, getY() + RESERVE_ROW_Y + 2, TextAlignment.LEFT,
                        titleTextColor(), 42, 0, false);
                drawScrollingString(guiGraphics, Component.literal("→"), getX() + 84, getY() + STOCK_ROW_Y + 2, TextAlignment.CENTER,
                        titleTextColor(), 12, 0, false);
            }
        }
    }

    private static final class OrderButton extends MekanismButton {
        private final Target target;

        private OrderButton(IGuiWrapper gui, int x, int y, Target target, Runnable onPress) {
            super(MekanismButton.builder(gui, Component.empty(), _ -> onPress.run())
                    .bounds(x, y, 74, NAME_FIELD_HEIGHT)
                    .tooltip(() -> Tooltip.create(Component.translatable(key(target) + ".tooltip"))));
            this.target = target;
        }

        private static String key(Target target) {
            return "gui.mekenergistics.me_patterns.passive.order." + target.passiveCraftingAccess().order().name().toLowerCase(java.util.Locale.ROOT);
        }

        @Override
        public Component getMessage() {
            return Component.translatable(key(this.target));
        }
    }

    private static final class AeOutputButton extends MekanismButton {
        private final TransmissionType type;
        private final Target target;

        private AeOutputButton(IGuiWrapper gui, int x, int y, Component label,
                TransmissionType type, Target target) {
            super(MekanismButton.builder(gui, label, _ -> toggleOutput(target, type))
                    .squareBounds(x, y, 12).tooltip(() -> outputTooltip(target, type)));
            this.type = type;
            this.target = target;
        }

        private static boolean toggleOutput(Target target, TransmissionType type) {
            AeOutputMode mode = target.outputAccess().get().toggle(type);
            target.outputAccess().set(mode);
            ClientPacketDistributor.sendToServer(new SetAeOutputModePacket(
                    target.container().getTileEntity().getBlockPos(), mode));
            return true;
        }

        private static Tooltip outputTooltip(Target target, TransmissionType type) {
            Component state = Component.translatable(outputEnabled(target.outputAccess().get(), type)
                    ? "gui.mekenergistics.me_patterns.ae_output.on"
                    : "gui.mekenergistics.me_patterns.ae_output.off");
            return Tooltip.create(Component.translatable(outputTooltipKey(type), state));
        }

        @Override
        public int getLabelTextColor() {
            return outputEnabled(this.target.outputAccess().get(), this.type) ? 0xFF159515 : 0xFF555555;
        }

        @Override
        protected void extractText(GuiGraphicsExtractor graphics, Component text) {
            drawScrollingString(graphics, text, getX(), getY(), TextAlignment.CENTER, getLabelTextColor(),
                    getWidth(), getHeight() + 1, 0, false, getTimeOpened());
        }
    }

    private static boolean outputEnabled(AeOutputMode mode, TransmissionType type) {
        return switch (type) {
            case ITEM -> mode.items();
            case FLUID -> mode.fluids();
            default -> false;
        };
    }

    private static String outputTooltipKey(TransmissionType type) {
        return switch (type) {
            case ITEM -> "gui.mekenergistics.me_patterns.ae_output.item";
            case FLUID -> "gui.mekenergistics.me_patterns.ae_output.fluid";
            default -> "tooltip.mekenergistics.ae_output.button";
        };
    }

    private static final class PatternGuiVirtualSlot extends GuiVirtualSlot {
        @Nullable
        private IVirtualSlot virtualSlot;
        /*
         * Decoding a pattern (for crafting patterns: a recipe lookup and match) used to run for
         * every visible slot on every frame. The decoded output is memoized per slot and only
         * recomputed when the pattern stack or the client level changes.
         */
        private ItemStack decodedPattern = ItemStack.EMPTY;
        @Nullable
        private net.minecraft.world.level.Level decodedLevel;
        @Nullable
        private GenericStack decodedOutput;

        private PatternGuiVirtualSlot(IGUIWindow window, SlotType type, IGuiWrapper gui, int x, int y, @Nullable VirtualInventoryContainerSlot containerSlot) {
            // Mekanism binds a fixed slot in its constructor. Each cell here must instead follow the selected page.
            super(window, type, gui, x, y, null);
            updateVirtualSlot(window, containerSlot);
        }

        private void updateVirtualSlot(IGUIWindow window, @Nullable IVirtualSlot virtualSlot) {
            if (this.virtualSlot != null && this.virtualSlot.getLinkedWindow() == window) {
                // VirtualSlotWidget is active while its linked window exists. Detach off-page slots.
                this.virtualSlot.updatePosition(null, () -> 0, () -> 0);
            }
            this.virtualSlot = virtualSlot;
            if (virtualSlot != null) {
                virtualSlot.updatePosition(window, () -> getRelativeX() + 1, () -> getRelativeY() + 1);
            }
        }

        @Override
        public boolean isElementForSlot(IVirtualSlot virtualSlot) {
            return this.virtualSlot == virtualSlot;
        }

        @Nullable
        private VirtualSlotWidget<?> slotWidget() {
            // The screen can replace its slot widgets on resize.
            return this.virtualSlot != null && this.virtualSlot.getSlotWidget() instanceof VirtualSlotWidget<?> widget
                    ? widget : null;
        }

        @Override
        public Optional<?> getIngredient(double mouseX, double mouseY) {
            VirtualSlotWidget<?> widget = slotWidget();
            return widget == null ? Optional.empty() : Optional.of(widget.getStackToRender());
        }

        @Override
        protected void drawContents(GuiGraphicsExtractor guiGraphics) {
            VirtualSlotWidget<?> widget = slotWidget();
            int xPos = getX() + 1;
            int yPos = getY() + 1;
            if (widget == null || widget.getStackToRender().isEmpty()) {
                guiGraphics.blit(GuiPipeline.TEXTURED, EMPTY_PATTERN_ICON, xPos, yPos, 0, 0, 16, 16, 16, 16);
                if (widget != null) {
                    widget.extractVirtualWidgetRenderState(guiGraphics);
                }
                return;
            }
            GenericStack output = cachedPatternOutput(widget.getStackToRender());
            if (output != null) {
                renderPatternOutput(guiGraphics, output, xPos, yPos);
                if (widget.isHovered() || widget.isFocused()) {
                    guiGraphics.fill(xPos, yPos, xPos + 16, yPos + 16, DEFAULT_HOVER_COLOR);
                }
                return;
            }
            widget.extractVirtualWidgetRenderState(guiGraphics);
        }

        @Nullable
        private GenericStack cachedPatternOutput(ItemStack patternStack) {
            net.minecraft.world.level.Level level = Minecraft.getInstance().level;
            if (level == null) {
                return null;
            }
            boolean samePattern = patternStack == this.decodedPattern
                    || ItemStack.isSameItemSameComponents(patternStack, this.decodedPattern);
            if (level != this.decodedLevel || !samePattern) {
                this.decodedOutput = getPatternOutput(patternStack);
                this.decodedPattern = patternStack.copy();
                this.decodedLevel = level;
            }
            return this.decodedOutput;
        }

        private static GenericStack getPatternOutput(ItemStack patternStack) {
            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.level == null) {
                return null;
            }
            var pattern = MePatternDecodeHelper.safeDecode(patternStack, minecraft.level, "pattern window preview");
            if (pattern == null || pattern.getOutputs().isEmpty()) {
                return null;
            }
            return pattern.getPrimaryOutput();
        }

        private static void renderPatternOutput(GuiGraphicsExtractor guiGraphics, GenericStack output, int xPos, int yPos) {
            Minecraft minecraft = Minecraft.getInstance();
            AEKeyRendering.drawInGui(minecraft, guiGraphics, xPos, yPos, output.what());
            if (output.amount() > 0) {
                String amountText = output.what().formatAmount(output.amount(), AmountFormat.SLOT);
                StackSizeRenderer.renderSizeLabel(guiGraphics, minecraft.font, xPos, yPos, amountText, false);
            }
        }
    }
}
