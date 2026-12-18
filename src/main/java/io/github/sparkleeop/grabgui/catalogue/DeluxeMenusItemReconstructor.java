package io.github.sparkleeop.grabgui.catalogue;

import com.google.common.collect.Multimaps;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import io.github.sparkleeop.grabgui.capture.ItemCapture;
import io.github.sparkleeop.grabgui.export.LegacyTextParser;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Unit;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import net.minecraft.world.item.equipment.trim.TrimMaterial;
import net.minecraft.world.item.equipment.trim.TrimPattern;
import net.minecraft.world.level.block.entity.BannerPattern;
import net.minecraft.world.level.block.entity.BannerPatternLayers;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Best-effort reconstruction of a live {@link ItemStack} from a DeluxeMenus YAML item map,
 * mirroring what DeluxeMenus itself would build on a modern server.
 */
public final class DeluxeMenusItemReconstructor {
    private DeluxeMenusItemReconstructor() {
    }

    /**
     * @param yamlItem       parsed YAML item options (must contain {@code material})
     * @param registries     client registry access, or null when no world is loaded
     * @param warnings       collector for translation notes
     * @return reconstructed stack, or null when the item cannot be restored
     */
    public static ItemStack reconstruct(Map<String, Object> yamlItem, HolderLookup.Provider registries, List<String> warnings) {
        if (yamlItem == null) {
            warnings.add("DeluxeMenus item entry was empty.");
            return null;
        }
        Object materialValue = yamlItem.get("material");
        String material = materialValue == null ? "" : String.valueOf(materialValue).trim();
        if (material.isEmpty()) {
            warnings.add("DeluxeMenus item has no material.");
            return null;
        }

        ItemStack stack = createBaseStack(material, warnings);
        if (stack == null) {
            return null;
        }

        int amount = intOption(yamlItem, "amount", 1);
        if (amount < 1) {
            amount = 1;
        }
        if (amount > 99) {
            warnings.add("Amount " + amount + " exceeds the item codec limit; clamped to 99.");
            amount = 99;
        }
        stack.setCount(amount);

        String displayName = stringOption(yamlItem, "display_name", null);
        if (displayName != null && !displayName.isEmpty()) {
            stack.set(DataComponents.CUSTOM_NAME, LegacyTextParser.parse(displayName));
        }

        List<String> loreLines = stringList(yamlItem.get("lore"));
        if (!loreLines.isEmpty()) {
            List<Component> lore = new ArrayList<>(loreLines.size());
            for (String line : loreLines) {
                lore.add(LegacyTextParser.parse(line));
            }
            stack.set(DataComponents.LORE, new ItemLore(lore));
        }

        Integer damage = intOptionOrNull(yamlItem, "damage");
        if (damage != null) {
            if (damage >= 0) {
                stack.set(DataComponents.DAMAGE, damage);
            } else {
                warnings.add("Negative damage value " + damage + " ignored.");
            }
        }

        if (booleanOption(yamlItem, "unbreakable", false)) {
            stack.set(DataComponents.UNBREAKABLE, Unit.INSTANCE);
        }

        applyModelDataComponent(stack, yamlItem.get("model_data_component"), warnings);
        applyIdentifier(stack, yamlItem, "item_model", DataComponents.ITEM_MODEL, warnings);
        applyIdentifier(stack, yamlItem, "tooltip_style", DataComponents.TOOLTIP_STYLE, warnings);

        Boolean glint = booleanOptionOrNull(yamlItem, "enchantment_glint_override");
        if (glint != null) {
            stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, glint);
        }

        String rarity = stringOption(yamlItem, "rarity", null);
        if (rarity != null && !rarity.isBlank()) {
            try {
                stack.set(DataComponents.RARITY, Rarity.valueOf(rarity.trim().toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException exception) {
                warnings.add("Unknown rarity '" + rarity + "' ignored.");
            }
        }

        applyEnchantments(stack, yamlItem.get("enchantments"), registries, warnings);
        applyPotionEffects(stack, yamlItem.get("potion_effects"), registries, warnings);
        applyRgb(stack, yamlItem.get("rgb"), warnings);
        applyBaseColor(stack, yamlItem.get("base_color"), warnings);
        applyBannerMeta(stack, yamlItem.get("banner_meta"), registries, warnings);
        applyTrim(stack, yamlItem, registries, warnings);
        applyTooltipAndFlags(stack, yamlItem, warnings);

        return stack;
    }

    /**
     * Encodes a reconstructed stack (or returns null when reconstruction failed).
     */
    public static JsonObject reconstructRawJson(Map<String, Object> yamlItem, HolderLookup.Provider registries, List<String> warnings) {
        ItemStack stack = reconstruct(yamlItem, registries, warnings);
        if (stack == null) {
            return null;
        }
        return ItemCapture.encodeRawJson(stack, registries, warnings);
    }

    private static ItemStack createBaseStack(String material, List<String> warnings) {
        String lower = material.toLowerCase(Locale.ROOT);

        if (lower.equals("air")) {
            warnings.add("Material AIR has no item to restore (it is an empty DeluxeMenus slot).");
            return null;
        }
        if (lower.equals("water_bottle")) {
            ItemStack stack = new ItemStack(Items.POTION);
            stack.set(DataComponents.POTION_CONTENTS, new PotionContents(Potions.WATER));
            return stack;
        }
        if (lower.startsWith("basehead-")) {
            String texture = material.substring("basehead-".length());
            ItemStack stack = new ItemStack(Items.PLAYER_HEAD);
            if (!texture.isBlank()) {
                GameProfile profile = new GameProfile(UUID.randomUUID(), null,
                        new com.mojang.authlib.properties.PropertyMap(
                                Multimaps.index(List.of(new Property("textures", texture)), property -> "textures")));
                stack.set(DataComponents.PROFILE, ResolvableProfile.createResolved(profile));
            }
            return stack;
        }
        if (lower.startsWith("head-")) {
            String name = material.substring("head-".length());
            ItemStack stack = new ItemStack(Items.PLAYER_HEAD);
            if (name.matches("[A-Za-z0-9_]{1,16}")) {
                stack.set(DataComponents.PROFILE, ResolvableProfile.createUnresolved(name));
            } else {
                warnings.add("Dynamic head material '" + material + "' cannot be restored to a specific player; using a plain player head.");
            }
            return stack;
        }
        if (lower.startsWith("texture-")) {
            String textureId = material.substring("texture-".length());
            String json = "{\"textures\":{\"SKIN\":{\"url\":\"https://textures.minecraft.net/textures/" + textureId + "\"}}}";
            String value = Base64.getEncoder().encodeToString(json.getBytes(StandardCharsets.UTF_8));
            return baseHeadStack(value);
        }
        if (lower.equals("main_hand") || lower.equals("off_hand")
                || lower.equals("armor_helmet") || lower.equals("armor_chestplate")
                || lower.equals("armor_leggings") || lower.equals("armor_boots")) {
            warnings.add("Material '" + material + "' mirrors another player's equipment and cannot be restored.");
            return null;
        }
        if (lower.contains("-") && !lower.contains(":") && !isVanillaStyleMaterial(lower)) {
            warnings.add("Material '" + material + "' is a plugin/custom item that GrabGUI cannot restore; use the JSON export instead.");
            return null;
        }

        Identifier id = Identifier.tryParse(lower);
        if (id == null) {
            id = Identifier.withDefaultNamespace(lower);
        }
        Item item = BuiltInRegistries.ITEM.getValue(id);
        if (item == null) {
            warnings.add("Unknown material '" + material + "'; item cannot be restored.");
            return null;
        }
        return new ItemStack(item);
    }

    private static boolean isVanillaStyleMaterial(String lower) {
        // Materials we generate never contain '-' except in plugin prefixes handled above.
        return false;
    }

    private static ItemStack baseHeadStack(String textureValue) {
        ItemStack stack = new ItemStack(Items.PLAYER_HEAD);
        GameProfile profile = new GameProfile(UUID.randomUUID(), null,
                new com.mojang.authlib.properties.PropertyMap(
                        Multimaps.index(List.of(new Property("textures", textureValue)), property -> "textures")));
        stack.set(DataComponents.PROFILE, ResolvableProfile.createResolved(profile));
        return stack;
    }

    private static void applyModelDataComponent(ItemStack stack, Object value, List<String> warnings) {
        if (!(value instanceof Map<?, ?> map) || map.isEmpty()) {
            return;
        }
        List<Float> floats = new ArrayList<>();
        for (String entry : stringList(map.get("floats"))) {
            try {
                floats.add(Float.parseFloat(entry.trim()));
            } catch (NumberFormatException exception) {
                warnings.add("Invalid model_data_component float '" + entry + "' ignored.");
            }
        }
        List<Boolean> flags = new ArrayList<>();
        for (String entry : stringList(map.get("flags"))) {
            flags.add(Boolean.parseBoolean(entry.trim()));
        }
        List<String> strings = stringList(map.get("strings"));

        List<Integer> colors = new ArrayList<>();
        for (String entry : stringList(map.get("colors"))) {
            Integer rgb = parseRgb(entry);
            if (rgb == null) {
                warnings.add("Invalid model_data_component color '" + entry + "' ignored.");
            } else {
                colors.add(rgb);
            }
        }
        if (!floats.isEmpty() || !flags.isEmpty() || !strings.isEmpty() || !colors.isEmpty()) {
            stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(floats, flags, strings, colors));
        }
    }

    private static void applyIdentifier(ItemStack stack, Map<String, Object> yamlItem, String key,
                                        DataComponentType<Identifier> type, List<String> warnings) {
        String value = stringOption(yamlItem, key, null);
        if (value == null || value.isBlank()) {
            return;
        }
        Identifier id = Identifier.tryParse(value.trim());
        if (id == null) {
            warnings.add("Invalid " + key + " '" + value + "' ignored.");
            return;
        }
        stack.set(type, id);
    }

    private static void applyEnchantments(ItemStack stack, Object value, HolderLookup.Provider registries, List<String> warnings) {
        List<String> entries = stringList(value);
        if (entries.isEmpty()) {
            return;
        }
        boolean storedBook = stack.is(Items.ENCHANTED_BOOK);
        ItemEnchantments.Mutable stored = null;
        if (storedBook) {
            ItemEnchantments existing = stack.getOrDefault(DataComponents.STORED_ENCHANTMENTS, ItemEnchantments.EMPTY);
            stored = new ItemEnchantments.Mutable(existing);
        }

        for (String entry : entries) {
            String[] parts = entry.split(";", 2);
            if (parts.length != 2) {
                warnings.add("Invalid enchantment entry '" + entry + "' ignored.");
                continue;
            }
            int level;
            try {
                level = Integer.parseInt(parts[1].trim());
            } catch (NumberFormatException exception) {
                level = 1;
                warnings.add("Invalid enchantment level in '" + entry + "'; using 1.");
            }
            Holder<Enchantment> holder = lookupHolder(registries, Registries.ENCHANTMENT, parts[0].trim());
            if (holder == null) {
                warnings.add("Unknown enchantment '" + parts[0].trim() + "' ignored.");
                continue;
            }
            if (storedBook) {
                stored.set(holder, level);
            } else {
                stack.enchant(holder, level);
            }
        }

        if (stored != null) {
            stack.set(DataComponents.STORED_ENCHANTMENTS, stored.toImmutable());
        }
    }

    private static void applyPotionEffects(ItemStack stack, Object value, HolderLookup.Provider registries, List<String> warnings) {
        List<String> entries = stringList(value);
        if (entries.isEmpty()) {
            return;
        }
        float scale = stack.getOrDefault(DataComponents.POTION_DURATION_SCALE, 1.0F);

        List<MobEffectInstance> effects = new ArrayList<>();
        for (String entry : entries) {
            String[] parts = entry.split(";", 3);
            if (parts.length != 3) {
                warnings.add("Invalid potion_effects entry '" + entry + "' ignored.");
                continue;
            }
            Holder<MobEffect> holder = lookupHolder(registries, Registries.MOB_EFFECT, parts[0].trim());
            if (holder == null) {
                warnings.add("Unknown potion effect '" + parts[0].trim() + "' ignored.");
                continue;
            }
            int duration;
            int amplifier;
            try {
                duration = Integer.parseInt(parts[1].trim());
                amplifier = Integer.parseInt(parts[2].trim());
            } catch (NumberFormatException exception) {
                warnings.add("Invalid potion_effects entry '" + entry + "' ignored.");
                continue;
            }
            // GrabGUI stores tooltip-scaled durations for tipped arrows/lingering potions; undo
            // the item's vanilla scale so a restored item applies the original duration.
            int restored = duration;
            if (duration > 1 && scale > 0 && scale < 1.0F) {
                restored = Math.max(1, Math.round(duration / scale));
            }
            effects.add(new MobEffectInstance(holder, restored, amplifier));
        }
        if (effects.isEmpty()) {
            return;
        }

        PotionContents existing = stack.get(DataComponents.POTION_CONTENTS);
        PotionContents contents = new PotionContents(
                existing != null ? existing.potion() : java.util.Optional.empty(),
                existing != null ? existing.customColor() : java.util.Optional.empty(),
                effects,
                existing != null ? existing.customName() : java.util.Optional.empty()
        );
        stack.set(DataComponents.POTION_CONTENTS, contents);
    }

    private static void applyRgb(ItemStack stack, Object value, List<String> warnings) {
        if (value == null) {
            // Also support a bare number list form some authors write as a string only; nothing else to do.
            return;
        }
        Integer rgb = parseRgb(value);
        if (rgb == null) {
            warnings.add("Invalid rgb value '" + value + "' ignored.");
            return;
        }

        PotionContents potion = stack.get(DataComponents.POTION_CONTENTS);
        boolean potionItem = potion != null
                || stack.is(Items.POTION) || stack.is(Items.SPLASH_POTION)
                || stack.is(Items.LINGERING_POTION) || stack.is(Items.TIPPED_ARROW);
        if (potionItem) {
            PotionContents base = potion == null ? PotionContents.EMPTY : potion;
            stack.set(DataComponents.POTION_CONTENTS, new PotionContents(
                    base.potion(), java.util.Optional.of(rgb), base.customEffects(), base.customName()));
        } else {
            stack.set(DataComponents.DYED_COLOR, new DyedItemColor(rgb));
        }
    }

    private static void applyBaseColor(ItemStack stack, Object value, List<String> warnings) {
        if (value == null) {
            return;
        }
        String name = String.valueOf(value).trim().toUpperCase(Locale.ROOT);
        try {
            stack.set(DataComponents.BASE_COLOR, DyeColor.valueOf(name));
        } catch (IllegalArgumentException exception) {
            warnings.add("Unknown base_color '" + value + "' ignored.");
        }
    }

    private static void applyBannerMeta(ItemStack stack, Object value, HolderLookup.Provider registries, List<String> warnings) {
        List<String> entries = stringList(value);
        if (entries.isEmpty()) {
            return;
        }
        List<BannerPatternLayers.Layer> layers = new ArrayList<>();
        for (String entry : entries) {
            String[] parts = entry.split(";", 2);
            if (parts.length != 2) {
                warnings.add("Invalid banner_meta entry '" + entry + "' ignored.");
                continue;
            }
            DyeColor color;
            try {
                color = DyeColor.valueOf(parts[0].trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException exception) {
                warnings.add("Unknown banner color '" + parts[0].trim() + "' ignored.");
                continue;
            }
            Holder<BannerPattern> holder = lookupHolder(registries, Registries.BANNER_PATTERN, parts[1].trim());
            if (holder == null) {
                warnings.add("Unknown banner pattern '" + parts[1].trim() + "' ignored.");
                continue;
            }
            layers.add(new BannerPatternLayers.Layer(holder, color));
        }
        if (!layers.isEmpty()) {
            stack.set(DataComponents.BANNER_PATTERNS, new BannerPatternLayers(layers));
        }
    }

    private static void applyTrim(ItemStack stack, Map<String, Object> yamlItem, HolderLookup.Provider registries, List<String> warnings) {
        String material = stringOption(yamlItem, "trim_material", null);
        String pattern = stringOption(yamlItem, "trim_pattern", null);
        if (material == null && pattern == null) {
            return;
        }
        if (material == null || pattern == null) {
            warnings.add("trim_material and trim_pattern must both be set; trim ignored.");
            return;
        }
        Holder<TrimMaterial> materialHolder = lookupHolder(registries, Registries.TRIM_MATERIAL, material);
        Holder<TrimPattern> patternHolder = lookupHolder(registries, Registries.TRIM_PATTERN, pattern);
        if (materialHolder == null || patternHolder == null) {
            warnings.add("Unknown armor trim material/pattern ignored.");
            return;
        }
        stack.set(DataComponents.TRIM, new ArmorTrim(materialHolder, patternHolder));
    }

    private static void applyTooltipAndFlags(ItemStack stack, Map<String, Object> yamlItem, List<String> warnings) {
        TooltipDisplay display = stack.getOrDefault(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT);
        boolean changed = false;

        Boolean hideTooltip = booleanOptionOrNull(yamlItem, "hide_tooltip");
        if (hideTooltip != null) {
            display = new TooltipDisplay(hideTooltip, display.hiddenComponents());
            changed = true;
        }

        for (String flagRaw : stringList(yamlItem.get("item_flags"))) {
            String flag = flagRaw.trim().toUpperCase(Locale.ROOT);
            DataComponentType<?> hidden = hiddenComponentForFlag(flag);
            if (hidden != null) {
                display = display.withHidden(hidden, true);
                changed = true;
            } else if (flag.equals("HIDE_ATTRIBUTES")) {
                // Handled below; included here so it is not reported as unknown.
            } else {
                warnings.add("Unknown item flag '" + flagRaw + "' ignored.");
            }
            if (flag.equals("HIDE_ATTRIBUTES")) {
                stack.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
            }
        }

        // Legacy DeluxeMenus booleans map onto the same hidden components.
        if (booleanOption(yamlItem, "hide_attributes", false)) {
            display = display.withHidden(DataComponents.ATTRIBUTE_MODIFIERS, true);
            stack.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
            changed = true;
        }
        if (booleanOption(yamlItem, "hide_enchantments", false)) {
            display = display.withHidden(DataComponents.ENCHANTMENTS, true);
            changed = true;
        }
        if (booleanOption(yamlItem, "hide_unbreakable", false)) {
            display = display.withHidden(DataComponents.UNBREAKABLE, true);
            changed = true;
        }

        if (changed) {
            stack.set(DataComponents.TOOLTIP_DISPLAY, display);
        }
    }

    private static DataComponentType<?> hiddenComponentForFlag(String flag) {
        return switch (flag) {
            case "HIDE_ENCHANTS" -> DataComponents.ENCHANTMENTS;
            case "HIDE_STORED_ENCHANTS" -> DataComponents.STORED_ENCHANTMENTS;
            case "HIDE_ATTRIBUTES" -> DataComponents.ATTRIBUTE_MODIFIERS;
            case "HIDE_UNBREAKABLE" -> DataComponents.UNBREAKABLE;
            case "HIDE_DESTROYS" -> DataComponents.CAN_BREAK;
            case "HIDE_PLACED_ON" -> DataComponents.CAN_PLACE_ON;
            case "HIDE_DYE" -> DataComponents.DYED_COLOR;
            case "HIDE_ARMOR_TRIM" -> DataComponents.TRIM;
            default -> null;
        };
    }

    private static <T> Holder<T> lookupHolder(HolderLookup.Provider registries, ResourceKey<? extends Registry<? extends T>> registryKey, String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String value = raw.trim();
        Identifier id = Identifier.tryParse(value);
        if (id == null) {
            // Legacy enum-style names such as SHARPNESS or minecraft:sharpness in upper case.
            String lower = value.toLowerCase(Locale.ROOT);
            id = Identifier.tryParse(lower);
            if (id == null) {
                return null;
            }
        }
        ResourceKey<T> key = ResourceKey.create((ResourceKey<Registry<T>>) registryKey, id);
        if (registries != null) {
            try {
                return registries.lookupOrThrow(registryKey).getOrThrow(key);
            } catch (RuntimeException ignored) {
                // Fall through to the built-in registry below where one exists.
            }
        }
        if (registryKey.identifier().equals(Registries.MOB_EFFECT.identifier())) {
            Object holder = BuiltInRegistries.MOB_EFFECT.get((ResourceKey<MobEffect>) key).orElse(null);
            @SuppressWarnings("unchecked")
            Holder<T> typed = (Holder<T>) holder;
            return typed;
        }
        return null;
    }

    public static Integer parseRgb(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.intValue() & 0xFFFFFF;
        }
        String text = String.valueOf(value).trim();
        if (text.isEmpty()) {
            return null;
        }
        if (text.startsWith("#") && text.length() == 7) {
            try {
                return Integer.parseInt(text.substring(1), 16);
            } catch (NumberFormatException exception) {
                return null;
            }
        }
        String[] parts = text.split(",");
        if (parts.length != 3) {
            return null;
        }
        try {
            int red = Integer.parseInt(parts[0].trim());
            int green = Integer.parseInt(parts[1].trim());
            int blue = Integer.parseInt(parts[2].trim());
            if (red < 0 || red > 255 || green < 0 || green > 255 || blue < 0 || blue > 255) {
                return null;
            }
            return (red << 16) | (green << 8) | blue;
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private static String stringOption(Map<String, Object> map, String key, String fallback) {
        Object value = map.get(key);
        return value == null ? fallback : String.valueOf(value);
    }

    private static int intOption(Map<String, Object> map, String key, int fallback) {
        Integer value = intOptionOrNull(map, key);
        return value == null ? fallback : value;
    }

    private static Integer intOptionOrNull(Map<String, Object> map, String key) {
        Object value = map.get(key);
        if (value instanceof Number number) {
            return number.intValue();
        }
        if (value instanceof String text) {
            try {
                return Integer.parseInt(text.trim());
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private static boolean booleanOption(Map<String, Object> map, String key, boolean fallback) {
        Boolean value = booleanOptionOrNull(map, key);
        return value == null ? fallback : value;
    }

    private static Boolean booleanOptionOrNull(Map<String, Object> map, String key) {
        Object value = map.get(key);
        if (value instanceof Boolean bool) {
            return bool;
        }
        if (value instanceof String text) {
            String trimmed = text.trim().toLowerCase(Locale.ROOT);
            if (trimmed.equals("true")) {
                return Boolean.TRUE;
            }
            if (trimmed.equals("false")) {
                return Boolean.FALSE;
            }
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static List<String> stringList(Object value) {
        if (value == null) {
            return List.of();
        }
        if (value instanceof List<?> list) {
            List<String> output = new ArrayList<>(list.size());
            for (Object element : list) {
                if (element != null) {
                    output.add(String.valueOf(element));
                }
            }
            return output;
        }
        return List.of(String.valueOf(value));
    }

}
