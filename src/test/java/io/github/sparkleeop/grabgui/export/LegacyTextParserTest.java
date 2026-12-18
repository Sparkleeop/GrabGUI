package io.github.sparkleeop.grabgui.export;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LegacyTextParserTest {
    @Test
    void namedColorsAndDecorationsRoundTrip() {
        assertEquals("&r&6&lExcalibur", LegacyText.toLegacy(LegacyTextParser.parse("&r&6&lExcalibur"), Style.EMPTY, true));
        assertEquals("&r&7Line one", LegacyText.toLegacy(LegacyTextParser.parse("&r&7Line one"), Style.EMPTY, true));
        assertEquals("&r&a&l&oStyled", LegacyText.toLegacy(LegacyTextParser.parse("&r&a&l&oStyled"), Style.EMPTY, true));
    }

    @Test
    void hexColorsRoundTrip() {
        assertEquals("&r&#12ABEFTeal", LegacyText.toLegacy(LegacyTextParser.parse("&r&#12ABEFTeal"), Style.EMPTY, true));
        // Gold (FFAA00) is emitted as the classic &6 code by LegacyText.
        assertEquals("&r&6Gold", LegacyText.toLegacy(LegacyTextParser.parse("&r&#FFAA00Gold"), Style.EMPTY, true));
    }

    @Test
    void repeatedHexFormatIsAccepted() {
        Component parsed = LegacyTextParser.parse("&r&x&1&2&A&B&E&FTeal");
        assertEquals("&r&#12ABEFTeal", LegacyText.toLegacy(parsed, Style.EMPTY, true));
    }

    @Test
    void resetClearsColorAndDecorations() {
        assertEquals("&r&oItalic&rPlain", LegacyText.toLegacy(LegacyTextParser.parse("&r&oItalic&rPlain"), Style.EMPTY, true));
        assertEquals("&r&cRed&r&nUnder", LegacyText.toLegacy(LegacyTextParser.parse("&r&cRed&r&nUnder"), Style.EMPTY, true));
    }

    @Test
    void sectionSignCodesAreAccepted() {
        assertEquals("&r&6&lGold", LegacyText.toLegacy(LegacyTextParser.parse("§r§6§lGold"), Style.EMPTY, true));
    }

    @Test
    void plainAndAmpersandTextIsPreserved() {
        assertEquals("Fish & Chips", LegacyTextParser.parse("Fish & Chips").getString());
        assertEquals("&rFish & Chips", LegacyText.toLegacy(LegacyTextParser.parse("&rFish & Chips"), Style.EMPTY, true));
        assertEquals("", LegacyTextParser.parse("").getString());
        assertEquals("", LegacyTextParser.parse(null).getString());
        assertEquals("trailing &", LegacyTextParser.parse("trailing &").getString());
        assertEquals("&zunknown", LegacyTextParser.parse("&zunknown").getString());
    }

    @Test
    void parsedComponentsMatchOriginalRendering() {
        MutableComponent original = Component.literal("Hello ")
                .withStyle(Style.EMPTY.withColor(ChatFormatting.GOLD).withBold(true).withItalic(false));
        original.append(Component.literal("there").withStyle(Style.EMPTY.withColor(0x12ABEF).withItalic(false)));
        original.append(Component.literal("!").withStyle(Style.EMPTY.withItalic(false)));

        String legacy = LegacyText.toLegacy(original, Style.EMPTY, true);
        String roundTripped = LegacyText.toLegacy(LegacyTextParser.parse(legacy), Style.EMPTY, true);
        assertEquals("&r&6&lHello &#12ABEF&lthere&6&l!", roundTripped);
        assertEquals("Hello there!", LegacyTextParser.parse(legacy).getString());
    }
}
