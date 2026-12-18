package io.github.sparkleeop.grabgui.catalogue;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Minimal indentation-based YAML reader for the subset GrabGUI itself generates
 * (mappings, scalar lists, nested maps, plain/single-/double-quoted scalars).
 * Deliberately dependency-free so catalogue imports cannot fail on classloading.
 */
final class MiniYaml {
    private MiniYaml() {
    }

    static Map<String, Object> parse(String content) {
        List<Line> lines = new ArrayList<>();
        String[] rawLines = content.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
        for (String raw : rawLines) {
            String withoutComment = stripComment(raw);
            if (withoutComment.isBlank()) {
                continue;
            }
            int indent = 0;
            while (indent < withoutComment.length() && withoutComment.charAt(indent) == ' ') {
                indent++;
            }
            if (indent < withoutComment.length() && withoutComment.charAt(indent) == '\t') {
                throw new IllegalArgumentException("Tabs are not supported for indentation in YAML");
            }
            String text = withoutComment.substring(indent);
            if (text.equals("---") || text.equals("...")) {
                continue;
            }
            lines.add(new Line(indent, text));
        }
        if (lines.isEmpty()) {
            return new LinkedHashMap<>();
        }
        Parser parser = new Parser(lines);
        Object parsed = parser.parseBlock(lines.get(0).indent());
        if (!(parsed instanceof Map<?, ?> map)) {
            throw new IllegalArgumentException("YAML root must be a mapping");
        }
        @SuppressWarnings("unchecked")
        Map<String, Object> result = (Map<String, Object>) map;
        return result;
    }

    private static String stripComment(String line) {
        boolean inSingle = false;
        boolean inDouble = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (inSingle) {
                if (c == '\'') {
                    if (i + 1 < line.length() && line.charAt(i + 1) == '\'') {
                        i++;
                    } else {
                        inSingle = false;
                    }
                }
            } else if (inDouble) {
                if (c == '\\') {
                    i++;
                } else if (c == '"') {
                    inDouble = false;
                }
            } else if (c == '\'') {
                inSingle = true;
            } else if (c == '"') {
                inDouble = true;
            } else if (c == '#' && (i == 0 || Character.isWhitespace(line.charAt(i - 1)))) {
                return line.substring(0, i);
            }
        }
        return line;
    }

    private record Line(int indent, String text) {
    }

    private static final class Parser {
        private final List<Line> lines;
        private int pos;

        private Parser(List<Line> lines) {
            this.lines = lines;
        }

        private Object parseBlock(int indent) {
            if (pos >= lines.size()) {
                return new LinkedHashMap<>();
            }
            Line first = lines.get(pos);
            if (first.text().startsWith("- ") || first.text().equals("-")) {
                return parseList(first.indent());
            }
            return parseMap(first.indent());
        }

        private Map<String, Object> parseMap(int indent) {
            Map<String, Object> map = new LinkedHashMap<>();
            while (pos < lines.size()) {
                Line line = lines.get(pos);
                if (line.indent() < indent) {
                    break;
                }
                if (line.indent() > indent) {
                    throw new IllegalArgumentException("Unexpected indentation at: " + line.text());
                }
                if (line.text().startsWith("- ")) {
                    break;
                }
                int split = findKeySplit(line.text());
                if (split < 0) {
                    throw new IllegalArgumentException("Expected 'key: value' but found: " + line.text());
                }
                String key = parseKey(line.text().substring(0, split).trim());
                String rest = line.text().substring(split + 1).trim();
                pos++;
                Object value;
                if (!rest.isEmpty()) {
                    value = parseScalar(rest);
                } else if (pos < lines.size() && lines.get(pos).indent() > indent) {
                    value = parseBlock(lines.get(pos).indent());
                } else if (pos < lines.size() && lines.get(pos).indent() == indent
                        && (lines.get(pos).text().startsWith("- ") || lines.get(pos).text().equals("-"))) {
                    // Block sequences may sit at the same indentation as their parent key.
                    value = parseList(indent);
                } else {
                    value = null;
                }
                map.put(key, value);
            }
            return map;
        }

        private List<Object> parseList(int indent) {
            List<Object> list = new ArrayList<>();
            while (pos < lines.size()) {
                Line line = lines.get(pos);
                if (line.indent() != indent || !(line.text().startsWith("- ") || line.text().equals("-"))) {
                    break;
                }
                String content = line.text().length() <= 1 ? "" : line.text().substring(2).trim();
                int contentIndent = indent + 2;
                pos++;
                if (content.isEmpty()) {
                    if (pos < lines.size() && lines.get(pos).indent() > indent) {
                        list.add(parseBlock(lines.get(pos).indent()));
                    } else {
                        list.add(null);
                    }
                    continue;
                }
                int split = findKeySplit(content);
                boolean looksLikeMap = split > 0 && !content.startsWith("'") && !content.startsWith("\"")
                        && !isNumberOrBooleanToken(content.substring(0, split).trim());
                if (looksLikeMap) {
                    Map<String, Object> map = new LinkedHashMap<>();
                    String key = parseKey(content.substring(0, split).trim());
                    String rest = content.substring(split + 1).trim();
                    Object value;
                    if (!rest.isEmpty()) {
                        value = parseScalar(rest);
                    } else if (pos < lines.size() && lines.get(pos).indent() > contentIndent) {
                        value = parseBlock(lines.get(pos).indent());
                    } else {
                        value = null;
                    }
                    map.put(key, value);
                    // Remaining keys of this list item sit at contentIndent.
                    if (pos < lines.size() && lines.get(pos).indent() == contentIndent
                            && !lines.get(pos).text().startsWith("- ")) {
                        map.putAll(parseMap(contentIndent));
                    }
                    list.add(map);
                } else {
                    list.add(parseScalar(content));
                }
            }
            return list;
        }

        private static boolean isNumberOrBooleanToken(String token) {
            return token.matches("-?\\d+(\\.\\d+)?") || token.equals("true") || token.equals("false");
        }

        private static int findKeySplit(String text) {
            boolean inSingle = false;
            boolean inDouble = false;
            for (int i = 0; i < text.length(); i++) {
                char c = text.charAt(i);
                if (inSingle) {
                    if (c == '\'') {
                        if (i + 1 < text.length() && text.charAt(i + 1) == '\'') {
                            i++;
                        } else {
                            inSingle = false;
                        }
                    }
                } else if (inDouble) {
                    if (c == '\\') {
                        i++;
                    } else if (c == '"') {
                        inDouble = false;
                    }
                } else if (c == '\'') {
                    inSingle = true;
                } else if (c == '"') {
                    inDouble = true;
                } else if (c == ':' && (i + 1 == text.length() || text.charAt(i + 1) == ' ')) {
                    return i;
                }
            }
            return -1;
        }

        private static String parseKey(String raw) {
            Object parsed = parseScalar(raw);
            return parsed == null ? raw : String.valueOf(parsed);
        }

        static Object parseScalar(String raw) {
            String value = raw.trim();
            if (value.isEmpty() || value.equals("null") || value.equals("~")) {
                return value.isEmpty() ? "" : null;
            }
            if (value.equals("[]")) {
                return new ArrayList<>();
            }
            if (value.equals("{}")) {
                return new LinkedHashMap<>();
            }
            if (value.startsWith("'") && value.endsWith("'") && value.length() >= 2) {
                return value.substring(1, value.length() - 1).replace("''", "'");
            }
            if (value.startsWith("\"") && value.endsWith("\"") && value.length() >= 2) {
                return parseDoubleQuoted(value.substring(1, value.length() - 1));
            }
            if (value.equals("true")) {
                return Boolean.TRUE;
            }
            if (value.equals("false")) {
                return Boolean.FALSE;
            }
            if (value.matches("-?\\d+")) {
                try {
                    return Integer.parseInt(value);
                } catch (NumberFormatException ignored) {
                    return value;
                }
            }
            if (value.matches("-?\\d+\\.\\d+([eE][+-]?\\d+)?")) {
                try {
                    return Double.parseDouble(value);
                } catch (NumberFormatException ignored) {
                    return value;
                }
            }
            return value;
        }

        private static String parseDoubleQuoted(String body) {
            StringBuilder out = new StringBuilder(body.length());
            for (int i = 0; i < body.length(); i++) {
                char c = body.charAt(i);
                if (c != '\\' || i + 1 >= body.length()) {
                    out.append(c);
                    continue;
                }
                char next = body.charAt(++i);
                switch (next) {
                    case 'n' -> out.append('\n');
                    case 'r' -> out.append('\r');
                    case 't' -> out.append('\t');
                    case '"' -> out.append('"');
                    case '\\' -> out.append('\\');
                    case '\'' -> out.append('\'');
                    case '0' -> out.append('\0');
                    case 'u' -> {
                        if (i + 4 < body.length()) {
                            String hex = body.substring(i + 1, i + 5);
                            try {
                                out.append((char) Integer.parseInt(hex, 16));
                                i += 4;
                            } catch (NumberFormatException ignored) {
                                out.append("\\u").append(hex);
                                i += 4;
                            }
                        } else {
                            out.append("\\u");
                        }
                    }
                    default -> out.append(next);
                }
            }
            return out.toString();
        }
    }
}
