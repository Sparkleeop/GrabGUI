package io.github.sparkleeop.grabgui.export;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.sparkleeop.grabgui.capture.CapturedItem;
import io.github.sparkleeop.grabgui.capture.CapturedMenu;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JsonExporterTest {
    @Test
    void menuJsonContainsMetadataLosslessItemsAndWarnings() {
        CapturedMenu menu = ExportFixtures.menu();
        String jsonText = JsonExporter.exportMenu(menu);

        assertTrue(jsonText.endsWith("\n"));
        assertTrue(jsonText.contains("\n  \"schema\": \"grabgui.menu\""));
        assertFalse(jsonText.contains("\\u0026"));

        JsonObject root = JsonParser.parseString(jsonText).getAsJsonObject();
        assertEquals("grabgui.menu", root.get("schema").getAsString());
        assertEquals(1, root.get("schema_version").getAsInt());
        assertEquals("GrabGUI", root.getAsJsonObject("generator").get("name").getAsString());
        assertEquals("0.1.0", root.getAsJsonObject("generator").get("version").getAsString());
        assertEquals("2026-12-18T14:30:00Z", root.get("captured_at").getAsString());
        assertEquals("26.3", root.get("minecraft_version").getAsString());

        JsonObject source = root.getAsJsonObject("source");
        assertEquals("play.example.com", source.get("server").getAsString());
        assertEquals("minecraft:generic_9x3", source.get("menu_type").getAsString());

        JsonObject menuJson = root.getAsJsonObject("menu");
        assertEquals("Server Shop", menuJson.getAsJsonObject("title").get("text").getAsString());
        assertEquals("gold", menuJson.getAsJsonObject("title").get("color").getAsString());
        assertEquals("&6Server Shop", menuJson.get("title_legacy").getAsString());
        assertEquals("Server Shop", menuJson.get("title_plain").getAsString());
        assertEquals(3, menuJson.get("rows").getAsInt());
        assertEquals(27, menuJson.get("size").getAsInt());
        assertEquals(2, menuJson.get("occupied_slots").getAsInt());
        assertEquals(25, menuJson.get("empty_slots").getAsInt());

        JsonArray items = menuJson.getAsJsonArray("items");
        assertEquals(2, items.size());
        JsonObject first = items.get(0).getAsJsonObject();
        assertEquals(0, first.get("slot").getAsInt());
        assertEquals(0, first.get("row").getAsInt());
        assertEquals(0, first.get("column").getAsInt());
        assertEquals(ExportFixtures.head().rawJson(), first.getAsJsonObject("item"));

        JsonObject second = items.get(1).getAsJsonObject();
        assertEquals(4, second.get("slot").getAsInt());
        assertEquals(0, second.get("row").getAsInt());
        assertEquals(4, second.get("column").getAsInt());
        JsonObject sword = second.getAsJsonObject("item");
        assertEquals(ExportFixtures.sword().rawJson(), sword);
        assertEquals(2, sword.get("count").getAsInt());
        assertEquals("minecraft:sharpness", sword.getAsJsonObject("components")
                .getAsJsonObject("enchantments").entrySet().iterator().next().getKey());

        JsonArray warnings = root.getAsJsonArray("warnings");
        assertEquals(1, warnings.size());
        assertEquals(menu.warnings().get(0), warnings.get(0).getAsString());
    }

    @Test
    void menuJsonAlwaysHasWarningsArrayEvenWhenEmpty() {
        CapturedMenu menu = ExportFixtures.menu(List.of());
        JsonObject root = JsonParser.parseString(JsonExporter.exportMenu(menu)).getAsJsonObject();
        assertTrue(root.has("warnings"));
        assertTrue(root.getAsJsonArray("warnings").isEmpty());
    }

    @Test
    void itemJsonIsTheRawItemStackObject() {
        CapturedItem item = ExportFixtures.sword();
        String jsonText = JsonExporter.exportItem(item);

        assertTrue(jsonText.endsWith("\n"));
        JsonObject parsed = JsonParser.parseString(jsonText).getAsJsonObject();
        assertEquals(item.rawJson(), parsed);
        assertEquals("minecraft:diamond_sword", parsed.get("id").getAsString());
        assertEquals(2, parsed.get("count").getAsInt());
        assertTrue(parsed.getAsJsonObject("components").has("unbreakable"));
        assertEquals(1, parsed.getAsJsonObject("components").getAsJsonArray("lore").size());
    }

    @Test
    void htmlSensitiveCharactersAreNotEscaped() {
        CapturedMenu menu = new CapturedMenu(
                "0.1.0", "26.3", ExportFixtures.CAPTURED_AT, "server", "minecraft:generic_9x1",
                JsonParser.parseString("{\"text\":\"Shop & <More>\"}"),
                "&6Shop & <More>", "Shop & <More>", 1, 9, List.of(), List.of());
        String jsonText = JsonExporter.exportMenu(menu);
        assertTrue(jsonText.contains("\"title_plain\": \"Shop & <More>\""));
        assertTrue(jsonText.contains("\"title_legacy\": \"&6Shop & <More>\""));
        assertFalse(jsonText.contains("\\u003c"));
        assertFalse(jsonText.contains("\\u0026"));
    }
}
