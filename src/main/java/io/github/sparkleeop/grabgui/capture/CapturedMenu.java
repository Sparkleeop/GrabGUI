package io.github.sparkleeop.grabgui.capture;

import com.google.gson.JsonElement;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * A complete, read-only snapshot of a captured GUI.
 *
 * @param generatorVersion GrabGUI version recorded in exports
 * @param minecraftVersion Minecraft version recorded in exports
 * @param capturedAt       capture time (UTC)
 * @param sourceServer     server address, {@code singleplayer}, or {@code unknown}
 * @param menuType         menu type id, for example {@code minecraft:generic_9x3}
 * @param titleJson        screen title as a Minecraft component JSON element
 * @param titleLegacy      screen title converted to {@code &} formatting codes
 * @param titlePlain       screen title without formatting
 * @param rows             number of 9-slot rows (1..6)
 * @param size             {@code rows * 9}
 * @param items            occupied slots, sorted by {@code slot}
 * @param warnings         non-fatal notes about the capture/translation
 */
public record CapturedMenu(
        String generatorVersion,
        String minecraftVersion,
        Instant capturedAt,
        String sourceServer,
        String menuType,
        JsonElement titleJson,
        String titleLegacy,
        String titlePlain,
        int rows,
        int size,
        List<CapturedSlot> items,
        List<String> warnings
) {
    public CapturedMenu {
        Objects.requireNonNull(generatorVersion, "generatorVersion");
        Objects.requireNonNull(minecraftVersion, "minecraftVersion");
        Objects.requireNonNull(capturedAt, "capturedAt");
        Objects.requireNonNull(sourceServer, "sourceServer");
        Objects.requireNonNull(menuType, "menuType");
        Objects.requireNonNull(titleJson, "titleJson");
        Objects.requireNonNull(titleLegacy, "titleLegacy");
        Objects.requireNonNull(titlePlain, "titlePlain");
        Objects.requireNonNull(items, "items");
        Objects.requireNonNull(warnings, "warnings");
        if (rows < 1 || rows > SlotLayout.MAX_ROWS) {
            throw new IllegalArgumentException("rows must be between 1 and " + SlotLayout.MAX_ROWS);
        }
        if (size != rows * SlotLayout.COLUMNS) {
            throw new IllegalArgumentException("size must equal rows * 9");
        }
        titleJson = titleJson.deepCopy();
        items = List.copyOf(items);
        warnings = List.copyOf(warnings);
    }

    @Override
    public JsonElement titleJson() {
        return this.titleJson.deepCopy();
    }

    public int emptySlots() {
        return Math.max(0, this.size - this.items.size());
    }
}
