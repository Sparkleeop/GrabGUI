package io.github.sparkleeop.grabgui.client;

import io.github.sparkleeop.grabgui.config.GrabGuiConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * Vanilla-widget settings screen for {@code config/grabgui.json}. No extra UI library is needed.
 */
public final class GrabGuiConfigScreen extends Screen {
    private static final int PANEL_WIDTH = 356;
    private static final int PANEL_HEIGHT = 294;
    private static final int PADDING_X = 20;
    private static final int CONTROL_WIDTH = 168;
    private static final int ROW_HEIGHT = 26;
    private static final int ROWS_START = 54;
    private static final int LABEL_GAP = 10;

    private final GrabGuiController controller;
    private final Screen parent;
    private final GrabGuiConfig working;

    private int panelX;
    private int panelY;
    private int errorY;
    private Component errorMessage;

    private EditBox outputDirectoryBox;
    private EditBox menuNameBox;
    private EditBox openCommandBox;

    public GrabGuiConfigScreen(GrabGuiController controller, Screen parent) {
        super(Component.translatable("grabgui.screen.title"));
        this.controller = controller;
        this.parent = parent;
        this.working = controller.copyConfig();
        this.working.normalize();
    }

    @Override
    protected void init() {
        this.panelX = Math.max(0, (this.width - PANEL_WIDTH) / 2);
        this.panelY = Math.max(2, (this.height - PANEL_HEIGHT) / 2);

        int contentX = this.panelX + PADDING_X;
        int controlX = this.panelX + PANEL_WIDTH - PADDING_X - CONTROL_WIDTH;
        int labelWidth = controlX - contentX - LABEL_GAP;
        int rowsStart = this.panelY + ROWS_START;
        this.errorY = this.panelY + 239;

        Component title = Component.translatable("grabgui.screen.title").withStyle(ChatFormatting.BOLD, ChatFormatting.WHITE);
        addCenteredLabel(title, this.panelY + 13, PANEL_WIDTH, 12);
        Component subtitle = Component.translatable("grabgui.screen.subtitle").withStyle(ChatFormatting.GRAY);
        addCenteredLabel(subtitle, this.panelY + 31, PANEL_WIDTH, 10);

        // Row 0: export format (cycles DeluxeMenus YAML <-> JSON)
        addLabel("grabgui.config.format", contentX, rowsStart + 5, labelWidth);
        Button formatButton = Button.builder(
                        Component.literal(this.working.getExportFormat().displayName()),
                        button -> {
                            this.working.setExportFormat(this.working.getExportFormat().next());
                            button.setMessage(Component.literal(this.working.getExportFormat().displayName()));
                            this.errorMessage = null;
                        })
                .bounds(controlX, rowsStart, CONTROL_WIDTH, 20)
                .build();
        addRenderableWidget(formatButton);

        // Row 1: output directory
        int row1 = rowsStart + ROW_HEIGHT;
        addLabel("grabgui.config.output_directory", contentX, row1 + 5, labelWidth);
        this.outputDirectoryBox = new EditBox(this.font, controlX, row1, CONTROL_WIDTH, 20,
                Component.translatable("grabgui.config.output_directory"));
        this.outputDirectoryBox.setMaxLength(160);
        this.outputDirectoryBox.setValue(this.working.getOutputDirectory());
        this.outputDirectoryBox.setHint(Component.translatable("grabgui.config.hint.output_directory"));
        addRenderableWidget(this.outputDirectoryBox);

        // Row 2: menu name
        int row2 = rowsStart + ROW_HEIGHT * 2;
        addLabel("grabgui.config.menu_name", contentX, row2 + 5, labelWidth);
        this.menuNameBox = new EditBox(this.font, controlX, row2, CONTROL_WIDTH, 20,
                Component.translatable("grabgui.config.menu_name"));
        this.menuNameBox.setMaxLength(GrabGuiConfig.MAX_NAME_LENGTH);
        this.menuNameBox.setValue(this.working.getMenuName());
        this.menuNameBox.setHint(Component.translatable("grabgui.config.hint.menu_name"));
        addRenderableWidget(this.menuNameBox);

        // Row 3: open command
        int row3 = rowsStart + ROW_HEIGHT * 3;
        addLabel("grabgui.config.open_command", contentX, row3 + 5, labelWidth);
        this.openCommandBox = new EditBox(this.font, controlX, row3, CONTROL_WIDTH, 20,
                Component.translatable("grabgui.config.open_command"));
        this.openCommandBox.setMaxLength(GrabGuiConfig.MAX_NAME_LENGTH);
        this.openCommandBox.setValue(this.working.getOpenCommand());
        this.openCommandBox.setHint(Component.translatable("grabgui.config.hint.open_command"));
        addRenderableWidget(this.openCommandBox);

        // Row 4: register_command toggle
        int row4 = rowsStart + ROW_HEIGHT * 4;
        addLabel("grabgui.config.register_command", contentX, row4 + 5, labelWidth);
        addRenderableWidget(Button.builder(enabledLabel(this.working.isRegisterCommand()), button -> {
                    this.working.setRegisterCommand(!this.working.isRegisterCommand());
                    button.setMessage(enabledLabel(this.working.isRegisterCommand()));
                    this.errorMessage = null;
                })
                .bounds(controlX, row4, CONTROL_WIDTH, 20)
                .build());

        // Row 5: copy GUI exports to clipboard toggle
        int row5 = rowsStart + ROW_HEIGHT * 5;
        addLabel("grabgui.config.copy_clipboard", contentX, row5 + 5, labelWidth);
        addRenderableWidget(Button.builder(enabledLabel(this.working.isCopyGuiExportToClipboard()), button -> {
                    this.working.setCopyGuiExportToClipboard(!this.working.isCopyGuiExportToClipboard());
                    button.setMessage(enabledLabel(this.working.isCopyGuiExportToClipboard()));
                    this.errorMessage = null;
                })
                .bounds(controlX, row5, CONTROL_WIDTH, 20)
                .build());

        // Row 6: force long commands (user asserts the server allows >256-char player commands,
        // e.g. Paper restarted with -Dpaper.maxChatCommandInputSize=32767)
        int row6 = rowsStart + ROW_HEIGHT * 6;
        addLabel("grabgui.config.force_long_commands", contentX, row6 + 5, labelWidth);
        addRenderableWidget(Button.builder(enabledLabel(this.working.isForceLongCommands()), button -> {
                    this.working.setForceLongCommands(!this.working.isForceLongCommands());
                    button.setMessage(enabledLabel(this.working.isForceLongCommands()));
                    this.errorMessage = null;
                })
                .bounds(controlX, row6, CONTROL_WIDTH, 20)
                .build());

        int buttonWidth = 100;
        int gap = 8;
        int buttonsX = this.panelX + (PANEL_WIDTH - (buttonWidth * 3 + gap * 2)) / 2;
        int buttonsY = this.panelY + 258;
        addRenderableWidget(Button.builder(Component.translatable("grabgui.catalogue.open_button"), button -> this.openCatalogue())
                .bounds(buttonsX, buttonsY, buttonWidth, 20)
                .build());
        addRenderableWidget(Button.builder(Component.translatable("grabgui.config.save"), button -> this.save())
                .bounds(buttonsX + buttonWidth + gap, buttonsY, buttonWidth, 20)
                .build());
        addRenderableWidget(Button.builder(Component.translatable("grabgui.config.cancel"), button -> this.onClose())
                .bounds(buttonsX + (buttonWidth + gap) * 2, buttonsY, buttonWidth, 20)
                .build());
    }

    private void addLabel(String translationKey, int x, int y, int width) {
        Component label = Component.translatable(translationKey).withStyle(ChatFormatting.WHITE);
        addRenderableWidget(new StringWidget(x, y, width, 10, label, this.font));
    }

    private void addCenteredLabel(Component message, int y, int availableWidth, int height) {
        int textWidth = this.font.width(message);
        int x = this.panelX + Math.max(0, (availableWidth - textWidth) / 2);
        addRenderableWidget(new StringWidget(x, y, Math.max(textWidth, 1) + 2, height, message, this.font));
    }

    private static Component enabledLabel(boolean enabled) {
        return Component.translatable(enabled ? "grabgui.config.enabled" : "grabgui.config.disabled")
                .withStyle(enabled ? ChatFormatting.GREEN : ChatFormatting.GRAY);
    }

    private void saveFieldsToWorking() {
        if (this.outputDirectoryBox != null) {
            this.working.setOutputDirectory(this.outputDirectoryBox.getValue());
        }
        if (this.menuNameBox != null) {
            this.working.setMenuName(this.menuNameBox.getValue());
        }
        if (this.openCommandBox != null) {
            this.working.setOpenCommand(this.openCommandBox.getValue());
        }
    }

    private void openCatalogue() {
        saveFieldsToWorking();
        this.controller.openCatalogue(this.minecraft, this);
    }

    private void save() {
        saveFieldsToWorking();
        GrabGuiConfig edited = this.working.copy();
        String error = this.controller.saveConfigFromScreen(edited);
        if (error != null) {
            this.errorMessage = Component.literal(error).withStyle(ChatFormatting.RED);
            return;
        }

        this.errorMessage = null;
        if (this.minecraft != null && this.minecraft.player != null) {
            this.minecraft.player.sendOverlayMessage(
                    Component.literal("GrabGUI: ").withStyle(ChatFormatting.AQUA)
                            .append(Component.translatable("grabgui.message.settings_saved").withStyle(ChatFormatting.GREEN))
            );
            if (edited.isForceLongCommands()) {
                this.minecraft.player.sendSystemMessage(
                        Component.literal("GrabGUI: ").withStyle(ChatFormatting.YELLOW)
                                .append(Component.translatable("grabgui.message.force_long_warning").withStyle(ChatFormatting.YELLOW)));
            }
        }
        this.onClose();
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.gui.setScreen(this.parent);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        boolean handled = super.mouseClicked(event, doubleClick);
        if (!handled) {
            this.setFocused(null);
        }
        return handled;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        graphics.fill(this.panelX, this.panelY, this.panelX + PANEL_WIDTH, this.panelY + PANEL_HEIGHT, 0xD0101010);
        int border = 0xFF5A5A5A;
        graphics.fill(this.panelX, this.panelY, this.panelX + PANEL_WIDTH, this.panelY + 1, border);
        graphics.fill(this.panelX, this.panelY + PANEL_HEIGHT - 1, this.panelX + PANEL_WIDTH, this.panelY + PANEL_HEIGHT, border);
        graphics.fill(this.panelX, this.panelY, this.panelX + 1, this.panelY + PANEL_HEIGHT, border);
        graphics.fill(this.panelX + PANEL_WIDTH - 1, this.panelY, this.panelX + PANEL_WIDTH, this.panelY + PANEL_HEIGHT, border);

        super.extractRenderState(graphics, mouseX, mouseY, delta);

        if (this.errorMessage != null) {
            graphics.centeredText(this.font, this.errorMessage, this.width / 2, this.errorY, 0xFFFF5555);
        }
    }
}
