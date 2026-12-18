package io.github.sparkleeop.grabgui.export;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.sparkleeop.grabgui.capture.CapturedItem;
import io.github.sparkleeop.grabgui.capture.CapturedMenu;
import io.github.sparkleeop.grabgui.capture.CapturedSlot;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class ExportFixtures {
    static final Instant CAPTURED_AT = Instant.parse("2026-12-18T14:30:00Z");

    private ExportFixtures() {
    }

    static CapturedItem sword() {
        JsonObject raw = JsonParser.parseString("""
                {
                  "id": "minecraft:diamond_sword",
                  "count": 2,
                  "components": {
                    "custom_name": {"text": "Excalibur", "color": "gold", "bold": true},
                    "lore": [{"text": "Line one", "color": "gray"}],
                    "enchantments": {"minecraft:sharpness": 5},
                    "unbreakable": {}
                  }
                }
                """).getAsJsonObject();

        Map<String, Object> component = new LinkedHashMap<>();
        component.put("strings", List.of("blade"));
        component.put("floats", List.of("1.5", "2.0"));
        component.put("flags", List.of("true"));
        component.put("colors", List.of("255, 170, 0"));

        Map<String, Object> options = new LinkedHashMap<>();
        options.put("amount", 2);
        options.put("display_name", "&r&#FFAA00&lExcalibur");
        options.put("lore", List.of("&r&7Line one", "&r&cLine's two"));
        options.put("damage", 15);
        options.put("model_data_component", component);
        options.put("item_model", "minecraft:item/excalibur");
        options.put("tooltip_style", "minecraft:custom_tooltip");
        options.put("hide_tooltip", "true");
        options.put("enchantment_glint_override", "false");
        options.put("rarity", "EPIC");
        options.put("unbreakable", true);
        options.put("enchantments", List.of("SHARPNESS;5", "UNBREAKING;3"));
        options.put("item_flags", List.of("HIDE_ENCHANTS", "HIDE_ATTRIBUTES"));
        options.put("trim_material", "minecraft:gold");
        options.put("trim_pattern", "minecraft:silence");
        options.put("rgb", "255, 0, 0");
        options.put("base_color", "RED");
        options.put("banner_meta", List.of("WHITE;minecraft:stripe_top"));
        options.put("potion_effects", List.of("SPEED;200;1", "minecraft:regeneration;100;0"));

        return new CapturedItem("minecraft:diamond_sword", 2, raw, "DIAMOND_SWORD", "diamond_sword",
                options, List.of("Custom attribute modifiers cannot be expressed in DeluxeMenus; attribute tooltip may differ."));
    }

    static CapturedItem head() {
        JsonObject raw = JsonParser.parseString("""
                {
                  "id": "minecraft:player_head",
                  "count": 1,
                  "components": {
                    "profile": {"name": "Notch", "properties": [{"name": "textures", "value": "abc=="}]},
                    "custom_name": {"text": "Profile", "color": "aqua"}
                  }
                }
                """).getAsJsonObject();
        Map<String, Object> options = new LinkedHashMap<>();
        options.put("display_name", "&r&bProfile");
        return new CapturedItem("minecraft:player_head", 1, raw, "basehead-abc==", "player_head",
                options, List.of());
    }

    static CapturedMenu menu() {
        return menu(List.of("Slot 4 (minecraft:diamond_sword): Custom attribute modifiers cannot be expressed in DeluxeMenus; attribute tooltip may differ."));
    }

    static CapturedMenu menu(List<String> warnings) {
        return new CapturedMenu(
                "0.1.0",
                "26.3",
                CAPTURED_AT,
                "play.example.com",
                "minecraft:generic_9x3",
                JsonParser.parseString("{\"text\":\"Server Shop\",\"color\":\"gold\"}"),
                "&6Server Shop",
                "Server Shop",
                3,
                27,
                List.of(CapturedSlot.at(4, sword()), CapturedSlot.at(0, head())),
                warnings
        );
    }
}
