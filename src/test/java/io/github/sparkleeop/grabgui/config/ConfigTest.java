package io.github.sparkleeop.grabgui.config;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfigTest {
    @TempDir
    Path tempDir;

    @Test
    void defaultsMatchDocumentedSettings() {
        GrabGuiConfig config = new GrabGuiConfig();
        config.normalize();

        assertEquals(ExportFormat.DELUXEMENUS, config.getExportFormat());
        assertEquals("grabgui-exports", config.getOutputDirectory());
        assertTrue(config.isCopyGuiExportToClipboard());
        assertEquals("grabgui", config.getMenuName());
        assertEquals("grabgui", config.getOpenCommand());
        assertTrue(config.isRegisterCommand());
        assertFalse(config.isForceLongCommands());
    }

    @Test
    void exportFormatParserIsLenient() {
        assertEquals(ExportFormat.DELUXEMENUS, ExportFormat.parse("deluxemenus").orElseThrow());
        assertEquals(ExportFormat.DELUXEMENUS, ExportFormat.parse(" yaml ").orElseThrow());
        assertEquals(ExportFormat.DELUXEMENUS, ExportFormat.parse("YML").orElseThrow());
        assertEquals(ExportFormat.JSON, ExportFormat.parse("JSON").orElseThrow());
        assertTrue(ExportFormat.parse("toml").isEmpty());
        assertTrue(ExportFormat.parse(null).isEmpty());
        assertEquals(ExportFormat.JSON, ExportFormat.DELUXEMENUS.next());
        assertEquals(ExportFormat.DELUXEMENUS, ExportFormat.JSON.next());
    }

    @Test
    void normalizationSanitizesNamesAndCommands() {
        GrabGuiConfig config = new GrabGuiConfig();
        config.setMenuName(" My Cool Menu! ");
        config.setOpenCommand("///My Command");
        config.setOutputDirectory("  /tmp/exports  ");
        config.normalize();

        assertEquals("my_cool_menu", config.getMenuName());
        assertEquals("my_command", config.getOpenCommand());
        assertEquals("/tmp/exports", config.getOutputDirectory());
    }

    @Test
    void blankOrUnsafeValuesFallBackToDefaults() {
        GrabGuiConfig config = new GrabGuiConfig();
        config.setMenuName("///");
        config.setOpenCommand("!@#$%^&*()");
        config.setOutputDirectory("   ");
        config.normalize();

        assertEquals("grabgui", config.getMenuName());
        assertEquals("grabgui", config.getOpenCommand());
        assertEquals("grabgui-exports", config.getOutputDirectory());
    }

    @Test
    void slugSanitizerHandlesUnicodePunctuationAndLength() {
        assertEquals("my_cool_menu", GrabGuiConfig.sanitizeSlug("  My  Cool  Menu!! ", "fallback"));
        assertEquals("a---b_c", GrabGuiConfig.sanitizeSlug("a---b / c", "fallback"));
        assertEquals("fallback", GrabGuiConfig.sanitizeSlug("-", "fallback"));
        assertEquals("fallback", GrabGuiConfig.sanitizeSlug("---", "fallback"));
        assertEquals("fallback", GrabGuiConfig.sanitizeSlug("", "fallback"));
        assertEquals("fallback", GrabGuiConfig.sanitizeSlug(null, "fallback"));
        assertEquals("caf_menu", GrabGuiConfig.sanitizeSlug("Café Menu", "fallback"));

        String longName = GrabGuiConfig.sanitizeSlug("a".repeat(100), "fallback");
        assertEquals(GrabGuiConfig.MAX_NAME_LENGTH, longName.length());
    }

    @Test
    void lenientJsonParsingKeepsValidFieldsAndDefaultsInvalidOnes() {
        String json = """
                {
                  "exportFormat": "json",
                  "outputDirectory": "exports",
                  "copyGuiExportToClipboard": "false",
                  "menuName": "My Shop!",
                  "openCommand": "/shop",
                  "registerCommand": false,
                  "unknownField": 123
                }
                """;
        GrabGuiConfig config = GrabGuiConfig.fromJson(JsonParser.parseString(json));

        assertEquals(ExportFormat.JSON, config.getExportFormat());
        assertEquals("exports", config.getOutputDirectory());
        assertFalse(config.isCopyGuiExportToClipboard());
        assertEquals("my_shop", config.getMenuName());
        assertEquals("shop", config.getOpenCommand());
        assertFalse(config.isRegisterCommand());

        GrabGuiConfig malformed = GrabGuiConfig.fromJson(JsonParser.parseString("""
                {
                  "exportFormat": "toml",
                  "outputDirectory": 42,
                  "copyGuiExportToClipboard": [],
                  "menuName": null
                }
                """));
        assertEquals(ExportFormat.DELUXEMENUS, malformed.getExportFormat());
        assertEquals("grabgui-exports", malformed.getOutputDirectory());
        assertTrue(malformed.isCopyGuiExportToClipboard());
        assertEquals("grabgui", malformed.getMenuName());
    }

    @Test
    void configStoreCreatesDefaultsWhenFileIsMissing() throws IOException {
        Path file = this.tempDir.resolve("config").resolve("grabgui.json");
        GrabGuiConfig config = ConfigStore.load(file);

        assertTrue(Files.isRegularFile(file));
        assertEquals(new GrabGuiConfig(), config);
        String content = Files.readString(file, StandardCharsets.UTF_8);
        assertTrue(content.contains("\"exportFormat\": \"DELUXEMENUS\""));
        assertTrue(content.contains("\"outputDirectory\": \"grabgui-exports\""));
        assertFalse(Files.exists(file.resolveSibling("grabgui.json.tmp")));
    }

    @Test
    void configStoreRoundTripsAndNormalizes() throws IOException {
        Path file = this.tempDir.resolve("grabgui.json");
        GrabGuiConfig config = new GrabGuiConfig();
        config.setExportFormat(ExportFormat.JSON);
        config.setOutputDirectory("custom/exports");
        config.setCopyGuiExportToClipboard(false);
        config.setMenuName("My Menu");
        config.setOpenCommand("/Open");
        config.setRegisterCommand(false);
        config.setForceLongCommands(true);

        ConfigStore.save(file, config);
        GrabGuiConfig loaded = ConfigStore.load(file);
        GrabGuiConfig expected = config.copy();
        expected.normalize();

        assertEquals(expected, loaded);
        assertEquals(ExportFormat.JSON, loaded.getExportFormat());
        assertEquals("my_menu", loaded.getMenuName());
        assertEquals("open", loaded.getOpenCommand());
        assertTrue(loaded.isForceLongCommands());
    }

    @Test
    void configStoreReplacesEmptyFileWithDefaults() throws IOException {
        Path file = this.tempDir.resolve("grabgui.json");
        Files.writeString(file, "  \n", StandardCharsets.UTF_8);

        GrabGuiConfig loaded = ConfigStore.load(file);

        assertEquals(new GrabGuiConfig(), loaded);
        assertTrue(Files.readString(file).contains("\"exportFormat\""));
    }

    @Test
    void corruptConfigIsReportedAndNotOverwritten() throws IOException {
        Path file = this.tempDir.resolve("grabgui.json");
        Files.writeString(file, "{ not valid json", StandardCharsets.UTF_8);

        assertThrows(IOException.class, () -> ConfigStore.load(file));
        assertEquals("{ not valid json", Files.readString(file, StandardCharsets.UTF_8));

        Files.writeString(file, "[1, 2, 3]", StandardCharsets.UTF_8);
        assertThrows(IOException.class, () -> ConfigStore.load(file));
        assertEquals("[1, 2, 3]", Files.readString(file, StandardCharsets.UTF_8));
    }
}
