package io.github.sparkleeop.grabgui.capture;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import io.github.sparkleeop.grabgui.export.LegacyText;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Captures the currently open container screen from live client state.
 */
public final class MenuCapture {
    private MenuCapture() {
    }

    /**
     * @param minecraft        client instance
     * @param screen           currently open screen, which must be an {@link AbstractContainerScreen}
     * @param capturedAt       timestamp to record
     * @param generatorVersion GrabGUI version string
     * @throws CaptureException when there is nothing capturable
     */
    public static CapturedMenu capture(Minecraft minecraft, AbstractContainerScreen<?> screen, Instant capturedAt,
                                       String generatorVersion) throws CaptureException {
        if (minecraft == null || screen == null) {
            throw new CaptureException("No container screen is open.");
        }
        LocalPlayer player = minecraft.player;
        if (player == null || minecraft.level == null) {
            throw new CaptureException("Join a world before grabbing a GUI.");
        }

        AbstractContainerMenu menu = screen.getMenu();
        Inventory playerInventory = player.getInventory();
        List<Slot> topSlots = new ArrayList<>();
        for (Slot slot : menu.slots) {
            if (slot.container == playerInventory) {
                continue;
            }
            // Only real container slots carry server GUI items; player inventory slots are skipped.
            topSlots.add(slot);
        }

        if (topSlots.isEmpty()) {
            throw new CaptureException("This screen has no top container slots to capture.");
        }

        List<SlotLayout.SlotPosition> positions = new ArrayList<>(topSlots.size());
        for (Slot slot : topSlots) {
            positions.add(new SlotLayout.SlotPosition(slot.x, slot.y));
        }

        SlotLayout layout;
        try {
            layout = SlotLayout.compute(positions);
        } catch (IllegalArgumentException exception) {
            throw new CaptureException("Could not determine the GUI layout.", exception);
        }

        HolderLookup.Provider registryAccess = minecraft.level.registryAccess();
        List<String> warnings = new ArrayList<>();
        if (layout.reflowed()) {
            warnings.add("This screen is not a 9-column chest; its top slots were re-flowed into chest rows for DeluxeMenus.");
        }
        if (layout.droppedCount() > 0) {
            warnings.add(layout.droppedCount() + " slot(s) were outside DeluxeMenus' 54-slot (6 row) limit and were omitted.");
        }

        List<CapturedSlot> capturedSlots = new ArrayList<>();
        for (int i = 0; i < topSlots.size(); i++) {
            int deluxeSlot = layout.slotForTopSlot(i);
            if (deluxeSlot < 0) {
                continue;
            }

            Slot slot = topSlots.get(i);
            ItemStack stack = slot.getItem();
            if (stack.isEmpty()) {
                continue;
            }

            List<String> itemWarnings = new ArrayList<>();
            CapturedItem item;
            try {
                item = ItemCapture.capture(stack, registryAccess, itemWarnings);
            } catch (RuntimeException exception) {
                warnings.add("Slot " + deluxeSlot + ": failed to capture item (" +
                        exception.getClass().getSimpleName() + ": " + exception.getMessage() + ")");
                continue;
            }
            for (String warning : item.warnings()) {
                warnings.add("Slot " + deluxeSlot + " (" + item.itemId() + "): " + warning);
            }
            capturedSlots.add(CapturedSlot.at(deluxeSlot, item));
        }
        capturedSlots.sort(Comparator.comparingInt(CapturedSlot::slot));

        Title title = captureTitle(screen.getTitle(), registryAccess, warnings);
        String menuType = resolveMenuType(menu);
        String sourceServer = resolveSourceServer(minecraft);

        String version = generatorVersion == null || generatorVersion.isBlank() ? "dev" : generatorVersion;
        return new CapturedMenu(
                version,
                SharedConstants.getCurrentVersion().name(),
                capturedAt,
                sourceServer,
                menuType,
                title.json(),
                title.legacy(),
                title.plain(),
                layout.rows(),
                layout.size(),
                capturedSlots,
                warnings
        );
    }

    private static Title captureTitle(Component title, HolderLookup.Provider registryAccess, List<String> warnings) {
        String plain = title == null ? "" : title.getString();
        String legacy = title == null ? "" : LegacyText.toLegacy(title, Style.EMPTY, false)
                .replace('\r', ' ')
                .replace('\n', ' ')
                .trim();
        if (legacy.isBlank()) {
            legacy = plain;
        }

        JsonElement titleJson = null;
        if (title != null) {
            try {
                var ops = registryAccess != null
                        ? RegistryOps.create(JsonOps.INSTANCE, registryAccess)
                        : JsonOps.INSTANCE;
                DataResult<JsonElement> encoded = ComponentSerialization.CODEC.encodeStart(ops, title);
                titleJson = encoded.resultOrPartial(message -> warnings.add("Title JSON codec: " + message)).orElse(null);
            } catch (RuntimeException exception) {
                warnings.add("Title JSON codec failed (" + exception.getClass().getSimpleName() + "); wrote plain text.");
            }
        }

        if (titleJson == null) {
            JsonObject fallback = new JsonObject();
            fallback.addProperty("text", plain);
            titleJson = fallback;
        }
        return new Title(titleJson, legacy, plain);
    }

    private static String resolveMenuType(AbstractContainerMenu menu) {
        try {
            Identifier id = BuiltInRegistries.MENU.getKey(menu.getType());
            return id == null ? "unknown" : id.toString();
        } catch (RuntimeException exception) {
            return "unknown";
        }
    }

    private static String resolveSourceServer(Minecraft minecraft) {
        ServerData server = minecraft.getCurrentServer();
        if (server != null) {
            if (server.ip != null && !server.ip.isBlank()) {
                return server.ip;
            }
            if (server.name != null && !server.name.isBlank()) {
                return server.name;
            }
            return "multiplayer";
        }
        return minecraft.hasSingleplayerServer() ? "singleplayer" : "unknown";
    }

    private record Title(JsonElement json, String legacy, String plain) {
    }
}
