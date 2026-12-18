package io.github.sparkleeop.grabgui.catalogue;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * One menu (or single held item) stored in the saved-menus catalogue.
 *
 * @param id               stable catalogue id
 * @param kind             {@code MENU} or {@code HELD_ITEM}
 * @param titleLegacy      title in legacy {@code &} codes, may be empty
 * @param titlePlain       title without formatting
 * @param titleJson        title as a Minecraft component JSON element, may be null
 * @param sourceServer     server address / {@code singleplayer} / {@code unknown}
 * @param menuType         menu type id, or {@code minecraft:held_item} for held items
 * @param capturedAt       capture time (UTC)
 * @param rows             number of 9-slot rows (1..6)
 * @param size             {@code rows * 9}
 * @param generatorVersion GrabGUI version that recorded the entry
 * @param origin           how the entry was created ({@code RECORDED}, {@code JSON_FILE}, {@code YAML_FILE})
 * @param sourceFile       absolute path of the export file this entry came from, or null for held items
 * @param warnings         non-fatal notes
 * @param items            occupied slots, sorted by slot
 */
public record CatalogueEntry(
        String id,
        String kind,
        String titleLegacy,
        String titlePlain,
        JsonElement titleJson,
        String sourceServer,
        String menuType,
        Instant capturedAt,
        int rows,
        int size,
        String generatorVersion,
        String origin,
        String sourceFile,
        List<String> warnings,
        List<CatalogueItem> items
) {
    public static final String KIND_MENU = "MENU";
    public static final String KIND_HELD_ITEM = "HELD_ITEM";
    public static final String ORIGIN_RECORDED = "RECORDED";
    public static final String ORIGIN_JSON_FILE = "JSON_FILE";
    public static final String ORIGIN_YAML_FILE = "YAML_FILE";
    public static final String HELD_ITEM_MENU_TYPE = "grabgui:held_item";

    public CatalogueEntry {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(capturedAt, "capturedAt");
        titleLegacy = titleLegacy == null ? "" : titleLegacy;
        titlePlain = titlePlain == null ? "" : titlePlain;
        sourceServer = sourceServer == null || sourceServer.isBlank() ? "unknown" : sourceServer;
        menuType = menuType == null || menuType.isBlank() ? "unknown" : menuType;
        generatorVersion = generatorVersion == null || generatorVersion.isBlank() ? "dev" : generatorVersion;
        origin = origin == null || origin.isBlank() ? ORIGIN_RECORDED : origin;
        if (rows < 1 || rows > 6) {
            rows = 1;
        }
        if (size != rows * 9) {
            size = rows * 9;
        }
        warnings = warnings == null ? List.of() : List.copyOf(warnings);
        items = items == null ? List.of() : List.copyOf(items);
    }

    @Override
    public JsonElement titleJson() {
        return this.titleJson == null ? null : this.titleJson.deepCopy();
    }

    public boolean isHeldItem() {
        return KIND_HELD_ITEM.equals(this.kind);
    }

    public String displayTitle() {
        if (this.titlePlain != null && !this.titlePlain.isBlank()) {
            return this.titlePlain;
        }
        if (this.isHeldItem() && !this.items.isEmpty()) {
            CatalogueItem first = this.items.get(0);
            if (first.namePlain() != null && !first.namePlain().isBlank()) {
                return first.namePlain();
            }
            return first.itemId();
        }
        return "Untitled Menu";
    }
}
