package io.github.sparkleeop.grabgui.export;

import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

class YamlWriterTest {
    @Test
    void plainSafeStringsStayReadable() {
        assertEquals("DIAMOND_SWORD", YamlWriter.formatString("DIAMOND_SWORD"));
        assertEquals("slot_4_diamond_sword", YamlWriter.formatString("slot_4_diamond_sword"));
        assertEquals("grabgui", YamlWriter.formatString("grabgui"));
        assertEquals("my-menu.v2", YamlWriter.formatString("my-menu.v2"));
        assertEquals("_private", YamlWriter.formatString("_private"));
    }

    @Test
    void ambiguousStringsAreQuoted() {
        assertEquals("'true'", YamlWriter.formatString("true"));
        assertEquals("'False'", YamlWriter.formatString("False"));
        assertEquals("'null'", YamlWriter.formatString("null"));
        assertEquals("'yes'", YamlWriter.formatString("yes"));
        assertEquals("'on'", YamlWriter.formatString("on"));
        assertEquals("'123'", YamlWriter.formatString("123"));
        assertEquals("'1.5'", YamlWriter.formatString("1.5"));
        assertEquals("''", YamlWriter.formatString(""));
        assertEquals("'&r&#FFAA00&lHi'", YamlWriter.formatString("&r&#FFAA00&lHi"));
        assertEquals("'key: value'", YamlWriter.formatString("key: value"));
        assertEquals("'#hash'", YamlWriter.formatString("#hash"));
        assertEquals("'Café'", YamlWriter.formatString("Café"));
    }

    @Test
    void singleQuotesAreDoubled() {
        assertEquals("'it''s a sword'", YamlWriter.formatString("it's a sword"));
        assertEquals("'''quoted'''", YamlWriter.formatString("'quoted'"));
        assertEquals("'a''b''c'", YamlWriter.formatString("a'b'c"));
    }

    @Test
    void controlCharactersForceDoubleQuotesWithEscapes() {
        assertEquals("\"line1\\nline2\"", YamlWriter.formatString("line1\nline2"));
        assertEquals("\"tab\\there\"", YamlWriter.formatString("tab\there"));
        assertEquals("\"carriage\\rreturn\"", YamlWriter.formatString("carriage\rreturn"));
        // Quotes and backslashes alone are safe in single-quoted YAML (no escapes are processed).
        assertEquals("'quote\" and slash\\'", YamlWriter.formatString("quote\" and slash\\"));
        assertEquals("\"quote\\\"\\nslash\\\\\"", YamlWriter.formatString("quote\"\nslash\\"));
        assertEquals("\"bell\\u0007\"" , YamlWriter.formatString("bell\u0007"));
        assertEquals("\"separator\\u2028end\"", YamlWriter.formatString("separator\u2028end"));
    }

    @Test
    void writesNestedMapsListsAndScalarsAsValidYaml() {
        Map<String, Object> modelData = new LinkedHashMap<>();
        modelData.put("strings", List.of("blade", "it's sharp"));
        modelData.put("floats", List.of("1.5", "2.0"));
        modelData.put("flags", List.of("true", "false"));
        modelData.put("colors", List.of("255, 170, 0"));

        Map<String, Object> item = new LinkedHashMap<>();
        item.put("material", "DIAMOND_SWORD");
        item.put("slot", 4);
        item.put("amount", 2);
        item.put("display_name", "&r&#FFAA00&lExcalibur");
        item.put("lore", List.of("&r&7Line one", "&r&cLine's two", "line with\nnewline"));
        item.put("model_data_component", modelData);
        item.put("hide_tooltip", "true");
        item.put("unbreakable", true);
        item.put("enchantments", List.of("SHARPNESS;5", "UNBREAKING;3"));
        item.put("empty_list", List.of());
        item.put("empty_map", Map.of());

        Map<String, Object> root = new LinkedHashMap<>();
        root.put("menu_title", "&6Server Shop");
        root.put("open_command", "shop");
        root.put("register_command", true);
        root.put("size", 27);
        root.put("items", Map.of("slot_4_diamond_sword", item));

        String yaml = YamlWriter.write(root);
        assertTrue(yaml.endsWith("\n"));
        assertTrue(yaml.contains("menu_title: '&6Server Shop'\n"));
        assertTrue(yaml.contains("slot: 4\n"));
        assertTrue(yaml.contains("    lore:\n      - '&r&7Line one'\n"));
        assertFalse(yaml.contains("\t"));

        Object parsedObject = new Yaml().load(yaml);
        Map<?, ?> parsed = assertInstanceOf(Map.class, parsedObject);
        assertEquals(root, parsed);

        Map<?, ?> parsedItems = assertInstanceOf(Map.class, parsed.get("items"));
        Map<?, ?> parsedItem = assertInstanceOf(Map.class, parsedItems.get("slot_4_diamond_sword"));
        assertEquals(2, parsedItem.get("amount"));
        assertEquals(true, parsedItem.get("unbreakable"));
        assertEquals("true", parsedItem.get("hide_tooltip"));
        assertEquals("line with\nnewline", ((List<?>) parsedItem.get("lore")).get(2));
    }

    @Test
    void listsOfMapsAndNestedListsRenderCorrectly() {
        Map<String, Object> first = new LinkedHashMap<>();
        first.put("material", "STONE");
        first.put("slot", 0);
        Map<String, Object> second = new LinkedHashMap<>();
        second.put("material", "DIRT");
        second.put("slot", 1);

        Map<String, Object> root = new LinkedHashMap<>();
        root.put("entries", List.of(first, second));
        root.put("nested", List.of(List.of("a", "b"), List.of("c")));

        String yaml = YamlWriter.write(root);
        assertTrue(yaml.contains("- material: STONE\n    slot: 0\n"));
        Object parsed = new Yaml().load(yaml);
        assertEquals(root, parsed);
    }

    @Test
    void baseIndentPrefixesEveryLine() {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("material", "DIAMOND_SWORD");
        root.put("slot", 0);
        root.put("lore", List.of("&r&7Line one"));

        String yaml = YamlWriter.write(root, 2);
        for (String line : yaml.split("\n", -1)) {
            if (!line.isEmpty()) {
                assertTrue(line.startsWith("  "), "Expected two-space indent: " + line);
            }
        }
        assertTrue(yaml.contains("  material: DIAMOND_SWORD\n"));
        assertTrue(yaml.contains("  lore:\n    - '&r&7Line one'\n"));
    }

    @Test
    void allTrickyStringsRoundTripThroughSnakeYaml() {
        List<String> values = new ArrayList<>();
        values.add("plain");
        values.add("&r&#ABCDEF&lHex & colors");
        values.add("it's got 'single' and \"double\" quotes");
        values.add("back\\slash and \ttab");
        values.add("multi\nline\r\nvalue");
        values.add("Café ☕ 日本語");
        values.add("");
        values.add("true");
        values.add("42");
        values.add("null");
        values.add("- leading dash");
        values.add("{braces}: [brackets] #comment &anchor *alias");
        values.add("line\u0085next\u2028sep\u2029end");

        Map<String, Object> root = new LinkedHashMap<>();
        root.put("values", values);

        String yaml = YamlWriter.write(root);
        Map<?, ?> parsed = new Yaml().load(yaml);
        assertEquals(values, parsed.get("values"));
    }
}
