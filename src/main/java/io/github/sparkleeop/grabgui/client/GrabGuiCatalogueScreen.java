package io.github.sparkleeop.grabgui.client;

import io.github.sparkleeop.grabgui.catalogue.CatalogueEntry;
import io.github.sparkleeop.grabgui.catalogue.CatalogueItem;
import io.github.sparkleeop.grabgui.catalogue.CatalogueService;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Saved-menus catalogue: lists recorded grabs and export files, previews their items, and can
 * give a whole menu (packed into shulker box(es)) or single items into the player's inventory.
 */
public final class GrabGuiCatalogueScreen extends Screen {
    private static final int PANEL_WIDTH = 480;
    private static final int PANEL_HEIGHT = 272;
    private static final int PADDING = 12;
    private static final int HEADER_HEIGHT = 34;
    private static final int FOOTER_HEIGHT = 30;
    private static final int LEFT_WIDTH = 196;
    private static final int ENTRY_ROW_HEIGHT = 30;
    private static final int ITEM_ROW_HEIGHT = 22;
    private static final int GIVE_BUTTON_WIDTH = 44;
    private static final int SHULKER_BUTTON_WIDTH = 58;
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter
            .ofPattern("yyyy-MM-dd HH:mm", Locale.ROOT)
            .withZone(ZoneOffset.UTC);

    private final GrabGuiController controller;
    private final Screen parent;

    private List<CatalogueEntry> entries = List.of();
    private List<String> scanWarnings = List.of();
    private int selectedIndex = -1;
    private int entryScroll;
    private int itemScroll;
    private Component statusMessage;
    private boolean statusIsError;

    private int panelX;
    private int panelY;
    private int listX;
    private int listY;
    private int listWidth;
    private int listHeight;
    private int detailX;
    private int detailWidth;

    private Button giveShulkerButton;
    private Button deleteButton;

    public GrabGuiCatalogueScreen(GrabGuiController controller, Screen parent) {
        super(Component.translatable("grabgui.catalogue.title"));
        this.controller = controller;
        this.parent = parent;
    }

    @Override
    protected void init() {
        int availableWidth = Math.max(0, this.width - 16);
        int availableHeight = Math.max(0, this.height - 16);
        int panelWidth = Math.min(PANEL_WIDTH, Math.max(280, availableWidth));
        int panelHeight = Math.min(PANEL_HEIGHT, Math.max(180, availableHeight));
        this.panelX = Math.max(0, (this.width - panelWidth) / 2);
        this.panelY = Math.max(0, (this.height - panelHeight) / 2);

        this.listX = this.panelX + PADDING;
        this.listY = this.panelY + HEADER_HEIGHT;
        this.listWidth = Math.min(LEFT_WIDTH, Math.max(120, panelWidth - PADDING * 2));
        this.listHeight = Math.max(40, panelHeight - HEADER_HEIGHT - FOOTER_HEIGHT - 18);
        this.detailX = this.listX + this.listWidth + 10;
        this.detailWidth = Math.max(80, this.panelX + panelWidth - PADDING - this.detailX);

        reloadEntries();

        int footerY = this.panelY + panelHeight - FOOTER_HEIGHT + 4;
        int buttonHeight = 20;
        int gap = 6;
        int totalWidth = 118 + 78 + 78 + 78 + gap * 3;
        int x = this.panelX + Math.max(PADDING, (panelWidth - totalWidth) / 2);

        this.giveShulkerButton = Button.builder(Component.translatable("grabgui.catalogue.give_shulker"), button -> giveSelectedMenu())
                .bounds(x, footerY, 118, buttonHeight)
                .build();
        addRenderableWidget(this.giveShulkerButton);
        x += 118 + gap;

        this.deleteButton = Button.builder(Component.translatable("grabgui.catalogue.delete"), button -> deleteSelected())
                .bounds(x, footerY, 78, buttonHeight)
                .build();
        addRenderableWidget(this.deleteButton);
        x += 78 + gap;

        addRenderableWidget(Button.builder(Component.translatable("grabgui.catalogue.refresh"), button -> {
                    reloadEntries();
                    this.statusMessage = Component.translatable("grabgui.catalogue.refreshed").withStyle(ChatFormatting.GREEN);
                    this.statusIsError = false;
                })
                .bounds(x, footerY, 78, buttonHeight)
                .build());
        x += 78 + gap;

        addRenderableWidget(Button.builder(Component.translatable("grabgui.catalogue.back"), button -> this.onClose())
                .bounds(x, footerY, 78, buttonHeight)
                .build());

        updateButtonState();
    }

    private void reloadEntries() {
        CatalogueService.CatalogueContents contents = this.controller.loadCatalogue(this.minecraft);
        this.entries = contents.entries();
        this.scanWarnings = contents.scanWarnings();
        if (this.entries.isEmpty()) {
            this.selectedIndex = -1;
        } else if (this.selectedIndex < 0 || this.selectedIndex >= this.entries.size()) {
            this.selectedIndex = 0;
        }
        clampScrolls();
    }

    private CatalogueEntry selected() {
        return this.selectedIndex >= 0 && this.selectedIndex < this.entries.size()
                ? this.entries.get(this.selectedIndex)
                : null;
    }

    private void updateButtonState() {
        boolean hasSelection = selected() != null;
        if (this.giveShulkerButton != null) {
            this.giveShulkerButton.active = hasSelection;
        }
        if (this.deleteButton != null) {
            this.deleteButton.active = hasSelection;
        }
    }

    private void deleteSelected() {
        CatalogueEntry entry = selected();
        if (entry == null) {
            return;
        }
        try {
            boolean removed = this.controller.deleteCatalogueEntry(entry);
            if (!removed) {
                this.statusMessage = Component.translatable("grabgui.catalogue.delete_failed").withStyle(ChatFormatting.RED);
                this.statusIsError = true;
                return;
            }
            reloadEntries();
            this.statusMessage = Component.translatable("grabgui.catalogue.deleted").withStyle(ChatFormatting.GREEN);
            this.statusIsError = false;
        } catch (IOException exception) {
            this.statusMessage = Component.literal("Delete failed: " + exception.getMessage()).withStyle(ChatFormatting.RED);
            this.statusIsError = true;
        }
    }

    private void giveSelectedMenu() {
        CatalogueEntry entry = selected();
        if (entry != null) {
            this.controller.giveCatalogueMenu(this.minecraft, entry);
        }
    }

    @Override
    public void onClose() {
        if (this.minecraft != null) {
            this.minecraft.gui.setScreen(this.parent);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mouseX = event.x();
        double mouseY = event.y();

        if (event.button() == 0) {
            CatalogueEntry entry = selected();
            if (entry != null && mouseX >= this.detailX && mouseX < this.detailX + this.detailWidth) {
                int index = (int) ((mouseY - (this.listY + 34)) / ITEM_ROW_HEIGHT) + this.itemScroll;
                List<CatalogueItem> items = detailItems(entry);
                if (index >= 0 && index < items.size()) {
                    int rowY = this.listY + 34 + (index - this.itemScroll) * ITEM_ROW_HEIGHT;
                    int shulkerX = this.detailX + this.detailWidth - SHULKER_BUTTON_WIDTH;
                    int giveX = shulkerX - GIVE_BUTTON_WIDTH - 4;
                    CatalogueItem item = items.get(index);
                    if (mouseY >= rowY && mouseY < rowY + ITEM_ROW_HEIGHT) {
                        if (mouseX >= shulkerX) {
                            this.controller.giveCatalogueItem(this.minecraft, entry, item, true);
                            return true;
                        }
                        if (mouseX >= giveX && mouseX < shulkerX - 4) {
                            this.controller.giveCatalogueItem(this.minecraft, entry, item, false);
                            return true;
                        }
                    }
                }
            }

            if (mouseX >= this.listX && mouseX < this.listX + this.listWidth
                    && mouseY >= this.listY && mouseY < this.listY + this.listHeight) {
                int index = (int) ((mouseY - this.listY) / ENTRY_ROW_HEIGHT) + this.entryScroll;
                if (index >= 0 && index < this.entries.size()) {
                    this.selectedIndex = index;
                    this.itemScroll = 0;
                    updateButtonState();
                    return true;
                }
            }
        }

        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        boolean handled = super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        if (handled) {
            return true;
        }
        int delta = (int) Math.signum(scrollY) * -3;
        if (mouseX >= this.listX && mouseX < this.listX + this.listWidth) {
            this.entryScroll += delta;
            clampScrolls();
            return true;
        }
        if (mouseX >= this.detailX && mouseX < this.detailX + this.detailWidth) {
            this.itemScroll += delta;
            clampScrolls();
            return true;
        }
        return false;
    }

    private void clampScrolls() {
        int maxEntryScroll = Math.max(0, this.entries.size() - visibleEntryRows());
        this.entryScroll = Math.max(0, Math.min(this.entryScroll, maxEntryScroll));
        CatalogueEntry entry = selected();
        int itemCount = entry == null ? 0 : detailItems(entry).size();
        int maxItemScroll = Math.max(0, itemCount - visibleItemRows());
        this.itemScroll = Math.max(0, Math.min(this.itemScroll, maxItemScroll));
    }

    private int visibleEntryRows() {
        return Math.max(1, this.listHeight / ENTRY_ROW_HEIGHT);
    }

    private int visibleItemRows() {
        return Math.max(1, (this.listHeight - 34) / ITEM_ROW_HEIGHT);
    }

    private List<CatalogueItem> detailItems(CatalogueEntry entry) {
        return entry.items();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        drawPanel(graphics);
        drawEntries(graphics, mouseX, mouseY);
        drawDetail(graphics, mouseX, mouseY);
        drawStatus(graphics);

        super.extractRenderState(graphics, mouseX, mouseY, delta);
    }

    private void drawPanel(GuiGraphicsExtractor graphics) {
        int panelWidth = this.listX + this.listWidth + 10 + this.detailWidth + PADDING - this.panelX;
        int panelHeight = this.panelY + HEADER_HEIGHT + this.listHeight + 18 + FOOTER_HEIGHT - this.panelY;

        graphics.fill(this.panelX, this.panelY, this.panelX + panelWidth, this.panelY + panelHeight, 0xD0101010);
        int border = 0xFF5A5A5A;
        graphics.fill(this.panelX, this.panelY, this.panelX + panelWidth, this.panelY + 1, border);
        graphics.fill(this.panelX, this.panelY + panelHeight - 1, this.panelX + panelWidth, this.panelY + panelHeight, border);
        graphics.fill(this.panelX, this.panelY, this.panelX + 1, this.panelY + panelHeight, border);
        graphics.fill(this.panelX + panelWidth - 1, this.panelY, this.panelX + panelWidth, this.panelY + panelHeight, border);

        graphics.centeredText(this.font,
                Component.translatable("grabgui.catalogue.title").withStyle(ChatFormatting.BOLD, ChatFormatting.WHITE),
                this.panelX + panelWidth / 2, this.panelY + 8, 0xFFFFFFFF);
        graphics.centeredText(this.font,
                Component.translatable("grabgui.catalogue.subtitle").withStyle(ChatFormatting.GRAY),
                this.panelX + panelWidth / 2, this.panelY + 20, 0xFFAAAAAA);

        graphics.text(this.font, Component.translatable("grabgui.catalogue.menus").withStyle(ChatFormatting.AQUA),
                this.listX, this.listY - 10, 0xFF55FFFF);
        graphics.text(this.font, Component.translatable("grabgui.catalogue.items").withStyle(ChatFormatting.AQUA),
                this.detailX, this.listY - 10, 0xFF55FFFF);
    }

    private void drawEntries(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        graphics.fill(this.listX - 1, this.listY - 1, this.listX + this.listWidth + 1, this.listY + this.listHeight + 1, 0xFF3A3A3A);
        graphics.fill(this.listX, this.listY, this.listX + this.listWidth, this.listY + this.listHeight, 0xFF181818);

        if (this.entries.isEmpty()) {
            int y = this.listY + 6;
            graphics.text(this.font, truncate("No saved menus found.", this.listWidth - 8), this.listX + 4, y, 0xFFFFFFFF);
            y += 12;
            graphics.text(this.font, truncate("Grab a GUI (F6) or held item (F7) to record one here.", this.listWidth - 8),
                    this.listX + 4, y, 0xFFAAAAAA);
            y += 12;
            int shown = 0;
            for (String warning : this.scanWarnings) {
                if (shown >= 6) {
                    graphics.text(this.font, truncate("+ " + (this.scanWarnings.size() - shown) + " more (see latest.log)", this.listWidth - 8),
                            this.listX + 4, y, 0xFFFFFFAA);
                    break;
                }
                graphics.text(this.font, truncate(warning, this.listWidth - 8), this.listX + 4, y, 0xFFFFFFAA);
                y += 12;
                shown++;
            }
            return;
        }

        int visible = visibleEntryRows();
        for (int row = 0; row < visible; row++) {
            int index = this.entryScroll + row;
            if (index >= this.entries.size()) {
                break;
            }
            CatalogueEntry entry = this.entries.get(index);
            int y = this.listY + row * ENTRY_ROW_HEIGHT;
            boolean isSelected = index == this.selectedIndex;
            boolean hovered = mouseX >= this.listX && mouseX < this.listX + this.listWidth
                    && mouseY >= y && mouseY < y + ENTRY_ROW_HEIGHT;

            if (isSelected) {
                graphics.fill(this.listX + 2, y + 2, this.listX + this.listWidth - 2, y + ENTRY_ROW_HEIGHT - 2, 0xFF2A4A6A);
            } else if (hovered) {
                graphics.fill(this.listX + 2, y + 2, this.listX + this.listWidth - 2, y + ENTRY_ROW_HEIGHT - 2, 0xFF242424);
            }

            String title = truncate(entry.displayTitle(), this.listWidth - 10);
            String meta = truncate(metaLine(entry), this.listWidth - 10);
            graphics.text(this.font, title, this.listX + 5, y + 4, 0xFFFFFFFF);
            graphics.text(this.font, meta, this.listX + 5, y + 16, 0xFFAAAAAA);
        }

        drawScrollbar(graphics, this.listX + this.listWidth - 5, this.listY, this.listHeight,
                this.entries.size(), visibleEntryRows(), this.entryScroll, ENTRY_ROW_HEIGHT);
    }

    private void drawDetail(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        CatalogueEntry entry = selected();
        int top = this.listY;
        int bottom = this.listY + this.listHeight;
        graphics.fill(this.detailX - 1, top - 1, this.detailX + this.detailWidth + 1, bottom + 1, 0xFF3A3A3A);
        graphics.fill(this.detailX, top, this.detailX + this.detailWidth, bottom, 0xFF181818);

        if (entry == null) {
            graphics.text(this.font, truncate("Select a saved menu to preview its items.", this.detailWidth - 8),
                    this.detailX + 4, top + 6, 0xFFAAAAAA);
            return;
        }

        String heading = truncate(entry.displayTitle() + "  ·  " + entry.items().size() + " item(s)  ·  " + entry.rows() + "×9",
                this.detailWidth - 8);
        graphics.text(this.font, heading, this.detailX + 4, top + 4, 0xFFFFFFFF);
        String source = truncate(entry.sourceServer() + " · " + DATE_FORMAT.format(entry.capturedAt())
                + (entry.isHeldItem() ? " · held item" : ""), this.detailWidth - 8);
        graphics.text(this.font, source, this.detailX + 4, top + 16, 0xFFAAAAAA);
        graphics.fill(this.detailX + 4, top + 27, this.detailX + this.detailWidth - 4, top + 28, 0xFF3A3A3A);

        List<CatalogueItem> items = detailItems(entry);
        int visible = visibleItemRows();
        for (int row = 0; row < visible; row++) {
            int index = this.itemScroll + row;
            if (index >= items.size()) {
                break;
            }
            CatalogueItem item = items.get(index);
            int y = top + 34 + row * ITEM_ROW_HEIGHT;
            boolean hovered = mouseX >= this.detailX && mouseX < this.detailX + this.detailWidth
                    && mouseY >= y && mouseY < y + ITEM_ROW_HEIGHT;
            if (hovered) {
                graphics.fill(this.detailX + 2, y + 1, this.detailX + this.detailWidth - 2, y + ITEM_ROW_HEIGHT - 1, 0xFF242424);
            }

            int buttonsWidth = GIVE_BUTTON_WIDTH + 4 + SHULKER_BUTTON_WIDTH;
            String label = truncate("#" + item.slot() + "  " + item.displayName() + "  ×" + item.count(),
                    this.detailWidth - buttonsWidth - 12);
            graphics.text(this.font, label, this.detailX + 4, y + 7, 0xFFFFFFFF);

            drawMiniButton(graphics, this.detailX + this.detailWidth - buttonsWidth - 4, y + 2,
                    GIVE_BUTTON_WIDTH, ITEM_ROW_HEIGHT - 4, "Give", mouseX, mouseY);
            drawMiniButton(graphics, this.detailX + this.detailWidth - SHULKER_BUTTON_WIDTH - 4, y + 2,
                    SHULKER_BUTTON_WIDTH, ITEM_ROW_HEIGHT - 4, "Shulker", mouseX, mouseY);
        }

        if (items.isEmpty()) {
            graphics.text(this.font, "This menu has no items.", this.detailX + 4, top + 40, 0xFFAAAAAA);
        }

        drawScrollbar(graphics, this.detailX + this.detailWidth - 5, top + 34, this.listHeight - 34,
                items.size(), visibleItemRows(), this.itemScroll, ITEM_ROW_HEIGHT);
    }

    private void drawMiniButton(GuiGraphicsExtractor graphics, int x, int y, int width, int height, String label, int mouseX, int mouseY) {
        boolean hovered = mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
        graphics.fill(x, y, x + width, y + height, hovered ? 0xFF4A6A8A : 0xFF2E2E2E);
        graphics.fill(x, y, x + width, y + 1, 0xFF6A6A6A);
        graphics.fill(x, y + height - 1, x + width, y + height, 0xFF1A1A1A);
        int textWidth = this.font.width(label);
        graphics.text(this.font, label, x + Math.max(1, (width - textWidth) / 2), y + 4, 0xFFFFFFFF);
    }

    private void drawScrollbar(GuiGraphicsExtractor graphics, int x, int y, int height, int total, int visible, int scroll, int rowHeight) {
        if (total <= visible || height <= 0) {
            return;
        }
        int trackHeight = height;
        int thumbHeight = Math.max(12, trackHeight * visible / Math.max(1, total));
        int maxScroll = Math.max(1, total - visible);
        int thumbY = y + Math.min(trackHeight - thumbHeight, scroll * (trackHeight - thumbHeight) / maxScroll);
        graphics.fill(x, y, x + 3, y + trackHeight, 0xFF2A2A2A);
        graphics.fill(x, thumbY, x + 3, thumbY + thumbHeight, 0xFF7A7A7A);
    }

    private void drawStatus(GuiGraphicsExtractor graphics) {
        int y = this.listY + this.listHeight + 4;
        Component message = this.statusMessage;
        if (message == null && !this.scanWarnings.isEmpty()) {
            message = Component.literal(truncate(this.scanWarnings.get(0)
                    + (this.scanWarnings.size() > 1 ? " (+" + (this.scanWarnings.size() - 1) + " more)" : ""),
                    Math.max(40, this.panelX + 480 - this.listX)))
                    .withStyle(ChatFormatting.YELLOW);
        }
        if (message != null) {
            int color = this.statusIsError ? 0xFFFF5555 : 0xFFFFAA00;
            if (this.statusMessage != null && !this.statusIsError) {
                color = 0xFF55FF55;
            }
            if (this.statusMessage == null) {
                color = 0xFFFFAA00;
            }
            graphics.text(this.font, message, this.listX, y, color);
        }
    }

    private String metaLine(CatalogueEntry entry) {
        String date = DATE_FORMAT.format(entry.capturedAt());
        String origin = switch (entry.origin()) {
            case CatalogueEntry.ORIGIN_RECORDED -> entry.isHeldItem() ? "held item" : "grabbed";
            case CatalogueEntry.ORIGIN_JSON_FILE -> "JSON file";
            case CatalogueEntry.ORIGIN_YAML_FILE -> "DeluxeMenus YAML";
            default -> entry.origin();
        };
        return date + " · " + entry.items().size() + " item(s) · " + origin;
    }

    private String truncate(String text, int maxWidth) {
        if (text == null) {
            return "";
        }
        if (maxWidth <= 4 || this.font.width(text) <= maxWidth) {
            return text;
        }
        return this.font.plainSubstrByWidth(text, Math.max(0, maxWidth - 6)) + "…";
    }

    @SuppressWarnings("unused")
    private List<CatalogueEntry> unusedAnchor() {
        List<CatalogueEntry> copy = new ArrayList<>(this.entries);
        return copy;
    }
}
