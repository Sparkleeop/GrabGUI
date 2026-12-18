package io.github.sparkleeop.grabgui.capture;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import com.mojang.authlib.properties.Property;
import com.mojang.serialization.DataResult;
import io.github.sparkleeop.grabgui.export.LegacyText;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import net.minecraft.world.level.block.entity.BannerPatternLayers;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * Translates a live {@link ItemStack} into a {@link CapturedItem}: lossless item JSON plus the
 * DeluxeMenus item options that can be represented for modern Minecraft versions.
 */
public final class ItemCapture {
    private ItemCapture() {
    }

    /**
     * @param source         live item stack (not modified; a copy is used internally)
     * @param registryAccess registry access used by the item codec (normally the client level's)
     * @param warnings       collector for non-fatal translation notes
     */
    public static CapturedItem capture(ItemStack source, HolderLookup.Provider registryAccess, List<String> warnings) {
        if (source == null || source.isEmpty()) {
            throw new IllegalArgumentException("Cannot capture an empty item stack");
        }
        if (warnings == null) {
            throw new IllegalArgumentException("warnings collector must not be null");
        }

        ItemStack stack = source.copy();
        Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id == null) {
            id = Identifier.withDefaultNamespace("stone");
            warnings.add("Item is not registered; using minecraft:stone as fallback.");
        }
        String itemId = id.toString();
        String namespace = id.getNamespace();
        String path = id.getPath();

        JsonObject rawJson = encodeItemJson(stack, registryAccess, warnings);
        String material = resolveMaterial(id, path, stack, warnings);
        String keyBase = keyBase(namespace, path);

        Map<String, Object> options = new LinkedHashMap<>();
        Map<String, Object> customModelData = stack.hasNonDefault(DataComponents.CUSTOM_MODEL_DATA)
                ? customModelData(stack.get(DataComponents.CUSTOM_MODEL_DATA))
                : null;
        if (customModelData != null) {
            options.put("model_data_component", customModelData);
        }

        addDisplayName(stack, options);
        addLore(stack, options);

        if (stack.getCount() != 1) {
            options.put("amount", stack.getCount());
        }

        Integer damage = stack.get(DataComponents.DAMAGE);
        if (damage != null && damage > 0) {
            options.put("damage", damage);
        }

        Identifier itemModel = stack.hasNonDefault(DataComponents.ITEM_MODEL) ? stack.get(DataComponents.ITEM_MODEL) : null;
        if (itemModel != null) {
            options.put("item_model", itemModel.toString());
        }

        Identifier tooltipStyle = stack.hasNonDefault(DataComponents.TOOLTIP_STYLE) ? stack.get(DataComponents.TOOLTIP_STYLE) : null;
        if (tooltipStyle != null) {
            options.put("tooltip_style", tooltipStyle.toString());
        }

        Boolean glintOverride = stack.hasNonDefault(DataComponents.ENCHANTMENT_GLINT_OVERRIDE)
                ? stack.get(DataComponents.ENCHANTMENT_GLINT_OVERRIDE)
                : null;
        if (glintOverride != null) {
            // DeluxeMenus reads these via getString + Boolean.parseBoolean; strings work on every server fork.
            options.put("enchantment_glint_override", glintOverride.toString());
        }

        addRarity(stack, options);

        if (stack.has(DataComponents.UNBREAKABLE)) {
            options.put("unbreakable", true);
        }

        addEnchantments(stack, options);
        addTooltipOptionsAndFlags(stack, options, warnings);
        addTrim(stack, options);

        Integer rgb = resolveRgb(stack);
        if (rgb != null) {
            options.put("rgb", rgbString(rgb));
        }

        DyeColor baseColor = stack.get(DataComponents.BASE_COLOR);
        if (baseColor != null) {
            options.put("base_color", baseColor.name());
        }

        addBannerLayers(stack, options);
        addPotionEffects(stack, options, warnings);

        return new CapturedItem(itemId, stack.getCount(), rawJson, material, keyBase, options, List.copyOf(warnings));
    }

    /**
     * Encodes a stack with Minecraft's item-stack JSON codec (used by catalogue reconstruction too).
     */
    public static JsonObject encodeRawJson(ItemStack stack, HolderLookup.Provider registryAccess, List<String> warnings) {
        return encodeItemJson(stack, registryAccess, warnings);
    }

    private static JsonObject encodeItemJson(ItemStack stack, HolderLookup.Provider registryAccess, List<String> warnings) {
        if (registryAccess != null) {
            try {
                RegistryOps<JsonElement> ops = RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE, registryAccess);
                DataResult<JsonElement> result = ItemStack.CODEC.encodeStart(ops, stack.copy());
                Optional<JsonElement> encoded = result.resultOrPartial(message -> warnings.add("Item JSON codec: " + message));
                if (encoded.isPresent() && encoded.get().isJsonObject()) {
                    return encoded.get().getAsJsonObject();
                }
            } catch (RuntimeException exception) {
                warnings.add("Item JSON codec failed (" + exception.getClass().getSimpleName() + "); wrote a minimal item object.");
            }
        } else {
            warnings.add("No registry access was available; wrote a minimal item JSON object.");
        }

        JsonObject fallback = new JsonObject();
        fallback.addProperty("id", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
        fallback.addProperty("count", stack.getCount());
        return fallback;
    }

    private static void addDisplayName(ItemStack stack, Map<String, Object> options) {
        // Item prototypes in modern Minecraft carry default item_name/item_model components loaded
        // from data packs, so only non-default (explicitly changed) components belong in an export.
        Component customName = stack.hasNonDefault(DataComponents.CUSTOM_NAME) ? stack.get(DataComponents.CUSTOM_NAME) : null;
        Component itemName = stack.hasNonDefault(DataComponents.ITEM_NAME) ? stack.get(DataComponents.ITEM_NAME) : null;
        if (customName == null && itemName == null) {
            // DeluxeMenus cannot set a base potion type, so the material alone would lose names such
            // as "Splash Potion of Healing". Synthesize the displayed potion/arrow name instead.
            if (potionContentsPresent(stack)) {
                String synthesized = LegacyText.toLegacy(stack.getStyledHoverName(), Style.EMPTY, true);
                if (!synthesized.isEmpty()) {
                    options.put("display_name", synthesized);
                }
            }
            return;
        }

        Rarity rarity = stack.getRarity();
        Style parent = Style.EMPTY.withColor(rarity.color());
        Component name;
        if (customName != null) {
            // Vanilla styles custom names with the item's rarity color plus italics.
            parent = parent.withItalic(true);
            name = customName;
        } else {
            name = itemName;
        }

        String legacy = LegacyText.toLegacy(name, parent, true);
        if (!legacy.isEmpty()) {
            options.put("display_name", legacy);
        }
    }

    private static void addLore(ItemStack stack, Map<String, Object> options) {
        ItemLore lore = stack.get(DataComponents.LORE);
        if (lore == null || lore.lines().isEmpty()) {
            return;
        }

        List<String> lines = new ArrayList<>(lore.styledLines().size());
        for (Component line : lore.styledLines()) {
            lines.add(LegacyText.toLegacy(line, Style.EMPTY, true));
        }
        if (!lines.isEmpty()) {
            options.put("lore", lines);
        }
    }

    private static void addRarity(ItemStack stack, Map<String, Object> options) {
        if (!stack.hasNonDefault(DataComponents.RARITY)) {
            return;
        }
        Rarity rarity = stack.get(DataComponents.RARITY);
        if (rarity != null) {
            options.put("rarity", rarity.getSerializedName().toUpperCase(Locale.ROOT));
        }
    }

    private static Map<String, Object> customModelData(CustomModelData data) {
        if (data == null) {
            return null;
        }

        Map<String, Object> component = new LinkedHashMap<>();
        if (!data.strings().isEmpty()) {
            component.put("strings", new ArrayList<>(data.strings()));
        }
        if (!data.floats().isEmpty()) {
            List<String> floats = new ArrayList<>(data.floats().size());
            for (Float value : data.floats()) {
                floats.add(Float.toString(value));
            }
            component.put("floats", floats);
        }
        if (!data.flags().isEmpty()) {
            List<String> flags = new ArrayList<>(data.flags().size());
            for (Boolean value : data.flags()) {
                flags.add(Boolean.toString(value));
            }
            component.put("flags", flags);
        }
        if (!data.colors().isEmpty()) {
            List<String> colors = new ArrayList<>(data.colors().size());
            for (Integer value : data.colors()) {
                colors.add(rgbString(value));
            }
            component.put("colors", colors);
        }
        return component.isEmpty() ? null : component;
    }

    private static void addEnchantments(ItemStack stack, Map<String, Object> options) {
        Map<Identifier, Integer> combined = new TreeMap<>();
        collectEnchantments(stack.get(DataComponents.ENCHANTMENTS), combined);
        collectEnchantments(stack.get(DataComponents.STORED_ENCHANTMENTS), combined);
        if (combined.isEmpty()) {
            return;
        }

        List<String> lines = new ArrayList<>(combined.size());
        for (Map.Entry<Identifier, Integer> entry : combined.entrySet()) {
            lines.add(deluxeRegistryName(entry.getKey()) + ";" + entry.getValue());
        }
        options.put("enchantments", lines);
    }

    private static void collectEnchantments(ItemEnchantments enchantments, Map<Identifier, Integer> output) {
        if (enchantments == null || enchantments.isEmpty()) {
            return;
        }
        for (var entry : enchantments.entrySet()) {
            Holder<Enchantment> holder = entry.getKey();
            Identifier id = holder.unwrapKey().map(key -> key.identifier()).orElse(null);
            if (id != null && entry.getIntValue() > 0) {
                output.put(id, entry.getIntValue());
            }
        }
    }

    private static void addTooltipOptionsAndFlags(ItemStack stack, Map<String, Object> options, List<String> warnings) {
        LinkedHashSet<String> flags = new LinkedHashSet<>();

        TooltipDisplay display = stack.get(DataComponents.TOOLTIP_DISPLAY);
        if (display != null) {
            if (display.hideTooltip()) {
                options.put("hide_tooltip", "true");
            }
            for (DataComponentType<?> hidden : display.hiddenComponents()) {
                flags.add(flagForHiddenComponent(hidden));
            }
        }

        // DeluxeMenus can only clear attributes (via HIDE_ATTRIBUTES); it cannot apply arbitrary modifiers.
        if (stack.hasNonDefault(DataComponents.ATTRIBUTE_MODIFIERS)) {
            ItemAttributeModifiers current = stack.get(DataComponents.ATTRIBUTE_MODIFIERS);
            ItemAttributeModifiers prototype = stack.getPrototype().get(DataComponents.ATTRIBUTE_MODIFIERS);
            if (current == null || current.modifiers().isEmpty()) {
                flags.add("HIDE_ATTRIBUTES");
            } else if (!current.equals(prototype)) {
                warnings.add("Custom attribute modifiers cannot be expressed in DeluxeMenus; attribute tooltip may differ.");
            }
        }

        if (!flags.isEmpty()) {
            options.put("item_flags", new ArrayList<>(flags));
        }
    }

    private static String flagForHiddenComponent(DataComponentType<?> type) {
        if (type == DataComponents.ENCHANTMENTS) {
            return "HIDE_ENCHANTS";
        }
        if (type == DataComponents.STORED_ENCHANTMENTS) {
            return "HIDE_STORED_ENCHANTS";
        }
        if (type == DataComponents.ATTRIBUTE_MODIFIERS) {
            return "HIDE_ATTRIBUTES";
        }
        if (type == DataComponents.UNBREAKABLE) {
            return "HIDE_UNBREAKABLE";
        }
        if (type == DataComponents.CAN_BREAK) {
            return "HIDE_DESTROYS";
        }
        if (type == DataComponents.CAN_PLACE_ON) {
            return "HIDE_PLACED_ON";
        }
        if (type == DataComponents.DYED_COLOR) {
            return "HIDE_DYE";
        }
        if (type == DataComponents.TRIM) {
            return "HIDE_ARMOR_TRIM";
        }
        return "HIDE_ADDITIONAL_TOOLTIP";
    }

    private static void addTrim(ItemStack stack, Map<String, Object> options) {
        ArmorTrim trim = stack.get(DataComponents.TRIM);
        if (trim == null) {
            return;
        }

        String material = trim.material().unwrapKey().map(key -> key.identifier().toString()).orElse(null);
        String pattern = trim.pattern().unwrapKey().map(key -> key.identifier().toString()).orElse(null);
        if (material != null && pattern != null) {
            options.put("trim_material", material);
            options.put("trim_pattern", pattern);
        }
    }

    private static Integer resolveRgb(ItemStack stack) {
        Integer rgb = null;
        DyedItemColor dyed = stack.get(DataComponents.DYED_COLOR);
        if (dyed != null) {
            rgb = dyed.rgb() & 0xFFFFFF;
        }

        PotionContents potion = stack.get(DataComponents.POTION_CONTENTS);
        if (potionContentsPresent(potion)) {
            // Custom colour when present, otherwise the vanilla effect-derived potion colour.
            rgb = potion.getColor() & 0xFFFFFF;
        }
        return rgb;
    }

    private static boolean potionContentsPresent(ItemStack stack) {
        return potionContentsPresent(stack.get(DataComponents.POTION_CONTENTS));
    }

    private static boolean potionContentsPresent(PotionContents potion) {
        return potion != null
                && (potion.potion().isPresent() || potion.customColor().isPresent() || !potion.customEffects().isEmpty());
    }

    private static void addBannerLayers(ItemStack stack, Map<String, Object> options) {
        BannerPatternLayers layers = stack.get(DataComponents.BANNER_PATTERNS);
        if (layers == null || layers.layers().isEmpty()) {
            return;
        }

        List<String> entries = new ArrayList<>();
        for (BannerPatternLayers.Layer layer : layers.layers()) {
            Identifier pattern = layer.pattern().unwrapKey().map(key -> key.identifier()).orElse(null);
            if (pattern != null) {
                entries.add(layer.color().name() + ";" + pattern);
            }
        }
        if (!entries.isEmpty()) {
            options.put("banner_meta", entries);
        }
    }

    private static void addPotionEffects(ItemStack stack, Map<String, Object> options, List<String> warnings) {
        PotionContents potion = stack.get(DataComponents.POTION_CONTENTS);
        if (potion == null) {
            return;
        }

        // DeluxeMenus has no base-potion-type option. Translate the base potion's effects (plus
        // custom effects) into potion_effects so the exported item shows and applies the right
        // effects. Tipped arrows and lingering potions apply vanilla's duration scale.
        float durationScale = stack.getOrDefault(DataComponents.POTION_DURATION_SCALE, 1.0F);
        LinkedHashMap<Identifier, MobEffectInstance> merged = new LinkedHashMap<>();
        boolean[] skippedUnknown = {false};
        potion.forEachEffect(effect -> {
            Holder<MobEffect> holder = effect.getEffect();
            Identifier id = holder.unwrapKey().map(key -> key.identifier()).orElse(null);
            if (id == null) {
                skippedUnknown[0] = true;
            } else {
                // Custom effects appear after base effects and override duplicate effect types.
                merged.put(id, effect);
            }
        }, durationScale);

        if (skippedUnknown[0]) {
            warnings.add("Skipped a potion effect without a registry id.");
        }
        if (merged.isEmpty()) {
            return;
        }

        List<String> effects = new ArrayList<>(merged.size());
        for (Map.Entry<Identifier, MobEffectInstance> entry : merged.entrySet()) {
            MobEffectInstance effect = entry.getValue();
            effects.add(deluxeRegistryName(entry.getKey()) + ";" + effect.getDuration() + ";" + effect.getAmplifier());
        }
        options.put("potion_effects", effects);
    }

    private static String resolveMaterial(Identifier id, String path, ItemStack stack, List<String> warnings) {
        if (!"minecraft".equals(id.getNamespace())) {
            warnings.add("DeluxeMenus cannot create custom item '" + id + "'; material fallback STONE was used. Use JSON format for exact items.");
            return "STONE";
        }
        if ("player_head".equals(path)) {
            return playerHeadMaterial(stack);
        }
        return path.toUpperCase(Locale.ROOT);
    }

    private static String playerHeadMaterial(ItemStack stack) {
        ResolvableProfile profile = stack.get(DataComponents.PROFILE);
        if (profile == null) {
            return "PLAYER_HEAD";
        }

        GameProfile gameProfile = profile.partialProfile();
        for (Property property : gameProfile.properties().get("textures")) {
            if ("textures".equals(property.name()) && property.value() != null && !property.value().isBlank()) {
                return "basehead-" + property.value();
            }
        }

        String name = gameProfile.name();
        if (name != null && !name.isBlank() && name.matches("[A-Za-z0-9_]{1,16}")) {
            return "head-" + name;
        }
        return "PLAYER_HEAD";
    }

    /**
     * DeluxeMenus accepts legacy enum names for vanilla registry entries and namespaced ids for custom ones.
     */
    private static String deluxeRegistryName(Identifier id) {
        if ("minecraft".equals(id.getNamespace())) {
            return id.getPath().toUpperCase(Locale.ROOT);
        }
        return id.toString();
    }

    private static String keyBase(String namespace, String path) {
        String safePath = path.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]", "_");
        if (safePath.isEmpty()) {
            safePath = "item";
        }
        if ("minecraft".equals(namespace)) {
            return safePath;
        }
        String safeNamespace = namespace.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]", "_");
        return (safeNamespace.isEmpty() ? "mod" : safeNamespace) + "_" + safePath;
    }

    private static String rgbString(int rgb) {
        int red = (rgb >> 16) & 0xFF;
        int green = (rgb >> 8) & 0xFF;
        int blue = rgb & 0xFF;
        return red + ", " + green + ", " + blue;
    }
}
