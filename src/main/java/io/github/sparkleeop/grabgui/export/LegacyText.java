package io.github.sparkleeop.grabgui.export;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * Converts Minecraft text components into legacy {@code &}-code strings understood by
 * DeluxeMenus, including RGB colors ({@code &#RRGGBB}) and all vanilla decorations.
 */
public final class LegacyText {
    private LegacyText() {
    }

    public static String toLegacy(Component component) {
        return toLegacy(component, Style.EMPTY, false);
    }

    /**
     * @param component         component to flatten
     * @param parentStyle       style inherited by the root component (for example the item rarity color)
     * @param forceResetAtStart when true, emit {@code &r} first so italics/lore defaults are cleared
     *                          regardless of the server's DeluxeMenus config
     */
    public static String toLegacy(Component component, Style parentStyle, boolean forceResetAtStart) {
        Objects.requireNonNull(component, "component");
        Style parent = parentStyle == null ? Style.EMPTY : parentStyle;

        StringBuilder output = new StringBuilder();
        State state = new State();
        if (forceResetAtStart) {
            output.append("&r");
        }

        component.visit((style, text) -> {
            if (!text.isEmpty()) {
                appendSegment(output, state, style, text);
            }
            return Optional.empty();
        }, parent);

        return output.toString();
    }

    private static void appendSegment(StringBuilder output, State state, Style style, String text) {
        boolean bold = style.isBold();
        boolean italic = style.isItalic();
        boolean underlined = style.isUnderlined();
        boolean strikethrough = style.isStrikethrough();
        boolean obfuscated = style.isObfuscated();
        TextColor textColor = style.getColor();
        Integer color = textColor == null ? null : textColor.getValue();

        boolean needReset = (state.bold && !bold)
                || (state.italic && !italic)
                || (state.underlined && !underlined)
                || (state.strikethrough && !strikethrough)
                || (state.obfuscated && !obfuscated)
                || (state.color != null && color == null);

        if (needReset) {
            output.append("&r");
            state.reset();
        }

        if (color != null && !color.equals(state.color)) {
            output.append(colorCode(color));
            state.color = color;
            // Vanilla/Adventure legacy color codes reset formatting, so decorations that are
            // still active must be emitted again after the color code.
            state.clearDecorations();
        }
        if (bold && !state.bold) {
            output.append("&l");
            state.bold = true;
        }
        if (italic && !state.italic) {
            output.append("&o");
            state.italic = true;
        }
        if (underlined && !state.underlined) {
            output.append("&n");
            state.underlined = true;
        }
        if (strikethrough && !state.strikethrough) {
            output.append("&m");
            state.strikethrough = true;
        }
        if (obfuscated && !state.obfuscated) {
            output.append("&k");
            state.obfuscated = true;
        }

        output.append(text);
    }

    /**
     * Uses a classic code for the 16 named colors and {@code &#RRGGBB} for everything else.
     */
    public static String colorCode(int rgb) {
        int value = rgb & 0xFFFFFF;
        return switch (value) {
            case 0x000000 -> "&0";
            case 0x0000AA -> "&1";
            case 0x00AA00 -> "&2";
            case 0x00AAAA -> "&3";
            case 0xAA0000 -> "&4";
            case 0xAA00AA -> "&5";
            case 0xFFAA00 -> "&6";
            case 0xAAAAAA -> "&7";
            case 0x555555 -> "&8";
            case 0x5555FF -> "&9";
            case 0x55FF55 -> "&a";
            case 0x55FFFF -> "&b";
            case 0xFF5555 -> "&c";
            case 0xFF55FF -> "&d";
            case 0xFFFF55 -> "&e";
            case 0xFFFFFF -> "&f";
            default -> String.format(Locale.ROOT, "&#%06X", value);
        };
    }

    /**
     * @return the legacy code for rarity/fallback styling, or {@code null} if there is none
     */
    public static String colorCode(ChatFormatting formatting) {
        TextColor color = TextColor.fromLegacyFormat(formatting);
        return color == null ? null : colorCode(color.getValue());
    }

    private static final class State {
        private Integer color;
        private boolean bold;
        private boolean italic;
        private boolean underlined;
        private boolean strikethrough;
        private boolean obfuscated;

        private void reset() {
            this.color = null;
            this.clearDecorations();
        }

        private void clearDecorations() {
            this.bold = false;
            this.italic = false;
            this.underlined = false;
            this.strikethrough = false;
            this.obfuscated = false;
        }
    }
}
