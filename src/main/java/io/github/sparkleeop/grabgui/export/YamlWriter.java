package io.github.sparkleeop.grabgui.export;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Small deterministic YAML emitter for the subset GrabGUI needs (maps, lists and scalar values).
 * All strings are quoted whenever YAML could reinterpret them, so the output is safe for
 * DeluxeMenus' SnakeYAML parser.
 */
public final class YamlWriter {
    private static final Set<String> RESERVED_WORDS = Set.of(
            "null", "true", "false", "yes", "no", "on", "off", "y", "n", "~"
    );

    private YamlWriter() {
    }

    public static String write(Object root) {
        return write(root, 0);
    }

    /**
     * @param baseIndent spaces added before every line (useful for paste-ready snippets)
     */
    public static String write(Object root, int baseIndent) {
        if (baseIndent < 0) {
            throw new IllegalArgumentException("baseIndent must not be negative");
        }

        StringBuilder output = new StringBuilder();
        if (root instanceof Map<?, ?> map) {
            writeMap(output, map, baseIndent);
        } else if (root instanceof List<?> list) {
            writeList(output, list, baseIndent);
        } else if (root != null) {
            output.append(" ".repeat(baseIndent)).append(formatScalar(root)).append('\n');
        }

        if (output.length() == 0 || output.charAt(output.length() - 1) != '\n') {
            output.append('\n');
        }
        return output.toString();
    }

    private static void writeMap(StringBuilder output, Map<?, ?> map, int indent) {
        if (map.isEmpty()) {
            output.append(" ".repeat(indent)).append("{}\n");
            return;
        }

        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (entry.getKey() == null) {
                continue;
            }
            Object value = entry.getValue();
            if (value == null) {
                continue;
            }

            String key = formatString(String.valueOf(entry.getKey()));
            if (value instanceof Map<?, ?> nested) {
                if (nested.isEmpty()) {
                    output.append(" ".repeat(indent)).append(key).append(": {}\n");
                } else {
                    output.append(" ".repeat(indent)).append(key).append(":\n");
                    writeMap(output, nested, indent + 2);
                }
            } else if (value instanceof List<?> list) {
                if (list.isEmpty()) {
                    output.append(" ".repeat(indent)).append(key).append(": []\n");
                } else {
                    output.append(" ".repeat(indent)).append(key).append(":\n");
                    writeList(output, list, indent + 2);
                }
            } else {
                output.append(" ".repeat(indent)).append(key).append(": ").append(formatScalar(value)).append('\n');
            }
        }
    }

    private static void writeList(StringBuilder output, List<?> list, int indent) {
        if (list.isEmpty()) {
            output.append(" ".repeat(indent)).append("[]\n");
            return;
        }

        for (Object item : list) {
            if (item == null) {
                output.append(" ".repeat(indent)).append("- null\n");
            } else if (item instanceof Map<?, ?> map) {
                if (map.isEmpty()) {
                    output.append(" ".repeat(indent)).append("- {}\n");
                } else {
                    StringBuilder nested = new StringBuilder();
                    writeMap(nested, map, indent + 2);
                    // Replace the first line's extra indentation with "- " (same two-character width).
                    output.append(" ".repeat(indent)).append("- ").append(nested.substring(indent + 2));
                }
            } else if (item instanceof List<?> nested) {
                if (nested.isEmpty()) {
                    output.append(" ".repeat(indent)).append("- []\n");
                } else {
                    output.append(" ".repeat(indent)).append("-\n");
                    writeList(output, nested, indent + 2);
                }
            } else {
                output.append(" ".repeat(indent)).append("- ").append(formatScalar(item)).append('\n');
            }
        }
    }

    private static String formatScalar(Object value) {
        if (value instanceof String string) {
            return formatString(string);
        }
        if (value instanceof Boolean bool) {
            return bool ? "true" : "false";
        }
        if (value instanceof Integer || value instanceof Long || value instanceof Short || value instanceof Byte) {
            return value.toString();
        }
        if (value instanceof Float || value instanceof Double) {
            double number = ((Number) value).doubleValue();
            if (!Double.isFinite(number)) {
                return formatString(value.toString());
            }
            return value.toString();
        }
        return formatString(String.valueOf(value));
    }

    /**
     * Formats a string as a plain scalar, single-quoted scalar, or double-quoted scalar as needed.
     */
    public static String formatString(String value) {
        if (value.isEmpty()) {
            return "''";
        }
        if (isPlainSafe(value)) {
            return value;
        }
        if (requiresDoubleQuotes(value)) {
            return doubleQuote(value);
        }
        return "'" + value.replace("'", "''") + "'";
    }

    private static boolean isPlainSafe(String value) {
        char first = value.charAt(0);
        if (!((first >= 'A' && first <= 'Z') || (first >= 'a' && first <= 'z') || first == '_')) {
            return false;
        }
        if (RESERVED_WORDS.contains(value.toLowerCase(Locale.ROOT))) {
            return false;
        }
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            boolean allowed = (c >= 'A' && c <= 'Z')
                    || (c >= 'a' && c <= 'z')
                    || (c >= '0' && c <= '9')
                    || c == '_' || c == '.' || c == '/' || c == '-';
            if (!allowed) {
                return false;
            }
        }
        return true;
    }

    private static boolean requiresDoubleQuotes(String value) {
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c < 0x20 || c == 0x7F || c == '\u0085' || c == '\u2028' || c == '\u2029') {
                return true;
            }
        }
        return false;
    }

    private static String doubleQuote(String value) {
        StringBuilder output = new StringBuilder(value.length() + 8);
        output.append('"');
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '\\' -> output.append("\\\\");
                case '"' -> output.append("\\\"");
                case '\n' -> output.append("\\n");
                case '\r' -> output.append("\\r");
                case '\t' -> output.append("\\t");
                default -> {
                    if (c < 0x20 || c == 0x7F || c == '\u0085' || c == '\u2028' || c == '\u2029') {
                        output.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
                    } else {
                        output.append(c);
                    }
                }
            }
        }
        output.append('"');
        return output.toString();
    }
}
