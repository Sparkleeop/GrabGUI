package io.github.sparkleeop.grabgui.export;

import io.github.sparkleeop.grabgui.capture.CapturedItem;
import io.github.sparkleeop.grabgui.capture.CapturedMenu;
import io.github.sparkleeop.grabgui.config.GrabGuiConfig;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DeluxeMenusExporterTest {
    private static GrabGuiConfig config(boolean registerCommand) {
        GrabGuiConfig config = new GrabGuiConfig();
        config.setMenuName("My Shop!");
        config.setOpenCommand("/shop");
        config.setRegisterCommand(registerCommand);
        config.normalize();
        return config;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> parse(String yaml) {
        Object parsed = new Yaml().load(yaml);
        return assertInstanceOf(Map.class, parsed);
    }

    @Test
    void menuExportIsValidDeluxeMenusYamlWithAllSupportedOptions() {
        CapturedMenu menu = ExportFixtures.menu();
        String fileName = "my_shop-20261218-143000.yml";
        String yaml = DeluxeMenusExporter.exportMenu(menu, config(true), fileName);

        assertTrue(yaml.startsWith("# GrabGUI 0.1.0 - DeluxeMenus menu export\n"));
        assertTrue(yaml.contains("# Captured: 2026-12-18T14:30:00Z | Source: play.example.com | Menu type: minecraft:generic_9x3\n"));
        assertTrue(yaml.contains("#   1. Save this file as plugins/DeluxeMenus/gui_menus/my_shop-20261218-143000.yml\n"));
        assertTrue(yaml.contains("#        gui_menus:\n#          my_shop:\n#            file: my_shop-20261218-143000.yml\n"));
        assertTrue(yaml.contains("#   3. Run /dm reload, then open it with /shop or /dm open my_shop\n"));
        assertTrue(yaml.contains("# Notes / warnings:\n#   - Slot 4 (minecraft:diamond_sword):"));
        assertFalse(yaml.contains("\t"));

        Map<String, Object> root = parse(yaml);
        assertEquals(List.of("menu_title", "open_command", "register_command", "size", "items"),
                new ArrayList<>(root.keySet()));
        assertEquals("&6Server Shop", root.get("menu_title"));
        assertEquals("shop", root.get("open_command"));
        assertEquals(Boolean.TRUE, root.get("register_command"));
        assertEquals(27, root.get("size"));

        Map<String, Object> items = assertInstanceOf(Map.class, root.get("items"));
        assertEquals(List.of("slot_0_player_head", "slot_4_diamond_sword"), new ArrayList<>(items.keySet()));

        Map<String, Object> head = assertInstanceOf(Map.class, items.get("slot_0_player_head"));
        assertEquals("basehead-abc==", head.get("material"));
        assertEquals(0, head.get("slot"));
        assertEquals("&r&bProfile", head.get("display_name"));
        assertEquals(3, head.size());

        Map<String, Object> sword = assertInstanceOf(Map.class, items.get("slot_4_diamond_sword"));
        assertEquals("DIAMOND_SWORD", sword.get("material"));
        assertEquals(4, sword.get("slot"));
        assertEquals(2, sword.get("amount"));
        assertEquals("&r&#FFAA00&lExcalibur", sword.get("display_name"));
        assertEquals(List.of("&r&7Line one", "&r&cLine's two"), sword.get("lore"));
        assertEquals(15, sword.get("damage"));
        assertEquals("minecraft:item/excalibur", sword.get("item_model"));
        assertEquals("minecraft:custom_tooltip", sword.get("tooltip_style"));
        assertEquals("true", sword.get("hide_tooltip"));
        assertEquals("false", sword.get("enchantment_glint_override"));
        assertEquals("EPIC", sword.get("rarity"));
        assertEquals(Boolean.TRUE, sword.get("unbreakable"));
        assertEquals(List.of("SHARPNESS;5", "UNBREAKING;3"), sword.get("enchantments"));
        assertEquals(List.of("HIDE_ENCHANTS", "HIDE_ATTRIBUTES"), sword.get("item_flags"));
        assertEquals("minecraft:gold", sword.get("trim_material"));
        assertEquals("minecraft:silence", sword.get("trim_pattern"));
        assertEquals("255, 0, 0", sword.get("rgb"));
        assertEquals("RED", sword.get("base_color"));
        assertEquals(List.of("WHITE;minecraft:stripe_top"), sword.get("banner_meta"));
        assertEquals(List.of("SPEED;200;1", "minecraft:regeneration;100;0"), sword.get("potion_effects"));

        Map<String, Object> component = assertInstanceOf(Map.class, sword.get("model_data_component"));
        assertEquals(List.of("blade"), component.get("strings"));
        assertEquals(List.of("1.5", "2.0"), component.get("floats"));
        assertEquals(List.of("true"), component.get("flags"));
        assertEquals(List.of("255, 170, 0"), component.get("colors"));

        // Options that DeluxeMenus parses via getStringList must stay strings after YAML parsing.
        for (Object element : (List<?>) sword.get("enchantments")) {
            assertInstanceOf(String.class, element);
        }
        for (Object element : (List<?>) component.get("flags")) {
            assertInstanceOf(String.class, element);
        }
        assertInstanceOf(String.class, sword.get("hide_tooltip"));
        assertInstanceOf(String.class, sword.get("enchantment_glint_override"));
    }

    @Test
    void rawYamlUsesReadableQuotesForFormattingHeavyStrings() {
        String yaml = DeluxeMenusExporter.exportMenu(ExportFixtures.menu(List.of()), config(true), "file.yml");
        assertTrue(yaml.contains("    material: DIAMOND_SWORD\n"));
        assertTrue(yaml.contains("    display_name: '&r&#FFAA00&lExcalibur'\n"));
        assertTrue(yaml.contains("    lore:\n      - '&r&7Line one'\n      - '&r&cLine''s two'\n"));
        assertTrue(yaml.contains("    hide_tooltip: 'true'\n"));
        assertTrue(yaml.contains("    unbreakable: true\n"));
        assertTrue(yaml.contains("      colors:\n        - '255, 170, 0'\n"));
        assertFalse(yaml.contains("Notes / warnings"));
    }

    @Test
    void registerCommandFalseOmitsOptionAndUsesDmOpenInstruction() {
        String yaml = DeluxeMenusExporter.exportMenu(ExportFixtures.menu(List.of()), config(false), "file.yml");
        assertTrue(yaml.contains("#   3. Run /dm reload, then open it with /dm open my_shop\n"));
        assertFalse(yaml.contains("/shop or"));

        Map<String, Object> root = parse(yaml);
        assertFalse(root.containsKey("register_command"));
        assertEquals("shop", root.get("open_command"));
    }

    @Test
    void blankTitlesFallBackAndEmptyMenusStillExport() {
        CapturedMenu blank = new CapturedMenu(
                "0.1.0", "26.3", ExportFixtures.CAPTURED_AT, "singleplayer", "minecraft:generic_9x1",
                new com.google.gson.JsonObject(), "   ", "   ", 1, 9, List.of(), List.of());
        Map<String, Object> root = parse(DeluxeMenusExporter.exportMenu(blank, config(true), "file.yml"));
        assertEquals("GrabGUI Menu", root.get("menu_title"));
        assertEquals(9, root.get("size"));
        assertTrue(((Map<?, ?>) root.get("items")).isEmpty());

        CapturedMenu plainTitle = new CapturedMenu(
                "0.1.0", "26.3", ExportFixtures.CAPTURED_AT, "singleplayer", "minecraft:generic_9x1",
                new com.google.gson.JsonObject(), "", "Plain Title", 1, 9, List.of(), List.of());
        Map<String, Object> plainRoot = parse(DeluxeMenusExporter.exportMenu(plainTitle, config(true), "file.yml"));
        assertEquals("Plain Title", plainRoot.get("menu_title"));
    }

    @Test
    void itemSnippetIsIndentedReadyToPasteAndFiltersReservedKeys() {
        Map<String, Object> component = new LinkedHashMap<>();
        component.put("strings", List.of("blade"));
        Map<String, Object> options = new LinkedHashMap<>();
        options.put("material", "SHOULD_NOT_WIN");
        options.put("slot", 13);
        options.put("amount", 2);
        options.put("display_name", "&r&#FFAA00&lExcalibur");
        options.put("model_data_component", component);
        options.put("enchantments", List.of("SHARPNESS;5"));
        CapturedItem item = new CapturedItem(
                "minecraft:diamond_sword", 2,
                com.google.gson.JsonParser.parseString("{\"id\":\"minecraft:diamond_sword\",\"count\":2}").getAsJsonObject(),
                "DIAMOND_SWORD", "diamond_sword", options, List.of("A note"));

        String snippet = DeluxeMenusExporter.exportItem(item);
        assertTrue(snippet.startsWith("# GrabGUI held item export - DeluxeMenus YAML\n"));
        assertTrue(snippet.contains("# Item: minecraft:diamond_sword x2\n"));
        assertTrue(snippet.contains("#   - A note\n"));

        List<String> strippedLines = new ArrayList<>();
        for (String line : snippet.split("\n")) {
            if (line.startsWith("#")) {
                continue;
            }
            if (!line.isEmpty()) {
                assertTrue(line.startsWith("  "), "Snippet line must be indented: " + line);
                strippedLines.add(line.substring(2));
            }
        }
        Map<String, Object> root = parse(String.join("\n", strippedLines));
        assertEquals(List.of("diamond_sword"), new ArrayList<>(root.keySet()));
        Map<String, Object> body = assertInstanceOf(Map.class, root.get("diamond_sword"));
        assertEquals("DIAMOND_SWORD", body.get("material"));
        assertEquals(0, body.get("slot"));
        assertEquals(2, body.get("amount"));
        assertEquals("&r&#FFAA00&lExcalibur", body.get("display_name"));
        assertEquals(List.of("SHARPNESS;5"), body.get("enchantments"));
        assertNull(body.get("ShouldNotExist"));
    }

    @Test
    void itemSnippetWithoutOptionsIsMinimalValidItem() {
        CapturedItem item = CapturedItem.of(
                "minecraft:stone", 1,
                com.google.gson.JsonParser.parseString("{\"id\":\"minecraft:stone\",\"count\":1}").getAsJsonObject(),
                "STONE", "stone", new LinkedHashMap<>());
        String snippet = DeluxeMenusExporter.exportItem(item);

        List<String> stripped = new ArrayList<>();
        for (String line : snippet.split("\n")) {
            if (!line.startsWith("#") && !line.isEmpty()) {
                stripped.add(line.substring(2));
            }
        }
        Map<String, Object> root = parse(String.join("\n", stripped));
        Map<String, Object> body = assertInstanceOf(Map.class, root.get("stone"));
        assertEquals("STONE", body.get("material"));
        assertEquals(0, body.get("slot"));
        assertEquals(2, body.size());
        assertFalse(snippet.contains("# Notes:"));
    }
}
