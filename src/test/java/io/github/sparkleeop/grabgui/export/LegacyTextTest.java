package io.github.sparkleeop.grabgui.export;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LegacyTextTest {
    @Test
    void namedColorsUseClassicCodes() {
        assertEquals("&6Gold", LegacyText.toLegacy(Component.literal("Gold").withStyle(ChatFormatting.GOLD)));
        assertEquals("&0&l&nBold", LegacyText.toLegacy(
                Component.literal("Bold").withStyle(ChatFormatting.BLACK, ChatFormatting.BOLD, ChatFormatting.UNDERLINE)));
        assertEquals("&fPlain", LegacyText.toLegacy(Component.literal("Plain").withStyle(ChatFormatting.WHITE)));
    }

    @Test
    void plainTextNeedsNoCodes() {
        assertEquals("Plain", LegacyText.toLegacy(Component.literal("Plain")));
        assertEquals("", LegacyText.toLegacy(Component.empty()));
        assertEquals("&r", LegacyText.toLegacy(Component.empty(), Style.EMPTY, true));
    }

    @Test
    void forceResetEmitsResetThenColorAndDecorations() {
        Style style = Style.EMPTY.withColor(0xFFAA00).withBold(true).withItalic(false);
        Component component = Component.literal("Hi").withStyle(style);

        // 0xFFAA00 is gold, so it uses the classic &6 code instead of hex.
        assertEquals("&6&lHi", LegacyText.toLegacy(component));
        assertEquals("&r&6&lHi", LegacyText.toLegacy(component, Style.EMPTY, true));
    }

    @Test
    void parentStyleSuppliesRarityColorAndItalicsForUnstyledNames() {
        Style rarityParent = Style.EMPTY.withColor(ChatFormatting.GOLD).withItalic(true);
        assertEquals("&r&6&oExcalibur", LegacyText.toLegacy(Component.literal("Excalibur"), rarityParent, true));

        Component explicit = Component.literal("Excalibur")
                .withStyle(Style.EMPTY.withItalic(false).withBold(true));
        assertEquals("&r&6&lExcalibur", LegacyText.toLegacy(explicit, rarityParent, true));
    }

    @Test
    void loreDefaultStyleIsBakedIntoResetStrings() {
        Style loreStyle = Style.EMPTY.withColor(ChatFormatting.DARK_PURPLE).withItalic(true);
        assertEquals("&r&5&oA lore line", LegacyText.toLegacy(Component.literal("A lore line"), loreStyle, true));

        Component styled = Component.literal("Custom")
                .withStyle(Style.EMPTY.withColor(ChatFormatting.GREEN).withBold(true).withItalic(false));
        // Explicit styles and italic:false override inherited dark-purple/italic defaults.
        assertEquals("&r&a&lCustom", LegacyText.toLegacy(styled, loreStyle, true));
        // Without italic:false, the lore default italic is inherited.
        Component inheritsItalic = Component.literal("Custom")
                .withStyle(Style.EMPTY.withColor(ChatFormatting.GREEN).withBold(true));
        assertEquals("&r&a&l&oCustom", LegacyText.toLegacy(inheritsItalic, loreStyle, true));
    }

    @Test
    void siblingsInheritParentStyleAndResetsWhenDecorationsTurnOff() {
        MutableComponent root = Component.literal("A").withStyle(Style.EMPTY.withColor(ChatFormatting.RED));
        root.append(Component.literal("B").withStyle(Style.EMPTY.withBold(true)));
        root.append(Component.literal("C").withStyle(Style.EMPTY.withItalic(true)));

        assertEquals("&cA&lB&r&c&oC", LegacyText.toLegacy(root));
    }

    @Test
    void childCanTurnOffInheritedItalic() {
        MutableComponent root = Component.literal("Hi")
                .withStyle(Style.EMPTY.withColor(ChatFormatting.GOLD).withItalic(true));
        root.append(Component.literal("There").withStyle(Style.EMPTY.withItalic(false)));

        assertEquals("&6&oHi&r&6There", LegacyText.toLegacy(root));
    }

    @Test
    void colorChangesReemitActiveDecorations() {
        MutableComponent root = Component.literal("Red")
                .withStyle(Style.EMPTY.withColor(ChatFormatting.RED).withBold(true));
        root.append(Component.literal("Blue").withStyle(Style.EMPTY.withColor(ChatFormatting.BLUE)));

        // Vanilla color codes reset formatting, so bold is emitted again after the new color.
        assertEquals("&c&lRed&9&lBlue", LegacyText.toLegacy(root));
    }

    @Test
    void rgbColorsUseHexCodesWithAlphaMasked() {
        assertEquals("&0", LegacyText.colorCode(0x000000));
        assertEquals("&1", LegacyText.colorCode(0x0000AA));
        assertEquals("&5", LegacyText.colorCode(0xAA00AA));
        assertEquals("&f", LegacyText.colorCode(0xFFFFFF));
        assertEquals("&#123456", LegacyText.colorCode(0x123456));
        assertEquals("&#123456", LegacyText.colorCode(0xFF123456));
        assertEquals("&#ABCDEF", LegacyText.colorCode(0xABCDEF));
        assertEquals("&6", LegacyText.colorCode(ChatFormatting.GOLD));

        Component custom = Component.literal("Teal").withStyle(Style.EMPTY.withColor(0x12ABEF));
        assertEquals("&#12ABEFTeal", LegacyText.toLegacy(custom));
    }
}
