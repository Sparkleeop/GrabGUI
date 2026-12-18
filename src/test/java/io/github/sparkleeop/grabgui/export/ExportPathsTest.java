package io.github.sparkleeop.grabgui.export;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ExportPathsTest {
    @TempDir
    Path tempDir;

    @Test
    void safeFileNamePartStripsUnsafeCharacters() {
        assertEquals("my_shop", ExportPaths.safeFileNamePart("My Shop!"));
        assertEquals("grabgui", ExportPaths.safeFileNamePart("///"));
        assertEquals("grabgui", ExportPaths.safeFileNamePart(null));
        assertEquals("grabgui", ExportPaths.safeFileNamePart(""));
        assertEquals("grabgui", ExportPaths.safeFileNamePart("..."));
        assertEquals("a-b_c", ExportPaths.safeFileNamePart("  A-B / C  "));
        assertEquals("menu-v2", ExportPaths.safeFileNamePart("Menu-v2"));
        assertEquals("caf_menu", ExportPaths.safeFileNamePart("Café Menu"));
    }

    @Test
    void timestampedNamesAreUtcAndCollisionFree() throws IOException {
        Instant timestamp = Instant.parse("2026-12-18T14:30:00Z");
        Path first = ExportPaths.uniqueOutputFile(this.tempDir, "my_shop", "yml", timestamp);
        assertEquals("my_shop-20261218-143000.yml", first.getFileName().toString());
        Files.writeString(first, "first");

        Path second = ExportPaths.uniqueOutputFile(this.tempDir, "my_shop", ".yml", timestamp);
        assertEquals("my_shop-20261218-143000-2.yml", second.getFileName().toString());
        Files.writeString(second, "second");

        Path third = ExportPaths.uniqueOutputFile(this.tempDir, "my_shop", "yml", timestamp);
        assertEquals("my_shop-20261218-143000-3.yml", third.getFileName().toString());

        Path json = ExportPaths.uniqueOutputFile(this.tempDir, "My Shop!", "json", Instant.parse("2026-12-31T23:59:59Z"));
        assertEquals("my_shop-20261231-235959.json", json.getFileName().toString());
    }

    @Test
    void resolvesRelativeAndAbsoluteOutputDirectories() {
        Path gameDir = this.tempDir.resolve("game");
        Path relative = ExportPaths.resolveOutputDirectory(gameDir, "grabgui-exports");
        assertEquals(gameDir.resolve("grabgui-exports").toAbsolutePath().normalize(), relative);

        Path absolute = this.tempDir.resolve("elsewhere").toAbsolutePath();
        assertEquals(absolute.normalize(), ExportPaths.resolveOutputDirectory(gameDir, absolute.toString()));
        assertThrows(IllegalArgumentException.class, () -> ExportPaths.resolveOutputDirectory(gameDir, "   "));
        assertThrows(IllegalArgumentException.class, () -> ExportPaths.resolveOutputDirectory(null, "x"));
    }

    @Test
    void displayPathIsRelativeToTheGameDirectoryWhenPossible() {
        Path gameDir = this.tempDir.resolve("game");
        Path inside = gameDir.resolve("grabgui-exports").resolve("menu.yml");
        assertEquals("grabgui-exports/menu.yml", ExportPaths.forDisplay(gameDir, inside));

        Path outside = this.tempDir.resolve("other").resolve("menu.yml");
        assertEquals(outside.toString(), ExportPaths.forDisplay(gameDir, outside));
        assertEquals(outside.toString(), ExportPaths.forDisplay(null, outside));
    }
}
