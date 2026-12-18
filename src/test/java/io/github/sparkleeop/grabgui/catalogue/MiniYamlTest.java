package io.github.sparkleeop.grabgui.catalogue;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MiniYamlTest {
    @Test
    void parsesGeneratedDeluxeMenusShape() {
        String yaml = """
                # GrabGUI 0.2.0 - DeluxeMenus menu export
                # Captured: 2026-12-18T14:30:00Z | Source: play.example.com
                menu_title: '&6Server Shop'
                open_command: shop
                register_command: true
                size: 27
                items:
                  stone:
                    material: STONE
                    slot: 0
                  slot_4_diamond_sword:
                    material: DIAMOND_SWORD
                    slot: 4
                    amount: 2
                    display_name: '&r&#FFAA00&lExcalibur'
                    lore:
                      - '&r&7Line one'
                      - '&r&cLine''s two'
                      - "double \\"quoted\\" line\\nwith escape"
                    damage: 15
                    model_data_component:
                      strings:
                        - blade
                      floats:
                        - '1.5'
                        - '2.0'
                      flags:
                        - 'true'
                      colors:
                        - '255, 170, 0'
                    hide_tooltip: 'true'
                    unbreakable: true
                    enchantments:
                      - SHARPNESS;5
                    item_flags:
                      - HIDE_ENCHANTS
                    empty_list: []
                    empty_map: {}
                """;

        Map<String, Object> root = MiniYaml.parse(yaml);
        assertEquals("&6Server Shop", root.get("menu_title"));
        assertEquals("shop", root.get("open_command"));
        assertEquals(Boolean.TRUE, root.get("register_command"));
        assertEquals(27, root.get("size"));

        Map<?, ?> items = assertInstanceOf(Map.class, root.get("items"));
        Map<?, ?> sword = assertInstanceOf(Map.class, items.get("slot_4_diamond_sword"));
        assertEquals("DIAMOND_SWORD", sword.get("material"));
        assertEquals(4, sword.get("slot"));
        assertEquals(2, sword.get("amount"));
        assertEquals("&r&#FFAA00&lExcalibur", sword.get("display_name"));
        assertEquals(List.of("&r&7Line one", "&r&cLine's two", "double \"quoted\" line\nwith escape"), sword.get("lore"));
        assertEquals(15, sword.get("damage"));
        Map<?, ?> component = assertInstanceOf(Map.class, sword.get("model_data_component"));
        assertEquals(List.of("blade"), component.get("strings"));
        assertEquals(List.of("1.5", "2.0"), component.get("floats"));
        assertEquals(List.of("true"), component.get("flags"));
        assertEquals(List.of("255, 170, 0"), component.get("colors"));
        assertEquals("true", sword.get("hide_tooltip"));
        assertEquals(Boolean.TRUE, sword.get("unbreakable"));
        assertEquals(List.of("SHARPNESS;5"), sword.get("enchantments"));
        assertEquals(List.of("HIDE_ENCHANTS"), sword.get("item_flags"));
        assertEquals(List.of(), sword.get("empty_list"));
        assertEquals(Map.of(), sword.get("empty_map"));
    }

    @Test
    void parsesScalarsAndEmptyDocuments() {
        assertTrue(MiniYaml.parse("").isEmpty());
        assertTrue(MiniYaml.parse("# only a comment\n").isEmpty());

        Map<String, Object> root = MiniYaml.parse("""
                plain: hello-world
                quoted_number: '42'
                number: 42
                negative: -3
                decimal: 1.5
                yes_value: yes
                null_value: null
                trailing:
                """);
        assertEquals("hello-world", root.get("plain"));
        assertEquals("42", root.get("quoted_number"));
        assertEquals(42, root.get("number"));
        assertEquals(-3, root.get("negative"));
        assertEquals(1.5, root.get("decimal"));
        assertEquals("yes", root.get("yes_value"));
        assertNull(root.get("null_value"));
        assertNull(root.get("trailing"));
    }

    @Test
    void handlesQuotedKeysAndSameIndentSequences() {
        Map<String, Object> root = MiniYaml.parse("""
                items:
                  'weird:key':
                    material: STONE
                    lore:
                    - 'one'
                    - 'two'
                """);
        Map<?, ?> items = assertInstanceOf(Map.class, root.get("items"));
        Map<?, ?> item = assertInstanceOf(Map.class, items.get("weird:key"));
        assertEquals(List.of("one", "two"), item.get("lore"));
    }
}
