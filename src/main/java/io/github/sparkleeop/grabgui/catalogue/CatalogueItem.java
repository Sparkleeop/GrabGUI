package io.github.sparkleeop.grabgui.catalogue;

import com.google.gson.JsonObject;

import java.util.Objects;

/**
 * One item inside a {@link CatalogueEntry}.
 *
 * @param slot       menu slot (0..53), or 0 for held-item entries
 * @param row        {@code slot / 9}
 * @param column     {@code slot % 9}
 * @param itemId     registry id when known (may be empty for YAML-only reconstructions)
 * @param count      stack size
 * @param material   DeluxeMenus material value (for display / fallback)
 * @param namePlain  plain-text item name when known, may be null
 * @param nameLegacy item name in legacy {@code &} codes when known, may be null
 * @param rawJson    item encoded with Minecraft's item-stack JSON codec, or null when it cannot be restored exactly
 */
public record CatalogueItem(
        int slot,
        int row,
        int column,
        String itemId,
        int count,
        String material,
        String namePlain,
        String nameLegacy,
        JsonObject rawJson
) {
    public CatalogueItem {
        if (slot < 0 || slot > 53) {
            throw new IllegalArgumentException("slot must be between 0 and 53");
        }
        itemId = itemId == null ? "" : itemId;
        material = material == null || material.isBlank() ? itemId : material;
        if (count < 1) {
            count = 1;
        }
        if (rawJson != null) {
            rawJson = rawJson.deepCopy();
        }
    }

    @Override
    public JsonObject rawJson() {
        return this.rawJson == null ? null : this.rawJson.deepCopy();
    }

    public static CatalogueItem at(int slot, String itemId, int count, String material,
                                   String namePlain, String nameLegacy, JsonObject rawJson) {
        Objects.requireNonNull(itemId, "itemId");
        return new CatalogueItem(slot, slot / 9, slot % 9, itemId, count, material, namePlain, nameLegacy, rawJson);
    }

    public boolean canRestore() {
        return this.rawJson != null;
    }

    public String displayName() {
        if (this.namePlain != null && !this.namePlain.isBlank()) {
            return this.namePlain;
        }
        if (this.itemId != null && !this.itemId.isBlank()) {
            return this.itemId;
        }
        return this.material == null ? "Unknown item" : this.material;
    }
}
