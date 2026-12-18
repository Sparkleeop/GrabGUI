package io.github.sparkleeop.grabgui.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Loads and saves {@link GrabGuiConfig} as pretty-printed JSON.
 */
public final class ConfigStore {
    private static final Gson GSON = new GsonBuilder()
            .setPrettyPrinting()
            .disableHtmlEscaping()
            .create();

    private ConfigStore() {
    }

    public static String toJson(GrabGuiConfig config) {
        GrabGuiConfig normalized = config.copy();
        normalized.normalize();
        return GSON.toJson(normalized) + "\n";
    }

    /**
     * Loads the config file. Missing or empty files are populated with defaults.
     *
     * @throws IOException if the file cannot be read/written or contains invalid JSON
     */
    public static GrabGuiConfig load(Path file) throws IOException {
        if (!Files.exists(file)) {
            GrabGuiConfig defaults = new GrabGuiConfig();
            defaults.normalize();
            save(file, defaults);
            return defaults;
        }

        String content = Files.readString(file, StandardCharsets.UTF_8);
        if (content.isBlank()) {
            GrabGuiConfig defaults = new GrabGuiConfig();
            defaults.normalize();
            save(file, defaults);
            return defaults;
        }

        JsonElement element;
        try {
            element = JsonParser.parseString(content);
        } catch (RuntimeException exception) {
            throw new IOException("Invalid JSON in " + file + ": " + exception.getMessage(), exception);
        }

        if (element == null || !element.isJsonObject()) {
            throw new IOException("Config root must be a JSON object: " + file);
        }

        return GrabGuiConfig.fromJson(element);
    }

    public static void save(Path file, GrabGuiConfig config) throws IOException {
        Path parent = file.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }

        Path temporary = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(temporary, toJson(config), StandardCharsets.UTF_8);
        try {
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException exception) {
            Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
