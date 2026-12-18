package io.github.sparkleeop.grabgui.client;

import io.github.sparkleeop.grabgui.capture.CaptureException;
import io.github.sparkleeop.grabgui.capture.CapturedItem;
import io.github.sparkleeop.grabgui.capture.CapturedMenu;
import io.github.sparkleeop.grabgui.capture.ItemCapture;
import io.github.sparkleeop.grabgui.capture.MenuCapture;
import io.github.sparkleeop.grabgui.config.ConfigStore;
import io.github.sparkleeop.grabgui.config.ExportFormat;
import io.github.sparkleeop.grabgui.config.GrabGuiConfig;
import io.github.sparkleeop.grabgui.export.DeluxeMenusExporter;
import io.github.sparkleeop.grabgui.export.ExportPaths;
import io.github.sparkleeop.grabgui.export.JsonExporter;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Orchestrates keybind actions: grab the active GUI, copy the held item, or open settings.
 */
public final class GrabGuiController {
    private static final Logger LOGGER = LoggerFactory.getLogger("GrabGUI");

    private final Path configPath;
    private final Path gameDirectory;
    private final String generatorVersion;

    private GrabGuiConfig config = new GrabGuiConfig();

    public GrabGuiController(Path configPath, Path gameDirectory, String generatorVersion) {
        this.configPath = configPath;
        this.gameDirectory = gameDirectory;
        this.generatorVersion = generatorVersion == null || generatorVersion.isBlank() ? "dev" : generatorVersion;
    }

    /**
     * Loads {@code config/grabgui.json}, creating it with defaults on first launch.
     * A corrupt config is left untouched and defaults are used for this session.
     */
    public void load() {
        try {
            this.config = ConfigStore.load(this.configPath);
        } catch (IOException exception) {
            LOGGER.error("Could not load {}. Using defaults for this session.", this.configPath, exception);
            this.config = new GrabGuiConfig();
            this.config.normalize();
        }
    }

    public GrabGuiConfig copyConfig() {
        return this.config.copy();
    }

    public Path configPath() {
        return this.configPath;
    }

    /**
     * Saves settings edited in the config screen.
     *
     * @return an error message for the screen, or {@code null} on success
     */
    public String saveConfigFromScreen(GrabGuiConfig edited) {
        GrabGuiConfig normalized = edited.copy();
        normalized.normalize();
        try {
            ConfigStore.save(this.configPath, normalized);
        } catch (IOException | RuntimeException exception) {
            LOGGER.error("Could not save {}", this.configPath, exception);
            return "Could not save config: " + friendlyMessage(exception);
        }
        this.config = normalized;
        return null;
    }

    public void openConfigScreen(Minecraft minecraft) {
        if (minecraft.player == null) {
            return;
        }
        Screen current = minecraft.gui.screen();
        minecraft.gui.setScreen(new GrabGuiConfigScreen(this, current));
    }

    /**
     * Captures the currently open container screen and writes it to the configured export format.
     */
    public void grabActiveMenu(Minecraft minecraft) {
        LocalPlayer player = minecraft.player;
        if (player == null) {
            return;
        }

        Screen screen = minecraft.gui.screen();
        if (!(screen instanceof AbstractContainerScreen<?> containerScreen)) {
            sendError(minecraft, "Open a container GUI first, then press the Grab GUI key.");
            return;
        }
        if (screen instanceof InventoryScreen
                || screen instanceof CreativeModeInventoryScreen
                || containerScreen.getMenu() instanceof InventoryMenu) {
            sendError(minecraft, "The player inventory cannot be grabbed. Open a server or container GUI first.");
            return;
        }

        try {
            CapturedMenu menu = MenuCapture.capture(minecraft, containerScreen, Instant.now(), this.generatorVersion);
            ExportResult result = saveMenuExport(minecraft, menu);
            notifyMenuSaved(minecraft, menu, result);
        } catch (CaptureException exception) {
            sendError(minecraft, exception.getMessage());
        } catch (Exception exception) {
            LOGGER.error("Failed to grab the active GUI", exception);
            sendError(minecraft, "Export failed: " + friendlyMessage(exception));
        }
    }

    /**
     * Copies the item in the player's main hand to the clipboard using the configured format.
     * No file is written; only the single held item is exported.
     */
    public void grabHeldItem(Minecraft minecraft) {
        LocalPlayer player = minecraft.player;
        if (player == null) {
            return;
        }
        if (minecraft.level == null) {
            sendError(minecraft, "Join a world before grabbing an item.");
            return;
        }

        ItemStack held = player.getMainHandItem();
        if (held.isEmpty()) {
            sendError(minecraft, "Hold an item in your main hand first.");
            return;
        }

        try {
            List<String> captureWarnings = new ArrayList<>();
            CapturedItem item = ItemCapture.capture(held, minecraft.level.registryAccess(), captureWarnings);

            ExportFormat format = this.config.getExportFormat();
            String clipboardText = switch (format) {
                case DELUXEMENUS -> DeluxeMenusExporter.exportItem(item);
                case JSON -> JsonExporter.exportItem(item);
            };

            try {
                minecraft.keyboardHandler.setClipboard(clipboardText);
            } catch (RuntimeException exception) {
                LOGGER.error("Could not write to the clipboard", exception);
                sendError(minecraft, "Could not copy the held item to the clipboard.");
                return;
            }

            String summary = "Copied held item (" + item.itemId() + " x" + item.count() + ") as " + format.displayName();
            if (item.warnings().isEmpty()) {
                sendActionBar(minecraft, summary, ChatFormatting.GREEN);
                sendChat(minecraft, Component.literal(summary).withStyle(ChatFormatting.GRAY));
            } else {
                boolean notesInHeader = format == ExportFormat.DELUXEMENUS;
                sendActionBar(minecraft, summary + " with " + item.warnings().size() + " note(s)", ChatFormatting.YELLOW);
                sendChat(minecraft, Component.literal(summary).withStyle(ChatFormatting.GRAY)
                        .append(Component.literal(" - " + item.warnings().size() + " note(s)"
                                        + (notesInHeader ? " in the copied comment header" : ""))
                                .withStyle(ChatFormatting.YELLOW)));
            }
        } catch (Exception exception) {
            LOGGER.error("Failed to grab the held item", exception);
            sendError(minecraft, "Item grab failed: " + friendlyMessage(exception));
        }
    }

    private ExportResult saveMenuExport(Minecraft minecraft, CapturedMenu menu) throws IOException {
        ExportFormat format = this.config.getExportFormat();
        Path directory = ExportPaths.resolveOutputDirectory(this.gameDirectory, this.config.getOutputDirectory());
        Files.createDirectories(directory);

        Path outputFile = ExportPaths.uniqueOutputFile(directory, this.config.getMenuName(), format.fileExtension(), menu.capturedAt());
        String fileName = outputFile.getFileName().toString();
        String content = switch (format) {
            case DELUXEMENUS -> DeluxeMenusExporter.exportMenu(menu, this.config, fileName);
            case JSON -> JsonExporter.exportMenu(menu);
        };

        Files.writeString(outputFile, content, StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);

        boolean copied = false;
        if (this.config.isCopyGuiExportToClipboard()) {
            try {
                minecraft.keyboardHandler.setClipboard(content);
                copied = true;
            } catch (RuntimeException exception) {
                LOGGER.warn("Could not copy the GUI export to the clipboard", exception);
            }
        }

        return new ExportResult(outputFile, format, copied, menu.items().size(), menu.warnings().size());
    }

    private void notifyMenuSaved(Minecraft minecraft, CapturedMenu menu, ExportResult result) {
        String displayPath = ExportPaths.forDisplay(this.gameDirectory, result.file());
        String action = "Saved " + menu.items().size() + " item(s) as " + result.format.displayName()
                + (result.copied ? " + clipboard" : "");
        ChatFormatting actionColor = menu.warnings().isEmpty() ? ChatFormatting.GREEN : ChatFormatting.YELLOW;
        if (!menu.warnings().isEmpty()) {
            action += " (" + menu.warnings().size() + " note(s))";
        }
        sendActionBar(minecraft, action, actionColor);

        net.minecraft.network.chat.MutableComponent chat = Component.literal("[GrabGUI] ").withStyle(ChatFormatting.GREEN)
                .append(Component.literal("Saved " + result.itemCount + " item(s) to " + displayPath
                        + " (" + result.format.displayName()
                        + (result.copied ? ", copied to clipboard" : "") + ")").withStyle(ChatFormatting.GRAY));
        if (!menu.warnings().isEmpty()) {
            chat.append(Component.literal(" - " + menu.warnings().size() + " note(s) in the export").withStyle(ChatFormatting.YELLOW));
        }
        sendChat(minecraft, chat);
    }

    private static void sendActionBar(Minecraft minecraft, String message, ChatFormatting color) {
        LocalPlayer player = minecraft.player;
        if (player == null) {
            return;
        }
        player.sendOverlayMessage(Component.literal("GrabGUI: ").withStyle(ChatFormatting.AQUA)
                .append(Component.literal(message).withStyle(color)));
    }

    private static void sendChat(Minecraft minecraft, Component message) {
        LocalPlayer player = minecraft.player;
        if (player != null) {
            player.sendSystemMessage(message);
        }
    }

    private static void sendError(Minecraft minecraft, String message) {
        LOGGER.warn("GrabGUI: {}", message);
        Component error = Component.literal("GrabGUI: ").withStyle(ChatFormatting.RED)
                .append(Component.literal(message == null ? "Unknown error" : message).withStyle(ChatFormatting.WHITE));
        sendActionBar(minecraft, message == null ? "Unknown error" : message, ChatFormatting.RED);
        sendChat(minecraft, error);
    }

    private static String friendlyMessage(Throwable throwable) {
        String message = throwable.getMessage();
        if (message == null || message.isBlank()) {
            return throwable.getClass().getSimpleName();
        }
        return message;
    }

    private record ExportResult(Path file, ExportFormat format, boolean copied, int itemCount, int warningCount) {
    }
}
