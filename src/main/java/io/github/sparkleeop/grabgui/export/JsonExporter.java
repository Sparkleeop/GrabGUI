package io.github.sparkleeop.grabgui.export;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import io.github.sparkleeop.grabgui.capture.CapturedItem;
import io.github.sparkleeop.grabgui.capture.CapturedMenu;
import io.github.sparkleeop.grabgui.capture.CapturedSlot;

import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Lossless JSON export. Each item is embedded using Minecraft's item-stack JSON codec
 * ({@code id}, {@code count}, {@code components}), which keeps every data component.
 */
public final class JsonExporter {
    private static final Gson GSON = new GsonBuilder()
            .setPrettyPrinting()
            .disableHtmlEscaping()
            .create();

    private JsonExporter() {
    }

    /**
     * @return the complete menu export document, ending with a newline
     */
    public static String exportMenu(CapturedMenu menu) {
        JsonObject root = new JsonObject();
        root.addProperty("schema", "grabgui.menu");
        root.addProperty("schema_version", 1);

        JsonObject generator = new JsonObject();
        generator.addProperty("name", "GrabGUI");
        generator.addProperty("version", menu.generatorVersion());
        root.add("generator", generator);

        root.addProperty("captured_at",
                DateTimeFormatter.ISO_INSTANT.format(menu.capturedAt().truncatedTo(ChronoUnit.SECONDS)));
        root.addProperty("minecraft_version", menu.minecraftVersion());

        JsonObject source = new JsonObject();
        source.addProperty("server", menu.sourceServer());
        source.addProperty("menu_type", menu.menuType());
        root.add("source", source);

        JsonObject menuJson = new JsonObject();
        menuJson.add("title", menu.titleJson());
        menuJson.addProperty("title_legacy", menu.titleLegacy());
        menuJson.addProperty("title_plain", menu.titlePlain());
        menuJson.addProperty("rows", menu.rows());
        menuJson.addProperty("size", menu.size());
        menuJson.addProperty("occupied_slots", menu.items().size());
        menuJson.addProperty("empty_slots", menu.emptySlots());

        List<CapturedSlot> slots = new ArrayList<>(menu.items());
        slots.sort(Comparator.comparingInt(CapturedSlot::slot));

        JsonArray items = new JsonArray();
        for (CapturedSlot slot : slots) {
            JsonObject slotJson = new JsonObject();
            slotJson.addProperty("slot", slot.slot());
            slotJson.addProperty("row", slot.row());
            slotJson.addProperty("column", slot.column());
            slotJson.add("item", slot.item().rawJson());
            items.add(slotJson);
        }
        menuJson.add("items", items);
        root.add("menu", menuJson);

        JsonArray warnings = new JsonArray();
        for (String warning : menu.warnings()) {
            warnings.add(warning);
        }
        root.add("warnings", warnings);

        return GSON.toJson(root) + "\n";
    }

    /**
     * Copies a single held item as its Minecraft item-stack JSON object.
     */
    public static String exportItem(CapturedItem item) {
        JsonElement raw = item.rawJson();
        return GSON.toJson(raw) + "\n";
    }
}
