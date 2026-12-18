package io.github.sparkleeop.grabgui.config;

import java.util.Locale;
import java.util.Optional;

/**
 * Output formats supported by GrabGUI.
 */
public enum ExportFormat {
    DELUXEMENUS("DeluxeMenus YAML", "yml"),
    JSON("JSON", "json");

    private final String displayName;
    private final String fileExtension;

    ExportFormat(String displayName, String fileExtension) {
        this.displayName = displayName;
        this.fileExtension = fileExtension;
    }

    public String displayName() {
        return this.displayName;
    }

    public String fileExtension() {
        return this.fileExtension;
    }

    public ExportFormat next() {
        ExportFormat[] values = values();
        return values[(this.ordinal() + 1) % values.length];
    }

    /**
     * Lenient parser used for config files. Accepts the enum name as well as common aliases.
     */
    public static Optional<ExportFormat> parse(String raw) {
        if (raw == null) {
            return Optional.empty();
        }

        return switch (raw.trim().toUpperCase(Locale.ROOT)) {
            case "DELUXEMENUS", "DELUXE_MENUS", "DELUXE-MENUS", "YAML", "YML" -> Optional.of(DELUXEMENUS);
            case "JSON" -> Optional.of(JSON);
            default -> Optional.empty();
        };
    }
}
