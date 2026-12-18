package io.github.sparkleeop.grabgui.export;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

import java.util.Locale;
import java.util.Objects;

/**
 * Parses legacy {@code &}-code text (as written in DeluxeMenus YAML) back into Minecraft
 * components. Supports the 16 named colors, decorations, {@code &r} resets, section-sign codes,
 * and {@code &#RRGGBB} hex colors.
 *
 * <p>Decoration state is recorded explicitly (including {@code false}) so item names and lore
 * round-trip through {@link LegacyText} with the same rendering.</p>
 */
public final class LegacyTextParser {
    private LegacyTextParser() {
    }

    public static Component parse(String input) {
        if (input == null || input.isEmpty()) {
            return Component.empty();
        }

        MutableComponent root = Component.empty();
        StringBuilder text = new StringBuilder();
        State state = new State();

        int i = 0;
        while (i < input.length()) {
            char c = input.charAt(i);
            if ((c == '&' || c == '§') && i + 1 < input.length()) {
                char code = Character.toLowerCase(input.charAt(i + 1));

                if (code == '#') {
                    Integer rgb = parseHex(input, i + 2);
                    if (rgb != null) {
                        flush(root, text, state);
                        state.color = rgb;
                        state.clearDecorations();
                        i += 8;
                        continue;
                    }
                } else if (code == 'x') {
                    Integer rgb = parseRepeatedHex(input, i + 1);
                    if (rgb != null) {
                        flush(root, text, state);
                        state.color = rgb;
                        state.clearDecorations();
                        i += 14;
                        continue;
                    }
                } else if (isColorCode(code)) {
                    flush(root, text, state);
                    state.color = namedColorValue(code);
                    state.clearDecorations();
                    i += 2;
                    continue;
                } else if (code == 'r') {
                    flush(root, text, state);
                    state.reset();
                    i += 2;
                    continue;
                } else if (isDecorationCode(code)) {
                    flush(root, text, state);
                    state.setDecoration(code, true);
                    i += 2;
                    continue;
                }
            }

            text.append(c);
            i++;
        }
        flush(root, text, state);
        return root;
    }

    private static void flush(MutableComponent root, StringBuilder text, State state) {
        if (text.isEmpty()) {
            return;
        }
        root.append(Component.literal(text.toString()).withStyle(state.toStyle()));
        text.setLength(0);
    }

    private static Integer parseHex(String input, int start) {
        if (start + 6 > input.length()) {
            return null;
        }
        int value = 0;
        for (int j = 0; j < 6; j++) {
            int digit = Character.digit(input.charAt(start + j), 16);
            if (digit < 0) {
                return null;
            }
            value = (value << 4) | digit;
        }
        return value;
    }

    /**
     * Parses the {@code &x&R&R&G&G&B&B} repeated form. {@code start} points at the {@code x}.
     */
    private static Integer parseRepeatedHex(String input, int start) {
        int value = 0;
        int pos = start + 1;
        for (int pair = 0; pair < 6; pair++) {
            if (pos + 1 >= input.length()) {
                return null;
            }
            char marker = input.charAt(pos);
            if (marker != '&' && marker != '§') {
                return null;
            }
            int digit = Character.digit(input.charAt(pos + 1), 16);
            if (digit < 0) {
                return null;
            }
            value = (value << 4) | digit;
            pos += 2;
        }
        return value;
    }

    private static boolean isColorCode(char code) {
        return (code >= '0' && code <= '9') || (code >= 'a' && code <= 'f');
    }

    private static boolean isDecorationCode(char code) {
        return code == 'k' || code == 'l' || code == 'm' || code == 'n' || code == 'o';
    }

    private static int namedColorValue(char code) {
        return switch (code) {
            case '0' -> 0x000000;
            case '1' -> 0x0000AA;
            case '2' -> 0x00AA00;
            case '3' -> 0x00AAAA;
            case '4' -> 0xAA0000;
            case '5' -> 0xAA00AA;
            case '6' -> 0xFFAA00;
            case '7' -> 0xAAAAAA;
            case '8' -> 0x555555;
            case '9' -> 0x5555FF;
            case 'a' -> 0x55FF55;
            case 'b' -> 0x55FFFF;
            case 'c' -> 0xFF5555;
            case 'd' -> 0xFF55FF;
            case 'e' -> 0xFFFF55;
            case 'f' -> 0xFFFFFF;
            default -> 0xFFFFFF;
        };
    }

    private static final class State {
        private Integer color;
        private boolean bold;
        private boolean italic;
        private boolean underlined;
        private boolean strikethrough;
        private boolean obfuscated;

        private void clearDecorations() {
            this.bold = false;
            this.italic = false;
            this.underlined = false;
            this.strikethrough = false;
            this.obfuscated = false;
        }

        private void reset() {
            this.color = null;
            this.clearDecorations();
        }

        private void setDecoration(char code, boolean value) {
            switch (code) {
                case 'k' -> this.obfuscated = value;
                case 'l' -> this.bold = value;
                case 'm' -> this.strikethrough = value;
                case 'n' -> this.underlined = value;
                case 'o' -> this.italic = value;
                default -> {
                }
            }
        }

        private Style toStyle() {
            Style style = Style.EMPTY;
            if (this.color != null) {
                style = style.withColor(TextColor.fromRgb(this.color));
            }
            return style
                    .withBold(this.bold)
                    .withItalic(this.italic)
                    .withUnderlined(this.underlined)
                    .withStrikethrough(this.strikethrough)
                    .withObfuscated(this.obfuscated);
        }

        @Override
        public String toString() {
            return String.format(Locale.ROOT, "color=%s,b=%s,i=%s,u=%s,s=%s,o=%s",
                    this.color, this.bold, this.italic, this.underlined, this.strikethrough, this.obfuscated);
        }
    }
}
