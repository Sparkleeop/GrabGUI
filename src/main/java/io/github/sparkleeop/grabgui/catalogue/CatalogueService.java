package io.github.sparkleeop.grabgui.catalogue;

import io.github.sparkleeop.grabgui.capture.CapturedItem;
import io.github.sparkleeop.grabgui.capture.CapturedMenu;
import io.github.sparkleeop.grabgui.capture.CapturedSlot;
import net.minecraft.core.HolderLookup;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Owns the recorded catalogue entries and merges them with export files found on disk.
 */
public final class CatalogueService {
    private static final Logger LOGGER = LoggerFactory.getLogger("GrabGUI");

    private final Path storeFile;
    private final List<CatalogueEntry> recorded = new ArrayList<>();
    private boolean loaded;

    public CatalogueService(Path storeFile) {
        this.storeFile = storeFile;
    }

    public Path storeFile() {
        return this.storeFile;
    }

    public synchronized void load() {
        if (this.loaded) {
            return;
        }
        this.loaded = true;
        try {
            this.recorded.clear();
            this.recorded.addAll(CatalogueStore.load(this.storeFile));
        } catch (IOException exception) {
            this.recorded.clear();
            throw new CatalogueStoreException("Could not load catalogue " + this.storeFile + ": " + exception.getMessage(), exception);
        }
    }

    public synchronized List<CatalogueEntry> recordedEntries() {
        ensureLoadedQuietly();
        return List.copyOf(this.recorded);
    }

    /**
     * Records a freshly grabbed menu. Replaces any recorded entry for the same output file.
     *
     * @return the stored entry
     */
    public synchronized CatalogueEntry recordMenu(CapturedMenu menu, Path sourceFile) {
        ensureLoadedQuietly();

        List<CatalogueItem> items = new ArrayList<>();
        for (CapturedSlot slot : menu.items()) {
            CapturedItem item = slot.item();
            Object displayName = item.deluxeOptions().get("display_name");
            String legacy = displayName == null ? null : String.valueOf(displayName);
            String plain = legacy == null ? null : JsonCatalogueImporter.stripLegacyCodes(legacy).trim();
            items.add(new CatalogueItem(
                    slot.slot(), slot.row(), slot.column(),
                    item.itemId(), item.count(), item.material(),
                    plain != null && plain.isEmpty() ? null : plain,
                    legacy,
                    item.rawJson()
            ));
        }
        items.sort(Comparator.comparingInt(CatalogueItem::slot));

        CatalogueEntry entry = new CatalogueEntry(
                UUID.randomUUID().toString(),
                CatalogueEntry.KIND_MENU,
                menu.titleLegacy(),
                menu.titlePlain(),
                menu.titleJson(),
                menu.sourceServer(),
                menu.menuType(),
                menu.capturedAt(),
                menu.rows(),
                menu.size(),
                menu.generatorVersion(),
                CatalogueEntry.ORIGIN_RECORDED,
                sourceFile == null ? null : sourceFile.toAbsolutePath().normalize().toString(),
                menu.warnings(),
                items
        );
        upsertRecorded(entry);
        persistQuietly();
        return entry;
    }

    /**
     * Records a single held-item grab as a one-item catalogue entry.
     */
    public synchronized CatalogueEntry recordHeldItem(CapturedItem item, String sourceServer, Instant capturedAt) {
        ensureLoadedQuietly();

        Object displayName = item.deluxeOptions().get("display_name");
        String legacy = displayName == null ? null : String.valueOf(displayName);
        String plain = legacy == null ? JsonCatalogueImporter.plainItemName(item.rawJson(), item.itemId())
                : JsonCatalogueImporter.stripLegacyCodes(legacy).trim();
        if ((plain == null || plain.isBlank()) && legacy != null) {
            plain = JsonCatalogueImporter.stripLegacyCodes(legacy).trim();
        }
        String title = plain == null || plain.isBlank() ? item.itemId() : plain;

        CatalogueEntry entry = new CatalogueEntry(
                UUID.randomUUID().toString(),
                CatalogueEntry.KIND_HELD_ITEM,
                legacy == null ? "" : legacy,
                title,
                null,
                sourceServer,
                CatalogueEntry.HELD_ITEM_MENU_TYPE,
                capturedAt,
                1,
                9,
                "dev",
                CatalogueEntry.ORIGIN_RECORDED,
                null,
                item.warnings(),
                List.of(new CatalogueItem(0, 0, 0, item.itemId(), item.count(), item.material(),
                        plain != null && plain.isEmpty() ? null : plain, legacy, item.rawJson()))
        );
        this.recorded.add(0, entry);
        persistQuietly();
        return entry;
    }

    /**
     * Merges recorded entries with export files under {@code directories}. Recorded entries win
     * for their source file (they carry lossless item JSON even for YAML exports).
     */
    public synchronized CatalogueContents loadMerged(List<Path> directories, HolderLookup.Provider registries) {
        ensureLoadedQuietly();

        Map<String, CatalogueEntry> byKey = new LinkedHashMap<>();
        List<String> scanWarnings = new ArrayList<>();

        for (CatalogueEntry entry : this.recorded) {
            byKey.put(entryKey(entry), entry);
        }

        for (Path directory : directories) {
            if (directory == null || !Files.isDirectory(directory)) {
                continue;
            }
            List<Path> files;
            try (Stream<Path> stream = Files.list(directory)) {
                files = stream
                        .filter(Files::isRegularFile)
                        .filter(CatalogueService::isExportFile)
                        .sorted(Comparator.comparing((Path path) -> {
                            try {
                                return Files.getLastModifiedTime(path).toInstant();
                            } catch (IOException ignored) {
                                return Instant.EPOCH;
                            }
                        }).reversed())
                        .toList();
            } catch (IOException exception) {
                scanWarnings.add("Could not list " + directory.getFileName() + ": " + exception.getMessage());
                continue;
            }

            for (Path file : files) {
                String normalized = file.toAbsolutePath().normalize().toString();
                if (byKey.containsKey(normalized)) {
                    continue;
                }
                try {
                    CatalogueEntry imported = importExportFile(file, registries);
                    if (imported != null) {
                        byKey.put(normalized, imported);
                    }
                } catch (Throwable exception) {
                    // One bad file (or a missing optional class) must never empty the whole catalogue.
                    LOGGER.warn("Could not import catalogue file {}", file, exception);
                    scanWarnings.add(file.getFileName() + ": " + exception.getClass().getSimpleName()
                            + (exception.getMessage() == null ? "" : " - " + exception.getMessage()));
                }
            }
        }

        LOGGER.info("GrabGUI catalogue: {} recorded entr{}; scanned {}; {} entr{} total, {} warning(s)",
                this.recorded.size(), this.recorded.size() == 1 ? "y" : "ies",
                directories, byKey.size(), byKey.size() == 1 ? "y" : "ies", scanWarnings.size());

        List<CatalogueEntry> entries = new ArrayList<>(byKey.values());
        entries.sort(Comparator
                .comparing(CatalogueEntry::capturedAt, Comparator.reverseOrder())
                .thenComparing(entry -> entry.displayTitle().toLowerCase(java.util.Locale.ROOT)));
        return new CatalogueContents(entries, scanWarnings);
    }

    /**
     * Removes a catalogue entry. Recorded entries are deleted from the store; the source export
     * file (when present) is deleted too so the entry does not reappear on the next scan.
     *
     * @return true when an entry was removed
     */
    public synchronized boolean delete(CatalogueEntry entry) throws IOException {
        ensureLoadedQuietly();
        boolean removed = this.recorded.removeIf(candidate -> candidate.id().equals(entry.id()));
        if (entry.sourceFile() != null) {
            Path source = Path.of(entry.sourceFile());
            if (Files.isRegularFile(source)) {
                Files.deleteIfExists(source);
                removed = true;
            }
        }
        if (removed) {
            persist();
        }
        return removed;
    }

    private CatalogueEntry importExportFile(Path file, HolderLookup.Provider registries) throws IOException {
        String name = file.getFileName().toString().toLowerCase(java.util.Locale.ROOT);
        if (name.endsWith(".json")) {
            return JsonCatalogueImporter.isGrabGuiJson(file) ? JsonCatalogueImporter.importFile(file, registries) : null;
        }
        if (name.endsWith(".yml") || name.endsWith(".yaml")) {
            return YamlCatalogueImporter.importFile(file, registries);
        }
        return null;
    }

    private static boolean isExportFile(Path file) {
        String name = file.getFileName().toString().toLowerCase(java.util.Locale.ROOT);
        return name.endsWith(".json") || name.endsWith(".yml") || name.endsWith(".yaml");
    }

    private static String entryKey(CatalogueEntry entry) {
        return entry.sourceFile() != null ? entry.sourceFile() : "id:" + entry.id();
    }

    private void upsertRecorded(CatalogueEntry entry) {
        if (entry.sourceFile() != null) {
            this.recorded.removeIf(candidate -> entry.sourceFile().equals(candidate.sourceFile()));
        }
        this.recorded.add(0, entry);
    }

    private void ensureLoadedQuietly() {
        if (this.loaded) {
            return;
        }
        this.loaded = true;
        try {
            this.recorded.clear();
            this.recorded.addAll(CatalogueStore.load(this.storeFile));
        } catch (IOException ignored) {
            this.recorded.clear();
        }
    }

    private void persistQuietly() {
        try {
            persist();
        } catch (IOException | RuntimeException exception) {
            // Recording must never break a grab; the export file itself is the primary output.
            LOGGER.warn("Could not persist the GrabGUI catalogue to {}; entries will only last this session", this.storeFile, exception);
        }
    }

    private void persist() throws IOException {
        CatalogueStore.save(this.storeFile, this.recorded);
    }

    public record CatalogueContents(List<CatalogueEntry> entries, List<String> scanWarnings) {
    }

    public static final class CatalogueStoreException extends RuntimeException {
        public CatalogueStoreException(String message, Throwable cause) {
            super(message, cause);
        }
    }

}
