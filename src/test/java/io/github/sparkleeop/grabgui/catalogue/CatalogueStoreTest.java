package io.github.sparkleeop.grabgui.catalogue;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CatalogueStoreTest {
    @TempDir
    Path tempDir;

    private static CatalogueEntry sampleEntry() {
        return new CatalogueEntry(
                "test-id-1",
                CatalogueEntry.KIND_MENU,
                "&6Server Shop",
                "Server Shop",
                JsonParser.parseString("{\"text\":\"Server Shop\",\"color\":\"gold\"}"),
                "play.example.com",
                "minecraft:generic_9x3",
                Instant.parse("2026-12-18T14:30:00Z"),
                3, 27,
                "0.2.0",
                CatalogueEntry.ORIGIN_RECORDED,
                "/tmp/grabgui-exports/shop.yml",
                List.of("A note"),
                List.of(
                        CatalogueItem.at(0, "minecraft:stone", 1, "STONE", "Stone", null,
                                JsonParser.parseString("{\"id\":\"minecraft:stone\",\"count\":1}").getAsJsonObject()),
                        CatalogueItem.at(4, "minecraft:diamond_sword", 2, "DIAMOND_SWORD", "Excalibur", "&r&6&lExcalibur",
                                JsonParser.parseString("{\"id\":\"minecraft:diamond_sword\",\"count\":2}").getAsJsonObject())
                )
        );
    }

    @Test
    void storeRoundTripsEntries() throws IOException {
        Path file = this.tempDir.resolve("config").resolve("grabgui-catalogue.json");
        CatalogueEntry entry = sampleEntry();
        CatalogueStore.save(file, List.of(entry));

        List<CatalogueEntry> loaded = CatalogueStore.load(file);
        assertEquals(1, loaded.size());
        CatalogueEntry restored = loaded.get(0);
        assertEquals(entry.id(), restored.id());
        assertEquals(entry.kind(), restored.kind());
        assertEquals(entry.titleLegacy(), restored.titleLegacy());
        assertEquals(entry.titlePlain(), restored.titlePlain());
        assertEquals(entry.sourceServer(), restored.sourceServer());
        assertEquals(entry.menuType(), restored.menuType());
        assertEquals(entry.capturedAt(), restored.capturedAt());
        assertEquals(entry.rows(), restored.rows());
        assertEquals(entry.size(), restored.size());
        assertEquals(entry.origin(), restored.origin());
        assertEquals(entry.sourceFile(), restored.sourceFile());
        assertEquals(entry.warnings(), restored.warnings());
        assertEquals(2, restored.items().size());
        assertEquals(entry.items().get(1).rawJson(), restored.items().get(1).rawJson());
        assertEquals("&r&6&lExcalibur", restored.items().get(1).nameLegacy());
        assertFalse(Files.exists(file.resolveSibling("grabgui-catalogue.json.tmp")));
    }

    @Test
    void missingOrEmptyFileLoadsAsEmpty() throws IOException {
        assertTrue(CatalogueStore.load(this.tempDir.resolve("missing.json")).isEmpty());
        Path empty = this.tempDir.resolve("empty.json");
        Files.writeString(empty, "  \n", StandardCharsets.UTF_8);
        assertTrue(CatalogueStore.load(empty).isEmpty());
    }

    @Test
    void malformedEntriesAreSkippedButValidOnesSurvive() throws IOException {
        Path file = this.tempDir.resolve("grabgui-catalogue.json");
        Files.writeString(file, """
                {
                  "schema": "grabgui.catalogue",
                  "schema_version": 1,
                  "entries": [
                    {"kind": "MENU"},
                    {
                      "id": "good",
                      "kind": "HELD_ITEM",
                      "title_plain": "Held",
                      "source_server": "play.example.com",
                      "menu_type": "grabgui:held_item",
                      "captured_at": "2026-12-18T10:00:00Z",
                      "rows": 1,
                      "size": 9,
                      "items": [{"slot": 0, "item_id": "minecraft:stone", "count": 3, "material": "STONE", "raw": {"id":"minecraft:stone","count":3}}]
                    }
                  ]
                }
                """, StandardCharsets.UTF_8);

        List<CatalogueEntry> loaded = CatalogueStore.load(file);
        assertEquals(1, loaded.size());
        assertEquals("good", loaded.get(0).id());
        assertTrue(loaded.get(0).isHeldItem());
        assertEquals(3, loaded.get(0).items().get(0).count());
    }

    @Test
    void entryNormalizesInvalidRowsAndSize() {
        CatalogueEntry entry = new CatalogueEntry(
                "id", "MENU", "", "", null, "s", "m", Instant.EPOCH,
                99, 12345, "dev", "RECORDED", null, null, null);
        assertEquals(1, entry.rows());
        assertEquals(9, entry.size());
        assertTrue(entry.warnings().isEmpty());
        assertTrue(entry.items().isEmpty());
        assertNull(entry.titleJson());
    }
}
