package io.github.sparkleeop.grabgui.capture;

import com.google.common.collect.ImmutableMultimap;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import net.minecraft.ChatFormatting;
import net.minecraft.SharedConstants;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.Unit;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.item.component.TooltipDisplay;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Exercises ItemCapture against real Minecraft item stacks and the item-stack JSON codec.
 */
class ItemCaptureIntegrationTest {
    private static HolderLookup.Provider registries;

    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        registries = VanillaRegistries.createWorldLookup();
        for (var pending : BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(registries)) {
            pending.apply();
        }
    }

    @Test
    void plainItemProducesMinimalJsonAndNoDeluxeOptions() {
        List<String> warnings = new ArrayList<>();
        CapturedItem item = ItemCapture.capture(new ItemStack(Items.STONE), registries, warnings);

        assertEquals("minecraft:stone", item.itemId());
        assertEquals(1, item.count());
        assertEquals("STONE", item.material());
        assertEquals("stone", item.keyBase());
        assertTrue(item.deluxeOptions().isEmpty(), "Plain stone should not need DeluxeMenus options: " + item.deluxeOptions());
        assertTrue(warnings.isEmpty(), "Unexpected warnings: " + warnings);

        JsonObject raw = item.rawJson();
        assertEquals("minecraft:stone", raw.get("id").getAsString());
        assertEquals(1, raw.get("count").getAsInt());
        assertFalse(raw.has("components"), "Plain stone should use an empty component patch: " + raw);
    }

    @Test
    void decoratedItemMapsSupportedComponentsToDeluxeMenusOptions() {
        ItemStack stack = new ItemStack(Items.DIAMOND_SWORD, 2);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("Excalibur")
                .withStyle(Style.EMPTY.withColor(ChatFormatting.GOLD).withBold(true).withItalic(false)));
        stack.set(DataComponents.LORE, new ItemLore(List.of(
                Component.literal("Line one").withStyle(ChatFormatting.GRAY),
                Component.literal("Line's two").withStyle(ChatFormatting.RED)
        )));
        stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(
                List.of(1.5F, 2.0F), List.of(true), List.of("blade"), List.of(0xFFAA00)));
        stack.set(DataComponents.DAMAGE, 10);
        stack.set(DataComponents.UNBREAKABLE, Unit.INSTANCE);
        stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, false);
        stack.set(DataComponents.RARITY, Rarity.EPIC);
        stack.set(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT.withHidden(DataComponents.ENCHANTMENTS, true));

        List<String> warnings = new ArrayList<>();
        CapturedItem item = ItemCapture.capture(stack, registries, warnings);

        assertEquals("minecraft:diamond_sword", item.itemId());
        assertEquals(2, item.count());
        assertEquals("DIAMOND_SWORD", item.material());
        assertEquals("diamond_sword", item.keyBase());
        assertTrue(warnings.isEmpty(), "Unexpected warnings: " + warnings);

        Map<String, Object> options = item.deluxeOptions();
        assertEquals(2, options.get("amount"));
        assertEquals("&r&6&lExcalibur", options.get("display_name"));
        // Lore lines inherit vanilla's dark-purple italic default unless they set their own style.
        assertEquals(List.of("&r&7&oLine one", "&r&c&oLine's two"), options.get("lore"));
        assertEquals(10, options.get("damage"));
        assertEquals("false", options.get("enchantment_glint_override"));
        assertEquals("EPIC", options.get("rarity"));
        assertEquals(true, options.get("unbreakable"));
        assertEquals(List.of("HIDE_ENCHANTS"), options.get("item_flags"));

        @SuppressWarnings("unchecked")
        Map<String, Object> modelData = (Map<String, Object>) options.get("model_data_component");
        assertNotNull(modelData);
        assertEquals(List.of("blade"), modelData.get("strings"));
        assertEquals(List.of("1.5", "2.0"), modelData.get("floats"));
        assertEquals(List.of("true"), modelData.get("flags"));
        assertEquals(List.of("255, 170, 0"), modelData.get("colors"));
        assertNull(options.get("rgb"));
        assertNull(options.get("base_color"));
        assertNull(options.get("enchantments"));

        JsonObject raw = item.rawJson();
        assertEquals("minecraft:diamond_sword", raw.get("id").getAsString());
        assertEquals(2, raw.get("count").getAsInt());
        JsonObject components = raw.getAsJsonObject("components");
        assertNotNull(components, "Encoded item must contain the component patch: " + raw);
        // 26.3 component keys are namespaced identifiers.
        assertTrue(components.has("minecraft:custom_name"), components.toString());
        assertTrue(components.has("minecraft:lore"));
        assertTrue(components.has("minecraft:custom_model_data"));
        assertTrue(components.has("minecraft:damage"));
        assertTrue(components.has("minecraft:unbreakable"));
        assertTrue(components.has("minecraft:rarity"));
        assertTrue(components.has("minecraft:enchantment_glint_override"));
        assertTrue(components.has("minecraft:tooltip_display"));
        JsonObject rawModelData = components.getAsJsonObject("minecraft:custom_model_data");
        assertEquals(1, rawModelData.getAsJsonArray("strings").size());
        assertEquals("blade", rawModelData.getAsJsonArray("strings").get(0).getAsString());
        assertEquals(2, rawModelData.getAsJsonArray("floats").size());
    }

    @Test
    void customNameWithoutExplicitItalicGetsVanillaItalicStyle() {
        ItemStack stack = new ItemStack(Items.PAPER);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("Note").withStyle(ChatFormatting.AQUA));
        CapturedItem item = ItemCapture.capture(stack, registries, new ArrayList<>());
        assertEquals("&r&b&oNote", item.deluxeOptions().get("display_name"));
    }

    @Test
    void playerHeadsUseDeluxeMenusHeadPrefixes() {
        ItemStack namedHead = new ItemStack(Items.PLAYER_HEAD);
        namedHead.set(DataComponents.PROFILE, ResolvableProfile.createUnresolved("Notch"));
        CapturedItem named = ItemCapture.capture(namedHead, registries, new ArrayList<>());
        assertEquals("head-Notch", named.material());
        assertEquals("player_head", named.keyBase());

        PropertyMap textures = new PropertyMap(ImmutableMultimap.of("textures", new Property("textures", "dGV4dHVyZQ==")));
        GameProfile profile = new GameProfile(UUID.fromString("069a79f4-44e9-4726-a5be-fca90e38aaf5"), "Notch", textures);
        ItemStack texturedHead = new ItemStack(Items.PLAYER_HEAD);
        texturedHead.set(DataComponents.PROFILE, ResolvableProfile.createResolved(profile));
        CapturedItem textured = ItemCapture.capture(texturedHead, registries, new ArrayList<>());
        assertEquals("basehead-dGV4dHVyZQ==", textured.material());

        ItemStack plainHead = new ItemStack(Items.PLAYER_HEAD);
        CapturedItem plain = ItemCapture.capture(plainHead, registries, new ArrayList<>());
        assertEquals("PLAYER_HEAD", plain.material());
    }

    @Test
    void attributeChangesAreFlaggedOrWarned() {
        ItemStack cleared = new ItemStack(Items.DIAMOND_SWORD);
        cleared.set(DataComponents.ATTRIBUTE_MODIFIERS, net.minecraft.world.item.component.ItemAttributeModifiers.EMPTY);
        List<String> clearedWarnings = new ArrayList<>();
        CapturedItem clearedItem = ItemCapture.capture(cleared, registries, clearedWarnings);
        @SuppressWarnings("unchecked")
        List<String> clearedFlags = (List<String>) clearedItem.deluxeOptions().get("item_flags");
        assertNotNull(clearedFlags);
        assertTrue(clearedFlags.contains("HIDE_ATTRIBUTES"));
        assertTrue(clearedWarnings.isEmpty(), "Clearing attributes should be handled by HIDE_ATTRIBUTES: " + clearedWarnings);

        ItemStack modified = new ItemStack(Items.DIAMOND_SWORD);
        modified.set(DataComponents.ATTRIBUTE_MODIFIERS, new net.minecraft.world.item.component.ItemAttributeModifiers(
                List.of(new net.minecraft.world.item.component.ItemAttributeModifiers.Entry(
                        net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE,
                        new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                                net.minecraft.resources.Identifier.fromNamespaceAndPath("grabgui", "test_bonus"), 5.0,
                                net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE),
                        net.minecraft.world.entity.EquipmentSlotGroup.MAINHAND)
                )));
        List<String> modifiedWarnings = new ArrayList<>();
        CapturedItem modifiedItem = ItemCapture.capture(modified, registries, modifiedWarnings);
        assertFalse(modifiedWarnings.isEmpty(), "Custom attribute modifiers should produce a warning");
        assertTrue(modifiedWarnings.stream().anyMatch(w -> w.contains("attribute modifiers")));
        assertNull(modifiedItem.deluxeOptions().get("item_flags"));
    }

    @Test
    void enchantedItemsUseLegacyNamesAndStoredEnchantmentsAreMerged() {
        var enchantments = registries.lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT);
        var sharpness = enchantments.getOrThrow(net.minecraft.world.item.enchantment.Enchantments.SHARPNESS);
        var unbreaking = enchantments.getOrThrow(net.minecraft.world.item.enchantment.Enchantments.UNBREAKING);

        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
        sword.enchant(sharpness, 5);
        sword.enchant(unbreaking, 3);
        CapturedItem swordItem = ItemCapture.capture(sword, registries, new ArrayList<>());
        assertEquals(List.of("SHARPNESS;5", "UNBREAKING;3"), swordItem.deluxeOptions().get("enchantments"));
        JsonObject swordComponents = swordItem.rawJson().getAsJsonObject("components");
        assertTrue(swordComponents.has("minecraft:enchantments"), swordItem.rawJson().toString());

        ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
        var mutable = new net.minecraft.world.item.enchantment.ItemEnchantments.Mutable(
                net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY);
        mutable.set(sharpness, 4);
        book.set(DataComponents.STORED_ENCHANTMENTS, mutable.toImmutable());
        CapturedItem bookItem = ItemCapture.capture(book, registries, new ArrayList<>());
        assertEquals(List.of("SHARPNESS;4"), bookItem.deluxeOptions().get("enchantments"));
        assertTrue(bookItem.rawJson().getAsJsonObject("components").has("minecraft:stored_enchantments"));
    }

    private static String rgbString(net.minecraft.world.item.alchemy.PotionContents contents) {
        int rgb = contents.getColor() & 0xFFFFFF;
        return ((rgb >> 16) & 0xFF) + ", " + ((rgb >> 8) & 0xFF) + ", " + (rgb & 0xFF);
    }

    @Test
    void potionsMapBaseEffectsColorAndSynthesizedNameWithoutWarnings() {
        var contents = new net.minecraft.world.item.alchemy.PotionContents(
                java.util.Optional.of(net.minecraft.world.item.alchemy.Potions.SWIFTNESS),
                java.util.Optional.of(0xFF0000),
                List.of(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.SPEED, 200, 1)),
                java.util.Optional.empty()
        );
        ItemStack potion = new ItemStack(Items.POTION);
        potion.set(DataComponents.POTION_CONTENTS, contents);
        List<String> warnings = new ArrayList<>();
        CapturedItem item = ItemCapture.capture(potion, registries, warnings);

        assertEquals("POTION", item.material());
        assertEquals("255, 0, 0", item.deluxeOptions().get("rgb"));
        // The custom SPEED effect replaces the base Swiftness effect, leaving one entry.
        assertEquals(List.of("SPEED;200;1"), item.deluxeOptions().get("potion_effects"));
        assertNotNull(item.deluxeOptions().get("display_name"), "Potion name should be synthesized");
        assertTrue(warnings.isEmpty(), "Base potion types must not produce warnings any more: " + warnings);
        assertTrue(item.rawJson().getAsJsonObject("components").has("minecraft:potion_contents"));
    }

    @Test
    void basePotionEffectsColorAndNameAreExportedForAllPotionItems() {
        // Splash potion of Healing: instant health is exported, colour is the vanilla derived one.
        var splashHealing = net.minecraft.world.item.alchemy.PotionContents.createItemStack(
                Items.SPLASH_POTION, net.minecraft.world.item.alchemy.Potions.HEALING);
        List<String> warnings = new ArrayList<>();
        CapturedItem splashHealingItem = ItemCapture.capture(splashHealing, registries, warnings);
        assertEquals("SPLASH_POTION", splashHealingItem.material());
        assertEquals(List.of("INSTANT_HEALTH;1;0"), splashHealingItem.deluxeOptions().get("potion_effects"));
        assertEquals(rgbString(splashHealing.get(DataComponents.POTION_CONTENTS)), splashHealingItem.deluxeOptions().get("rgb"));
        assertNotNull(splashHealingItem.deluxeOptions().get("display_name"));
        assertTrue(warnings.isEmpty(), "Unexpected warnings: " + warnings);

        // Splash potion of Swiftness keeps the full 3600-tick duration.
        ItemStack splashSwiftness = net.minecraft.world.item.alchemy.PotionContents.createItemStack(
                Items.SPLASH_POTION, net.minecraft.world.item.alchemy.Potions.SWIFTNESS);
        CapturedItem splashSwiftnessItem = ItemCapture.capture(splashSwiftness, registries, new ArrayList<>());
        assertEquals(List.of("SPEED;3600;0"), splashSwiftnessItem.deluxeOptions().get("potion_effects"));

        // Lingering potions apply vanilla's 0.25 duration scale (3600 -> 900 ticks).
        ItemStack lingeringSwiftness = net.minecraft.world.item.alchemy.PotionContents.createItemStack(
                Items.LINGERING_POTION, net.minecraft.world.item.alchemy.Potions.SWIFTNESS);
        CapturedItem lingeringItem = ItemCapture.capture(lingeringSwiftness, registries, new ArrayList<>());
        assertEquals("LINGERING_POTION", lingeringItem.material());
        assertEquals(List.of("SPEED;900;0"), lingeringItem.deluxeOptions().get("potion_effects"));
        assertEquals(rgbString(lingeringSwiftness.get(DataComponents.POTION_CONTENTS)), lingeringItem.deluxeOptions().get("rgb"));

        // Tipped arrows apply vanilla's 0.125 duration scale (3600 -> 450 ticks).
        ItemStack arrowSwiftness = net.minecraft.world.item.alchemy.PotionContents.createItemStack(
                Items.TIPPED_ARROW, net.minecraft.world.item.alchemy.Potions.SWIFTNESS);
        CapturedItem arrowItem = ItemCapture.capture(arrowSwiftness, registries, new ArrayList<>());
        assertEquals("TIPPED_ARROW", arrowItem.material());
        assertEquals(List.of("SPEED;450;0"), arrowItem.deluxeOptions().get("potion_effects"));
        assertEquals(rgbString(arrowSwiftness.get(DataComponents.POTION_CONTENTS)), arrowItem.deluxeOptions().get("rgb"));
        assertNotNull(arrowItem.deluxeOptions().get("display_name"));

        // Instant effects clamp to 1 tick after scaling on tipped arrows.
        ItemStack arrowHealing = net.minecraft.world.item.alchemy.PotionContents.createItemStack(
                Items.TIPPED_ARROW, net.minecraft.world.item.alchemy.Potions.HEALING);
        CapturedItem arrowHealingItem = ItemCapture.capture(arrowHealing, registries, new ArrayList<>());
        assertEquals(List.of("INSTANT_HEALTH;1;0"), arrowHealingItem.deluxeOptions().get("potion_effects"));
    }

    @Test
    void baseAndCustomPotionEffectsAreMergedInOrder() {
        ItemStack potion = new ItemStack(Items.POTION);
        var contents = new net.minecraft.world.item.alchemy.PotionContents(
                java.util.Optional.of(net.minecraft.world.item.alchemy.Potions.SWIFTNESS),
                java.util.Optional.empty(),
                List.of(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.REGENERATION, 100, 0)),
                java.util.Optional.empty()
        );
        potion.set(DataComponents.POTION_CONTENTS, contents);
        List<String> warnings = new ArrayList<>();
        CapturedItem item = ItemCapture.capture(potion, registries, warnings);

        assertEquals(List.of("SPEED;3600;0", "REGENERATION;100;0"), item.deluxeOptions().get("potion_effects"));
        assertEquals(rgbString(contents), item.deluxeOptions().get("rgb"));
        assertTrue(warnings.isEmpty(), "Unexpected warnings: " + warnings);
    }

    @Test
    void effectlessBasePotionsStillGetNameAndColorWithoutWarnings() {
        ItemStack water = net.minecraft.world.item.alchemy.PotionContents.createItemStack(
                Items.POTION, net.minecraft.world.item.alchemy.Potions.WATER);
        List<String> warnings = new ArrayList<>();
        CapturedItem waterItem = ItemCapture.capture(water, registries, warnings);
        assertNotNull(waterItem.deluxeOptions().get("display_name"));
        assertNotNull(waterItem.deluxeOptions().get("rgb"));
        assertNull(waterItem.deluxeOptions().get("potion_effects"));
        assertTrue(warnings.isEmpty(), "Unexpected warnings: " + warnings);

        ItemStack awkwardSplash = net.minecraft.world.item.alchemy.PotionContents.createItemStack(
                Items.SPLASH_POTION, net.minecraft.world.item.alchemy.Potions.AWKWARD);
        CapturedItem awkwardItem = ItemCapture.capture(awkwardSplash, registries, new ArrayList<>());
        assertEquals("SPLASH_POTION", awkwardItem.material());
        assertNotNull(awkwardItem.deluxeOptions().get("display_name"));
        assertNull(awkwardItem.deluxeOptions().get("potion_effects"));
    }

    @Test
    void dyeTrimBannerAndTooltipDisplayComponentsAreMapped() {
        ItemStack armor = new ItemStack(Items.LEATHER_CHESTPLATE);
        armor.set(DataComponents.DYED_COLOR, new net.minecraft.world.item.component.DyedItemColor(0x123456));
        armor.set(DataComponents.TRIM, new net.minecraft.world.item.equipment.trim.ArmorTrim(
                registries.lookupOrThrow(net.minecraft.core.registries.Registries.TRIM_MATERIAL)
                        .getOrThrow(net.minecraft.world.item.equipment.trim.TrimMaterials.GOLD),
                registries.lookupOrThrow(net.minecraft.core.registries.Registries.TRIM_PATTERN)
                        .getOrThrow(net.minecraft.world.item.equipment.trim.TrimPatterns.SILENCE)
        ));
        armor.set(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT
                .withHidden(DataComponents.DYED_COLOR, true)
                .withHidden(DataComponents.DAMAGE, true));
        CapturedItem armorItem = ItemCapture.capture(armor, registries, new ArrayList<>());
        assertEquals("18, 52, 86", armorItem.deluxeOptions().get("rgb"));
        assertEquals("minecraft:gold", armorItem.deluxeOptions().get("trim_material"));
        assertEquals("minecraft:silence", armorItem.deluxeOptions().get("trim_pattern"));
        assertEquals(List.of("HIDE_DYE", "HIDE_ADDITIONAL_TOOLTIP"), armorItem.deluxeOptions().get("item_flags"));
        assertNull(armorItem.deluxeOptions().get("hide_tooltip"));

        ItemStack banner = new ItemStack(Items.BANNER.pick(net.minecraft.world.item.DyeColor.WHITE));
        banner.set(DataComponents.BASE_COLOR, net.minecraft.world.item.DyeColor.RED);
        banner.set(DataComponents.BANNER_PATTERNS, new net.minecraft.world.level.block.entity.BannerPatternLayers(List.of(
                new net.minecraft.world.level.block.entity.BannerPatternLayers.Layer(
                        registries.lookupOrThrow(net.minecraft.core.registries.Registries.BANNER_PATTERN)
                                .getOrThrow(net.minecraft.world.level.block.entity.BannerPatterns.STRIPE_TOP),
                        net.minecraft.world.item.DyeColor.WHITE)
        )));
        banner.set(DataComponents.TOOLTIP_DISPLAY, new TooltipDisplay(true,
                TooltipDisplay.DEFAULT.hiddenComponents()));
        CapturedItem bannerItem = ItemCapture.capture(banner, registries, new ArrayList<>());
        assertEquals("RED", bannerItem.deluxeOptions().get("base_color"));
        assertEquals(List.of("WHITE;minecraft:stripe_top"), bannerItem.deluxeOptions().get("banner_meta"));
        assertEquals("true", bannerItem.deluxeOptions().get("hide_tooltip"));
    }
}
