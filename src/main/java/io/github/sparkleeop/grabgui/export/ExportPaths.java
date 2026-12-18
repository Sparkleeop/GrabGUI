package io.github.sparkleeop.grabgui.export;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Resolves export folders and collision-free, timestamped output file names.
 */
public final class ExportPaths {
    private static final DateTimeFormatter FILE_TIMESTAMP = DateTimeFormatter
            .ofPattern("yyyyMMdd-HHmmss")
            .withZone(ZoneOffset.UTC);

    private ExportPaths() {
    }

    /**
     * Resolves {@code configuredDirectory} against the game directory when it is relative.
     */
    public static Path resolveOutputDirectory(Path gameDirectory, String configuredDirectory) {
        if (gameDirectory == null) {
            throw new IllegalArgumentException("gameDirectory must not be null");
        }
        if (configuredDirectory == null || configuredDirectory.isBlank()) {
            throw new IllegalArgumentException("output directory must not be blank");
        }
        Path configured = Path.of(configuredDirectory.trim());
        Path resolved = configured.isAbsolute() ? configured : gameDirectory.resolve(configured);
        return resolved.toAbsolutePath().normalize();
    }

    /**
     * Builds a unique file path such as {@code grabgui-20261218-143000.yml} in {@code directory}.
     * A numeric suffix is added if a file with that name already exists.
     */
    public static Path uniqueOutputFile(Path directory, String baseName, String extension, Instant timestamp) {
        String safeBase = safeFileNamePart(baseName);
        String safeExtension = extension == null ? "" : extension.trim().replaceFirst("^\\.+", "");
        String stamp = FILE_TIMESTAMP.format(timestamp);
        String stem = safeBase + "-" + stamp;

        Path candidate = directory.resolve(safeExtension.isEmpty() ? stem : stem + "." + safeExtension);
        int suffix = 2;
        while (Files.exists(candidate)) {
            String name = safeExtension.isEmpty() ? stem + "-" + suffix : stem + "-" + suffix + "." + safeExtension;
            candidate = directory.resolve(name);
            suffix++;
        }
        return candidate;
    }

    /**
     * Turns a name into a safe single file-name component (letters, digits, underscore and hyphen).
     */
    public static String safeFileNamePart(String raw) {
        if (raw == null) {
            return "grabgui";
        }
        String lower = raw.trim().toLowerCase(Locale.ROOT);
        StringBuilder builder = new StringBuilder(lower.length());
        boolean lastSeparator = false;
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            boolean allowed = (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_' || c == '-';
            if (allowed) {
                builder.append(c);
                lastSeparator = false;
            } else if (!lastSeparator && builder.length() > 0) {
                builder.append('_');
                lastSeparator = true;
            }
        }
        while (builder.length() > 0 && (builder.charAt(builder.length() - 1) == '_' || builder.charAt(builder.length() - 1) == '-')) {
            builder.setLength(builder.length() - 1);
        }
        while (builder.length() > 0 && (builder.charAt(0) == '_' || builder.charAt(0) == '-')) {
            builder.deleteCharAt(0);
        }
        return builder.length() == 0 ? "grabgui" : builder.toString();
    }

    /**
     * Formats a path for user-facing messages, preferring a path relative to the game directory.
     */
    public static String forDisplay(Path gameDirectory, Path output) {
        if (gameDirectory != null) {
            Path root = gameDirectory.toAbsolutePath().normalize();
            Path normalized = output.toAbsolutePath().normalize();
            if (normalized.startsWith(root)) {
                return root.relativize(normalized).toString().replace('\\', '/');
            }
        }
        return output.toString();
    }
}
