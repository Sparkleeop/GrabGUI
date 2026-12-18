package io.github.sparkleeop.grabgui.catalogue;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.HolderLookup;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Imports GrabGUI JSON menu exports (schema {@code grabgui.menu}) into catalogue entries.
 * Items keep their lossless Minecraft item JSON.
 */
public final class JsonCatalogueImporter {
    private static final Pattern LEGACY_CODES = Pattern.compile(
            "(?:[&§]#[0-9a-fA-F]{6}|[&§]x(?:[&§][0-9a-fA-F]){6}|[&§][0-9a-fk-orxA-FK-ORX])");

    private JsonCatalogueImporter() {
    }

    public static boolean isGrabGuiJson(Path file) {
        try {
            JsonObject root = readRoot(file);
            return root != null
                    && "grabgui.menu".equals(string(root, "schema", ""))
                    && root.has("menu") && root.get("menu").isJsonObject();
        } catch (RuntimeException | IOException exception) {
            return false;
        }
    }

    public static CatalogueEntry importFile(Path file, HolderLookup.Provider registries) throws IOException {
        JsonObject root = readRoot(file);
        if (root == null || !"grabgui.menu".equals(string(root, "schema", ""))) {
            throw new IOException("Not a GrabGUI menu JSON file: " + file.getFileName());
        }
        JsonObject menu = root.has("menu") && root.get("menu").isJsonObject() ? root.getAsJsonObject("menu") : new JsonObject();
        JsonObject source = root.has("source") && root.get("source").isJsonObject() ? root.getAsJsonObject("source") : new JsonObject();

        String titlePlain = string(menu, "title_plain", "");
        JsonElement titleJson = menu.has("title") ? menu.get("title").deepCopy() : null;
        if (titlePlain.isBlank() && titleJson != null) {
            titlePlain = plainText(titleJson);
        }

        int declaredRows = integer(menu, "rows", 1);
        int size = integer(menu, "size", declaredRows * 9);
        int rows = Math.max(1, Math.min(6, declaredRows));
        if (size != rows * 9) {
            size = rows * 9;
        }

        List<CatalogueItem> items = new ArrayList<>();
        if (menu.has("items") && menu.get("items").isJsonArray()) {
            for (JsonElement element : menu.getAsJsonArray("items")) {
                if (!element.isJsonObject()) {
                    continue;
                }
                JsonObject slotJson = element.getAsJsonObject();
                int slot = integer(slotJson, "slot", -1);
                if (slot < 0 || slot > 53) {
                    continue;
                }
                JsonObject raw = slotJson.has("item") && slotJson.get("item").isJsonObject()
                        ? slotJson.getAsJsonObject("item")
                        : null;
                String itemId = raw != null ? string(raw, "id", "") : "";
                int count = raw != null ? integer(raw, "count", 1) : 1;
                String namePlain = raw != null ? plainItemName(raw, "") : "";
                items.add(new CatalogueItem(
                        slot, slot / 9, slot % 9,
                        itemId, Math.max(1, count),
                        materialFromId(itemId),
                        namePlain.isBlank() ? null : namePlain,
                        null,
                        raw
                ));
            }
        }
        items.sort(Comparator.comparingInt(CatalogueItem::slot));

        List<String> warnings = new ArrayList<>();
        if (root.has("warnings") && root.get("warnings").isJsonArray()) {
            for (JsonElement warning : root.getAsJsonArray("warnings")) {
                if (warning.isJsonPrimitive() && warning.getAsJsonPrimitive().isString()) {
                    warnings.add(warning.getAsString());
                }
            }
        }

        String capturedAt = string(root, "captured_at", "");
        Instant instant;
        try {
            instant = Instant.parse(capturedAt);
        } catch (RuntimeException exception) {
            try {
                instant = Files.getLastModifiedTime(file).toInstant();
            } catch (IOException ignored) {
                instant = Instant.EPOCH;
            }
        }

        JsonObject generator = root.has("generator") && root.get("generator").isJsonObject()
                ? root.getAsJsonObject("generator") : new JsonObject();

        return new CatalogueEntry(
                "file:" + file.toAbsolutePath().normalize(),
                CatalogueEntry.KIND_MENU,
                string(menu, "title_legacy", ""),
                titlePlain,
                titleJson,
                string(source, "server", "unknown"),
                string(source, "menu_type", "unknown"),
                instant,
                rows,
                size,
                string(generator, "version", "dev"),
                CatalogueEntry.ORIGIN_JSON_FILE,
                file.toAbsolutePath().normalize().toString(),
                warnings,
                items
        );
    }

    private static JsonObject readRoot(Path file) throws IOException {
        String content = Files.readString(file, StandardCharsets.UTF_8);
        JsonElement element = JsonParser.parseString(content);
        return element != null && element.isJsonObject() ? element.getAsJsonObject() : null;
    }

    private static String materialFromId(String itemId) {
        if (itemId == null || itemId.isBlank()) {
            return "";
        }
        String path = itemId.contains(":") ? itemId.substring(itemId.indexOf(':') + 1) : itemId;
        return path.toUpperCase(Locale.ROOT);
    }

    /**
     * Extracts plain text from a component JSON value (string, {text}, {translate} fallback, extra arrays).
     */
    public static String plainText(JsonElement element) {
        if (element == null || element.isJsonNull()) {
            return "";
        }
        if (element.isJsonPrimitive()) {
            return element.getAsString();
        }
        if (element.isJsonArray()) {
            StringBuilder builder = new StringBuilder();
            for (JsonElement child : element.getAsJsonArray()) {
                builder.append(plainText(child));
            }
            return builder.toString();
        }
        if (element.isJsonObject()) {
            JsonObject object = element.getAsJsonObject();
            StringBuilder builder = new StringBuilder();
            if (object.has("text") && object.get("text").isJsonPrimitive()) {
                builder.append(object.get("text").getAsString());
            }
            if (object.has("extra") && object.get("extra").isJsonArray()) {
                for (JsonElement child : object.getAsJsonArray("extra")) {
                    builder.append(plainText(child));
                }
            }
            if (builder.isEmpty() && object.has("translate") && object.get("translate").isJsonPrimitive()) {
                // Translation keys cannot be resolved without a language; keep the key readable.
                builder.append(object.get("translate").getAsString());
                if (object.has("with") && object.get("with").isJsonArray()) {
                    for (JsonElement child : object.getAsJsonArray("with")) {
                        String arg = plainText(child);
                        if (!arg.isBlank()) {
                            builder.append(' ').append(arg);
                        }
                    }
                }
            }
            return builder.toString();
        }
        return "";
    }

    public static String plainItemName(JsonObject rawItem, String fallback) {
        if (rawItem != null && rawItem.has("components") && rawItem.get("components").isJsonObject()) {
            JsonObject components = rawItem.getAsJsonObject("components");
            for (String key : new String[]{"minecraft:custom_name", "custom_name", "minecraft:item_name", "item_name"}) {
                if (components.has(key)) {
                    String plain = plainText(components.get(key));
                    if (!plain.isBlank()) {
                        return plain;
                    }
                }
            }
        }
        return fallback;
    }

    public static String stripLegacyCodes(String legacy) {
        if (legacy == null) {
            return "";
        }
        return LEGACY_CODES.matcher(legacy).replaceAll("");
    }

    private static String string(JsonObject object, String key, String fallback) {
        if (object == null || !object.has(key)) {
            return fallback;
        }
        JsonElement element = object.get(key);
        return element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isString()
                ? element.getAsString() : fallback;
    }

    private static int integer(JsonObject object, String key, int fallback) {
        if (object == null || !object.has(key)) {
            return fallback;
        }
        JsonElement element = object.get(key);
        if (element == null || !element.isJsonPrimitive()) {
            return fallback;
        }
        try {
            return element.getAsInt();
        } catch (RuntimeException exception) {
            return fallback;
        }
    }

}
