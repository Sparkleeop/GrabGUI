package io.github.sparkleeop.grabgui.catalogue;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Persists recorded catalogue entries (menus grabbed in-session and held items) to
 * {@code config/grabgui-catalogue.json}. Export files are not stored here; they are re-scanned
 * on demand and merged with these recorded entries.
 */
public final class CatalogueStore {
    private static final Gson GSON = new GsonBuilder()
            .setPrettyPrinting()
            .disableHtmlEscaping()
            .create();

    private CatalogueStore() {
    }

    public static String toJson(List<CatalogueEntry> entries) {
        JsonObject root = new JsonObject();
        root.addProperty("schema", "grabgui.catalogue");
        root.addProperty("schema_version", 1);

        JsonArray array = new JsonArray();
        for (CatalogueEntry entry : entries) {
            array.add(entryToJson(entry));
        }
        root.add("entries", array);
        return GSON.toJson(root) + "\n";
    }

    public static JsonObject entryToJson(CatalogueEntry entry) {
        JsonObject json = new JsonObject();
        json.addProperty("id", entry.id());
        json.addProperty("kind", entry.kind());
        json.addProperty("title_legacy", entry.titleLegacy());
        json.addProperty("title_plain", entry.titlePlain());
        JsonElement titleJson = entry.titleJson();
        json.add("title_json", titleJson == null ? com.google.gson.JsonNull.INSTANCE : titleJson);
        json.addProperty("source_server", entry.sourceServer());
        json.addProperty("menu_type", entry.menuType());
        json.addProperty("captured_at", entry.capturedAt().toString());
        json.addProperty("rows", entry.rows());
        json.addProperty("size", entry.size());
        json.addProperty("generator_version", entry.generatorVersion());
        json.addProperty("origin", entry.origin());
        if (entry.sourceFile() != null) {
            json.addProperty("source_file", entry.sourceFile());
        }

        JsonArray warnings = new JsonArray();
        for (String warning : entry.warnings()) {
            warnings.add(warning);
        }
        json.add("warnings", warnings);

        JsonArray items = new JsonArray();
        for (CatalogueItem item : entry.items()) {
            items.add(itemToJson(item));
        }
        json.add("items", items);
        return json;
    }

    public static JsonObject itemToJson(CatalogueItem item) {
        JsonObject json = new JsonObject();
        json.addProperty("slot", item.slot());
        json.addProperty("item_id", item.itemId());
        json.addProperty("count", item.count());
        json.addProperty("material", item.material());
        if (item.namePlain() != null) {
            json.addProperty("name_plain", item.namePlain());
        }
        if (item.nameLegacy() != null) {
            json.addProperty("name_legacy", item.nameLegacy());
        }
        JsonObject raw = item.rawJson();
        json.add("raw", raw == null ? com.google.gson.JsonNull.INSTANCE : raw);
        return json;
    }

    /**
     * Loads recorded entries. Missing/empty files yield an empty list.
     *
     * @throws IOException on unreadable/invalid content
     */
    public static List<CatalogueEntry> load(Path file) throws IOException {
        if (!Files.exists(file)) {
            return new ArrayList<>();
        }
        String content = Files.readString(file, StandardCharsets.UTF_8);
        if (content.isBlank()) {
            return new ArrayList<>();
        }

        JsonElement element;
        try {
            element = JsonParser.parseString(content);
        } catch (RuntimeException exception) {
            throw new IOException("Invalid JSON in " + file + ": " + exception.getMessage(), exception);
        }
        if (element == null || !element.isJsonObject()) {
            throw new IOException("Catalogue root must be a JSON object: " + file);
        }

        List<CatalogueEntry> entries = new ArrayList<>();
        JsonArray array = element.getAsJsonObject().has("entries") && element.getAsJsonObject().get("entries").isJsonArray()
                ? element.getAsJsonObject().getAsJsonArray("entries")
                : new JsonArray();
        for (JsonElement item : array) {
            if (!item.isJsonObject()) {
                continue;
            }
            try {
                entries.add(entryFromJson(item.getAsJsonObject()));
            } catch (RuntimeException ignored) {
                // Skip malformed entries rather than failing the whole catalogue.
            }
        }
        return entries;
    }

    public static CatalogueEntry entryFromJson(JsonObject json) {
        String id = string(json, "id", "");
        if (id.isBlank()) {
            throw new IllegalArgumentException("Catalogue entry without id");
        }

        List<CatalogueItem> items = new ArrayList<>();
        if (json.has("items") && json.get("items").isJsonArray()) {
            for (JsonElement item : json.getAsJsonArray("items")) {
                if (!item.isJsonObject()) {
                    continue;
                }
                JsonObject itemJson = item.getAsJsonObject();
                int slot = integer(itemJson, "slot", 0);
                JsonObject raw = itemJson.has("raw") && itemJson.get("raw").isJsonObject()
                        ? itemJson.getAsJsonObject("raw")
                        : null;
                items.add(new CatalogueItem(
                        slot,
                        slot / 9,
                        slot % 9,
                        string(itemJson, "item_id", ""),
                        Math.max(1, integer(itemJson, "count", 1)),
                        string(itemJson, "material", ""),
                        nullableString(itemJson, "name_plain"),
                        nullableString(itemJson, "name_legacy"),
                        raw
                ));
            }
        }
        items.sort(java.util.Comparator.comparingInt(CatalogueItem::slot));

        List<String> warnings = new ArrayList<>();
        if (json.has("warnings") && json.get("warnings").isJsonArray()) {
            for (JsonElement warning : json.getAsJsonArray("warnings")) {
                if (warning.isJsonPrimitive() && warning.getAsJsonPrimitive().isString()) {
                    warnings.add(warning.getAsString());
                }
            }
        }

        JsonElement titleJson = json.has("title_json") && !json.get("title_json").isJsonNull()
                ? json.get("title_json").deepCopy()
                : null;

        int rows = integer(json, "rows", 1);
        return new CatalogueEntry(
                id,
                string(json, "kind", CatalogueEntry.KIND_MENU),
                string(json, "title_legacy", ""),
                string(json, "title_plain", ""),
                titleJson,
                string(json, "source_server", "unknown"),
                string(json, "menu_type", "unknown"),
                parseInstant(string(json, "captured_at", "")),
                rows,
                integer(json, "size", rows * 9),
                string(json, "generator_version", "dev"),
                string(json, "origin", CatalogueEntry.ORIGIN_RECORDED),
                nullableString(json, "source_file"),
                warnings,
                items
        );
    }

    public static void save(Path file, List<CatalogueEntry> entries) throws IOException {
        Path parent = file.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(temporary, toJson(entries), StandardCharsets.UTF_8);
        try {
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException exception) {
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static Instant parseInstant(String raw) {
        try {
            return Instant.parse(raw);
        } catch (RuntimeException exception) {
            return Instant.EPOCH;
        }
    }

    private static String string(JsonObject object, String key, String fallback) {
        String value = nullableString(object, key);
        return value == null ? fallback : value;
    }

    private static String nullableString(JsonObject object, String key) {
        if (!object.has(key)) {
            return null;
        }
        JsonElement element = object.get(key);
        if (element == null || element.isJsonNull() || !element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            return null;
        }
        return element.getAsString();
    }

    private static int integer(JsonObject object, String key, int fallback) {
        if (!object.has(key)) {
            return fallback;
        }
        JsonElement element = object.get(key);
        if (element == null || element.isJsonNull() || !element.isJsonPrimitive()) {
            return fallback;
        }
        try {
            return element.getAsInt();
        } catch (RuntimeException exception) {
            return fallback;
        }
    }
}
