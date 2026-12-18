package io.github.sparkleeop.grabgui.export;

import io.github.sparkleeop.grabgui.capture.CapturedItem;
import io.github.sparkleeop.grabgui.capture.CapturedMenu;
import io.github.sparkleeop.grabgui.capture.CapturedSlot;
import io.github.sparkleeop.grabgui.config.GrabGuiConfig;

import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Converts captured data into DeluxeMenus-compatible YAML menu files and item snippets.
 */
public final class DeluxeMenusExporter {
    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ISO_INSTANT;
    private static final Set<String> RESERVED_OPTIONS = Set.of("material", "slot");

    private DeluxeMenusExporter() {
    }

    /**
     * Builds a drop-in DeluxeMenus menu file. The returned content includes setup instructions
     * and a ready-to-paste {@code items:} section.
     *
     * @param menu     capture to export
     * @param config   current settings (menu name, open command, register command)
     * @param fileName file name that the user will save this export as (used in the header)
     */
    public static String exportMenu(CapturedMenu menu, GrabGuiConfig config, String fileName) {
        GrabGuiConfig settings = config == null ? new GrabGuiConfig() : config.copy();
        settings.normalize();

        List<CapturedSlot> slots = new ArrayList<>(menu.items());
        slots.sort(Comparator.comparingInt(CapturedSlot::slot));

        Map<String, Object> items = new LinkedHashMap<>();
        Set<String> usedKeys = new HashSet<>();
        for (CapturedSlot slot : slots) {
            CapturedItem item = slot.item();
            String key = uniqueKey("slot_" + slot.slot() + "_" + item.keyBase(), usedKeys);
            items.put(key, itemBody(item, slot.slot()));
        }

        Map<String, Object> root = new LinkedHashMap<>();
        root.put("menu_title", menuTitle(menu));
        root.put("open_command", settings.getOpenCommand());
        if (settings.isRegisterCommand()) {
            root.put("register_command", true);
        }
        root.put("size", menu.size());
        root.put("items", items);

        StringBuilder output = new StringBuilder();
        output.append("# GrabGUI ").append(comment(menu.generatorVersion())).append(" - DeluxeMenus menu export\n");
        output.append("# Captured: ").append(timestamp(menu)).append(" | Source: ")
                .append(comment(menu.sourceServer())).append(" | Menu type: ").append(comment(menu.menuType())).append('\n');
        output.append("# ").append(menu.items().size()).append(" item(s) in ").append(menu.size())
                .append(" slot(s), ").append(menu.rows()).append(" row(s)\n");
        output.append("#\n");
        output.append("# DeluxeMenus setup:\n");
        output.append("#   1. Save this file as plugins/DeluxeMenus/gui_menus/").append(comment(fileName)).append('\n');
        output.append("#   2. Register it in plugins/DeluxeMenus/config.yml:\n");
        output.append("#        gui_menus:\n");
        output.append("#          ").append(settings.getMenuName()).append(":\n");
        output.append("#            file: ").append(comment(fileName)).append('\n');
        output.append("#   3. Run /dm reload, then open it with ");
        if (settings.isRegisterCommand()) {
            output.append('/').append(settings.getOpenCommand()).append(" or /dm open ").append(settings.getMenuName());
        } else {
            output.append("/dm open ").append(settings.getMenuName());
        }
        output.append('\n');

        if (!menu.warnings().isEmpty()) {
            output.append("#\n# Notes / warnings:\n");
            for (String warning : menu.warnings()) {
                output.append("#   - ").append(comment(warning)).append('\n');
            }
        }
        output.append("#\n");
        output.append(YamlWriter.write(root));
        return output.toString();
    }

    /**
     * Builds a copy-paste item entry for the {@code items:} section of a DeluxeMenus menu.
     * The snippet is indented by two spaces and uses {@code slot: 0} as a placeholder.
     */
    public static String exportItem(CapturedItem item) {
        Map<String, Object> body = itemBody(item, 0);
        Map<String, Object> root = new LinkedHashMap<>();
        root.put(item.keyBase(), body);

        StringBuilder output = new StringBuilder();
        output.append("# GrabGUI held item export - DeluxeMenus YAML\n");
        output.append("# Item: ").append(comment(item.itemId())).append(" x").append(item.count()).append('\n');
        output.append("# Paste the entry below under `items:` in a DeluxeMenus menu file.\n");
        output.append("# Change `slot` from 0 to the slot where this item should appear.\n");
        if (!item.warnings().isEmpty()) {
            output.append("#\n# Notes:\n");
            for (String warning : item.warnings()) {
                output.append("#   - ").append(comment(warning)).append('\n');
            }
        }
        output.append("#\n");
        output.append(YamlWriter.write(root, 2));
        return output.toString();
    }

    private static Map<String, Object> itemBody(CapturedItem item, int slot) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("material", item.material());
        body.put("slot", slot);
        for (Map.Entry<String, Object> entry : item.deluxeOptions().entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null || RESERVED_OPTIONS.contains(entry.getKey())) {
                continue;
            }
            body.put(entry.getKey(), entry.getValue());
        }
        return body;
    }

    private static String menuTitle(CapturedMenu menu) {
        String title = menu.titleLegacy();
        if (title == null || title.isBlank()) {
            title = menu.titlePlain();
        }
        if (title == null) {
            title = "";
        }
        title = title.replace('\r', ' ').replace('\n', ' ').trim();
        return title.isEmpty() ? "GrabGUI Menu" : title;
    }

    private static String uniqueKey(String base, Set<String> used) {
        String candidate = base == null || base.isBlank() ? "item" : base;
        if (used.add(candidate)) {
            return candidate;
        }
        int suffix = 2;
        while (!used.add(candidate + "_" + suffix)) {
            suffix++;
        }
        return candidate + "_" + suffix;
    }

    private static String comment(String value) {
        if (value == null) {
            return "";
        }
        return value.replace('\r', ' ').replace('\n', ' ').trim();
    }

    private static String timestamp(CapturedMenu menu) {
        return TIMESTAMP.format(menu.capturedAt().truncatedTo(ChronoUnit.SECONDS));
    }
}
