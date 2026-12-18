package io.github.sparkleeop.grabgui.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.util.Locale;
import java.util.Objects;

/**
 * User-editable settings stored in {@code config/grabgui.json}.
 */
public final class GrabGuiConfig {
    public static final String DEFAULT_OUTPUT_DIRECTORY = "grabgui-exports";
    public static final String DEFAULT_MENU_NAME = "grabgui";
    public static final String DEFAULT_OPEN_COMMAND = "grabgui";
    public static final int MAX_NAME_LENGTH = 48;

    private ExportFormat exportFormat = ExportFormat.DELUXEMENUS;
    private String outputDirectory = DEFAULT_OUTPUT_DIRECTORY;
    private boolean copyGuiExportToClipboard = true;
    private String menuName = DEFAULT_MENU_NAME;
    private String openCommand = DEFAULT_OPEN_COMMAND;
    private boolean registerCommand = true;
    private boolean forceLongCommands = false;

    public ExportFormat getExportFormat() {
        return this.exportFormat;
    }

    public void setExportFormat(ExportFormat exportFormat) {
        this.exportFormat = exportFormat == null ? ExportFormat.DELUXEMENUS : exportFormat;
    }

    public String getOutputDirectory() {
        return this.outputDirectory;
    }

    public void setOutputDirectory(String outputDirectory) {
        this.outputDirectory = outputDirectory;
    }

    public boolean isCopyGuiExportToClipboard() {
        return this.copyGuiExportToClipboard;
    }

    public void setCopyGuiExportToClipboard(boolean copyGuiExportToClipboard) {
        this.copyGuiExportToClipboard = copyGuiExportToClipboard;
    }

    public String getMenuName() {
        return this.menuName;
    }

    public void setMenuName(String menuName) {
        this.menuName = menuName;
    }

    public String getOpenCommand() {
        return this.openCommand;
    }

    public void setOpenCommand(String openCommand) {
        this.openCommand = openCommand;
    }

    public boolean isRegisterCommand() {
        return this.registerCommand;
    }

    public void setRegisterCommand(boolean registerCommand) {
        this.registerCommand = registerCommand;
    }

    public boolean isForceLongCommands() {
        return this.forceLongCommands;
    }

    public void setForceLongCommands(boolean forceLongCommands) {
        this.forceLongCommands = forceLongCommands;
    }

    /**
     * Normalizes user-entered values so they are safe to use as file names, YAML keys and commands.
     */
    public void normalize() {
        if (this.exportFormat == null) {
            this.exportFormat = ExportFormat.DELUXEMENUS;
        }

        String directory = this.outputDirectory == null ? "" : this.outputDirectory.replace("\0", "").trim();
        this.outputDirectory = directory.isEmpty() ? DEFAULT_OUTPUT_DIRECTORY : directory;

        this.menuName = sanitizeSlug(this.menuName, DEFAULT_MENU_NAME);

        String command = this.openCommand == null ? "" : this.openCommand.trim();
        while (command.startsWith("/")) {
            command = command.substring(1);
        }
        this.openCommand = sanitizeSlug(command, DEFAULT_OPEN_COMMAND);
    }

    public GrabGuiConfig copy() {
        GrabGuiConfig copy = new GrabGuiConfig();
        copy.exportFormat = this.exportFormat;
        copy.outputDirectory = this.outputDirectory;
        copy.copyGuiExportToClipboard = this.copyGuiExportToClipboard;
        copy.menuName = this.menuName;
        copy.openCommand = this.openCommand;
        copy.registerCommand = this.registerCommand;
        copy.forceLongCommands = this.forceLongCommands;
        return copy;
    }

    /**
     * Converts a value into a lowercase identifier containing only {@code a-z}, {@code 0-9}, {@code _}
     * and {@code -}. Returns {@code fallback} when nothing usable remains.
     */
    public static String sanitizeSlug(String raw, String fallback) {
        if (raw == null) {
            return fallback;
        }

        String lower = raw.trim().toLowerCase(Locale.ROOT);
        StringBuilder builder = new StringBuilder(Math.min(lower.length(), MAX_NAME_LENGTH));
        boolean lastWasSeparator = false;

        for (int i = 0; i < lower.length() && builder.length() < MAX_NAME_LENGTH; i++) {
            char c = lower.charAt(i);
            boolean allowed = (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_' || c == '-';
            if (allowed) {
                if (builder.length() == 0 && (c == '_' || c == '-')) {
                    continue;
                }
                builder.append(c);
                lastWasSeparator = false;
            } else if (!lastWasSeparator && builder.length() > 0) {
                builder.append('_');
                lastWasSeparator = true;
            }
        }

        while (builder.length() > 0) {
            char last = builder.charAt(builder.length() - 1);
            if (last != '_' && last != '-') {
                break;
            }
            builder.setLength(builder.length() - 1);
        }

        return builder.length() == 0 ? fallback : builder.toString();
    }

    /**
     * Reads a config object leniently: unknown or malformed individual fields fall back to their defaults.
     */
    public static GrabGuiConfig fromJson(JsonElement element) {
        GrabGuiConfig config = new GrabGuiConfig();
        if (element == null || !element.isJsonObject()) {
            config.normalize();
            return config;
        }

        JsonObject object = element.getAsJsonObject();
        ExportFormat.parse(readString(object, "exportFormat", null)).ifPresent(config::setExportFormat);
        config.setOutputDirectory(readString(object, "outputDirectory", config.outputDirectory));
        config.setCopyGuiExportToClipboard(readBoolean(object, "copyGuiExportToClipboard", config.copyGuiExportToClipboard));
        config.setMenuName(readString(object, "menuName", config.menuName));
        config.setOpenCommand(readString(object, "openCommand", config.openCommand));
        config.setRegisterCommand(readBoolean(object, "registerCommand", config.registerCommand));
        config.setForceLongCommands(readBoolean(object, "forceLongCommands", config.forceLongCommands));
        config.normalize();
        return config;
    }

    private static String readString(JsonObject object, String key, String fallback) {
        JsonElement element = object.get(key);
        if (element == null || element.isJsonNull() || !element.isJsonPrimitive()
                || !element.getAsJsonPrimitive().isString()) {
            return fallback;
        }
        return element.getAsString();
    }

    private static boolean readBoolean(JsonObject object, String key, boolean fallback) {
        JsonElement element = object.get(key);
        if (element == null || element.isJsonNull() || !element.isJsonPrimitive()) {
            return fallback;
        }

        JsonPrimitive primitive = element.getAsJsonPrimitive();
        if (primitive.isBoolean()) {
            return primitive.getAsBoolean();
        }
        if (primitive.isString()) {
            String value = primitive.getAsString().trim().toLowerCase(Locale.ROOT);
            if (value.equals("true")) {
                return true;
            }
            if (value.equals("false")) {
                return false;
            }
        }
        return fallback;
    }

    @Override
    public boolean equals(Object object) {
        if (this == object) {
            return true;
        }
        if (!(object instanceof GrabGuiConfig other)) {
            return false;
        }
        return this.copyGuiExportToClipboard == other.copyGuiExportToClipboard
                && this.registerCommand == other.registerCommand
                && this.forceLongCommands == other.forceLongCommands
                && this.exportFormat == other.exportFormat
                && Objects.equals(this.outputDirectory, other.outputDirectory)
                && Objects.equals(this.menuName, other.menuName)
                && Objects.equals(this.openCommand, other.openCommand);
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.exportFormat, this.outputDirectory, this.copyGuiExportToClipboard,
                this.menuName, this.openCommand, this.registerCommand, this.forceLongCommands);
    }

    @Override
    public String toString() {
        return "GrabGuiConfig{" +
                "exportFormat=" + this.exportFormat +
                ", outputDirectory='" + this.outputDirectory + '\'' +
                ", copyGuiExportToClipboard=" + this.copyGuiExportToClipboard +
                ", menuName='" + this.menuName + '\'' +
                ", openCommand='" + this.openCommand + '\'' +
                ", registerCommand=" + this.registerCommand +
                ", forceLongCommands=" + this.forceLongCommands +
                '}';
    }
}
