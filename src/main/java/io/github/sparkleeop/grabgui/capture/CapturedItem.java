package io.github.sparkleeop.grabgui.capture;

import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * One captured item, independent of live Minecraft objects so it can be exported and tested
 * without touching the client state again.
 *
 * @param itemId        registry id, for example {@code minecraft:diamond_sword}
 * @param count         stack size
 * @param rawJson       the item encoded with Minecraft's item-stack JSON codec
 * @param material      DeluxeMenus {@code material} value (Bukkit material or head prefix)
 * @param keyBase       safe base for generated DeluxeMenus item keys
 * @param deluxeOptions ordered DeluxeMenus item options, excluding {@code material} and {@code slot}
 * @param warnings      non-fatal notes discovered while translating this item
 */
public record CapturedItem(
        String itemId,
        int count,
        JsonObject rawJson,
        String material,
        String keyBase,
        Map<String, Object> deluxeOptions,
        List<String> warnings
) {
    public CapturedItem {
        Objects.requireNonNull(itemId, "itemId");
        Objects.requireNonNull(rawJson, "rawJson");
        Objects.requireNonNull(material, "material");
        Objects.requireNonNull(keyBase, "keyBase");
        Objects.requireNonNull(deluxeOptions, "deluxeOptions");
        Objects.requireNonNull(warnings, "warnings");
        rawJson = rawJson.deepCopy();
        deluxeOptions = Collections.unmodifiableMap(new LinkedHashMap<>(deluxeOptions));
        warnings = List.copyOf(warnings);
    }

    @Override
    public JsonObject rawJson() {
        return this.rawJson.deepCopy();
    }

    /**
     * Convenience factory for tests and simple callers.
     */
    public static CapturedItem of(String itemId, int count, JsonObject rawJson, String material, String keyBase,
                                  Map<String, Object> deluxeOptions) {
        return new CapturedItem(itemId, count, rawJson, material, keyBase, deluxeOptions, new ArrayList<>());
    }
}
