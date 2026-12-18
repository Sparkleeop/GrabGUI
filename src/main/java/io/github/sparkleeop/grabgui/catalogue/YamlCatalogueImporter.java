package io.github.sparkleeop.grabgui.catalogue;

import com.google.gson.JsonObject;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Imports DeluxeMenus YAML menu files into catalogue entries. Items are reconstructed with
 * {@link DeluxeMenusItemReconstructor}; entries whose items cannot be restored keep their
 * material/name for display and carry a warning.
 */
public final class YamlCatalogueImporter {
    private YamlCatalogueImporter() {
    }

    public static CatalogueEntry importFile(Path file, HolderLookup.Provider registries) throws IOException {
        Map<String, Object> root = readYaml(file);
        if (root == null) {
            throw new IOException("Empty or invalid YAML menu file: " + file.getFileName());
        }

        String titleLegacy = root.get("menu_title") == null ? "" : String.valueOf(root.get("menu_title"));
        String titlePlain = JsonCatalogueImporter.stripLegacyCodes(titleLegacy).trim();

        int size = intValue(root.get("size"), 54);
        int rows = Math.max(1, Math.min(6, size / 9));
        if (size != rows * 9) {
            rows = Math.max(1, Math.min(6, (size + 8) / 9));
        }
        size = rows * 9;

        List<String> warnings = new ArrayList<>();
        if (registries == null) {
            warnings.add("Join a world to fully restore DeluxeMenus YAML items (registry access is unavailable right now).");
        }

        List<CatalogueItem> items = new ArrayList<>();
        Object itemsValue = root.get("items");
        if (itemsValue instanceof Map<?, ?> itemsMap) {
            for (Map.Entry<?, ?> entry : itemsMap.entrySet()) {
                if (!(entry.getValue() instanceof Map<?, ?>)) {
                    continue;
                }
                @SuppressWarnings("unchecked")
                Map<String, Object> itemYaml = (Map<String, Object>) entry.getValue();

                int slot = intValue(itemYaml.get("slot"), 0);
                if (slot < 0 || slot >= size) {
                    warnings.add("Item '" + entry.getKey() + "' has out-of-range slot " + slot + "; skipped.");
                    continue;
                }

                String material = itemYaml.get("material") == null ? "" : String.valueOf(itemYaml.get("material"));
                int count = Math.max(1, intValue(itemYaml.get("amount"), 1));
                String displayName = itemYaml.get("display_name") == null ? null : String.valueOf(itemYaml.get("display_name"));
                String namePlain = displayName == null ? null : JsonCatalogueImporter.stripLegacyCodes(displayName).trim();

                List<String> itemWarnings = new ArrayList<>();
                JsonObject raw = DeluxeMenusItemReconstructor.reconstructRawJson(itemYaml, registries, itemWarnings);
                String itemId = "";
                if (raw != null && raw.has("id")) {
                    itemId = raw.get("id").getAsString();
                } else if (!material.isBlank() && isPlainMaterial(material)) {
                    Identifier id = Identifier.tryParse(material.toLowerCase(java.util.Locale.ROOT));
                    if (id != null && BuiltInRegistries.ITEM.getValue(id) != null) {
                        itemId = id.toString();
                    }
                }
                for (String warning : itemWarnings) {
                    warnings.add("Slot " + slot + " (" + (itemId.isBlank() ? material : itemId) + "): " + warning);
                }

                items.add(new CatalogueItem(
                        slot, slot / 9, slot % 9,
                        itemId, count, material,
                        namePlain, displayName, raw
                ));
            }
        }
        items.sort(Comparator.comparingInt(CatalogueItem::slot));

        Instant modified;
        try {
            modified = Files.getLastModifiedTime(file).toInstant();
        } catch (IOException ignored) {
            modified = Instant.EPOCH;
        }

        return new CatalogueEntry(
                "file:" + file.toAbsolutePath().normalize(),
                CatalogueEntry.KIND_MENU,
                titleLegacy,
                titlePlain,
                null,
                "unknown",
                "unknown",
                modified,
                rows,
                size,
                "dev",
                CatalogueEntry.ORIGIN_YAML_FILE,
                file.toAbsolutePath().normalize().toString(),
                warnings,
                items
        );
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> readYaml(Path file) throws IOException {
        try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            Object loaded = new Yaml().load(reader);
            if (loaded instanceof Map<?, ?> map) {
                return (Map<String, Object>) map;
            }
            return null;
        } catch (RuntimeException exception) {
            throw new IOException("Invalid YAML in " + file.getFileName() + ": " + exception.getMessage(), exception);
        }
    }

    private static boolean isPlainMaterial(String material) {
        return material != null && material.matches("[A-Za-z0-9_]+(:[A-Za-z0-9_./-]+)?");
    }

    private static int intValue(Object value, int fallback) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        if (value instanceof String text) {
            try {
                return Integer.parseInt(text.trim());
            } catch (NumberFormatException ignored) {
                return fallback;
            }
        }
        return fallback;
    }

}
