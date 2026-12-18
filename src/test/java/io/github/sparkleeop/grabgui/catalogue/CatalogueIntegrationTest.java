package io.github.sparkleeop.grabgui.catalogue;

import com.mojang.brigadier.StringReader;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import io.github.sparkleeop.grabgui.capture.CapturedItem;
import io.github.sparkleeop.grabgui.capture.CapturedMenu;
import io.github.sparkleeop.grabgui.capture.CapturedSlot;
import io.github.sparkleeop.grabgui.client.InventoryGiveService;
import io.github.sparkleeop.grabgui.export.DeluxeMenusExporter;
import io.github.sparkleeop.grabgui.export.JsonExporter;
import io.github.sparkleeop.grabgui.config.GrabGuiConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.SharedConstants;
import net.minecraft.commands.arguments.item.ItemParser;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * End-to-end catalogue tests against real Minecraft registries/codecs: JSON + YAML imports,
 * service merging/recording/deletion, shulker packing, and /give command round-trips.
 */
class CatalogueIntegrationTest {
    private static HolderLookup.Provider registries;

    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        registries = VanillaRegistries.createWorldLookup();
        for (var pending : net.minecraft.core.registries.BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(registries)) {
            pending.apply();
        }
    }

    @TempDir
    Path tempDir;

    private static JsonObject rawStone() {
        return JsonParser.parseString("{\"id\":\"minecraft:stone\",\"count\":1}").getAsJsonObject();
    }

    @Test
    void jsonExportImportsLosslessly() throws IOException {
        CapturedItem swordRaw = CapturedItem.of(
                "minecraft:diamond_sword", 2,
                JsonParser.parseString("{\"id\":\"minecraft:diamond_sword\",\"count\":2,\"components\":{\"minecraft:custom_name\":{\"text\":\"Excalibur\",\"color\":\"gold\",\"bold\":true}}}").getAsJsonObject(),
                "DIAMOND_SWORD", "diamond_sword", Map.of());
        CapturedMenu menu = new CapturedMenu(
                "0.2.0", "26.3", Instant.parse("2026-12-18T14:30:00Z"), "play.example.com", "minecraft:generic_9x3",
                JsonParser.parseString("{\"text\":\"Shop\"}"), "&6Shop", "Shop", 3, 27,
                List.of(CapturedSlot.at(4, swordRaw), CapturedSlot.at(0, CapturedItem.of("minecraft:stone", 1, rawStone(), "STONE", "stone", Map.of()))),
                List.of("a note"));
        Path file = this.tempDir.resolve("shop-20261218-143000.json");
        Files.writeString(file, JsonExporter.exportMenu(menu), StandardCharsets.UTF_8);

        assertTrue(JsonCatalogueImporter.isGrabGuiJson(file));
        CatalogueEntry imported = JsonCatalogueImporter.importFile(file, registries);
        assertEquals(CatalogueEntry.KIND_MENU, imported.kind());
        assertEquals(CatalogueEntry.ORIGIN_JSON_FILE, imported.origin());
        assertEquals("Shop", imported.titlePlain());
        assertEquals("play.example.com", imported.sourceServer());
        assertEquals(3, imported.rows());
        assertEquals(27, imported.size());
        assertEquals(2, imported.items().size());
        assertEquals(0, imported.items().get(0).slot());
        assertEquals(4, imported.items().get(1).slot());
        assertEquals("minecraft:diamond_sword", imported.items().get(1).itemId());
        assertEquals("Excalibur", imported.items().get(1).namePlain());
        assertEquals(swordRaw.rawJson(), imported.items().get(1).rawJson());
        assertEquals(List.of("a note"), imported.warnings());

        // The imported raw JSON decodes back into the named sword.
        List<String> warnings = new ArrayList<>();
        ItemStack decoded = InventoryGiveService.decode(imported.items().get(1), registries, warnings).orElseThrow();
        assertEquals(2, decoded.getCount());
        assertEquals("Excalibur", decoded.getHoverName().getString());
        assertTrue(warnings.isEmpty(), "Unexpected warnings: " + warnings);
    }

    @Test
    void nonGrabGuiJsonIsRejected() throws IOException {
        Path other = this.tempDir.resolve("other.json");
        Files.writeString(other, "{\"hello\": true}", StandardCharsets.UTF_8);
        assertFalse(JsonCatalogueImporter.isGrabGuiJson(other));
    }

    @Test
    void deluxeMenusYamlImportsAndReconstructsItems() throws IOException {
        Map<String, Object> component = new LinkedHashMap<>();
        component.put("strings", List.of("blade"));
        component.put("floats", List.of("1.5", "2.0"));
        component.put("flags", List.of("true"));
        component.put("colors", List.of("255, 170, 0"));

        Map<String, Object> swordOptions = new LinkedHashMap<>();
        swordOptions.put("amount", 2);
        swordOptions.put("display_name", "&r&#FFAA00&lExcalibur");
        swordOptions.put("lore", List.of("&r&7&oLine one", "&r&c&oLine's two"));
        swordOptions.put("damage", 15);
        swordOptions.put("model_data_component", component);
        swordOptions.put("item_model", "minecraft:item/excalibur");
        swordOptions.put("tooltip_style", "minecraft:custom_tooltip");
        swordOptions.put("hide_tooltip", "true");
        swordOptions.put("enchantment_glint_override", "false");
        swordOptions.put("rarity", "EPIC");
        swordOptions.put("unbreakable", true);
        swordOptions.put("enchantments", List.of("SHARPNESS;5", "UNBREAKING;3"));
        swordOptions.put("item_flags", List.of("HIDE_ENCHANTS"));
        swordOptions.put("potion_effects", List.of());

        JsonObject swordRaw = JsonParser.parseString("{\"id\":\"minecraft:diamond_sword\",\"count\":2}").getAsJsonObject();
        CapturedItem sword = new CapturedItem("minecraft:diamond_sword", 2, swordRaw, "DIAMOND_SWORD", "diamond_sword", swordOptions, List.of());

        Map<String, Object> potionOptions = new LinkedHashMap<>();
        potionOptions.put("display_name", "&r&5&oSplash Potion of Healing");
        potionOptions.put("potion_effects", List.of("INSTANT_HEALTH;1;0"));
        potionOptions.put("rgb", "244, 82, 79");
        CapturedItem potion = new CapturedItem("minecraft:splash_potion", 1,
                JsonParser.parseString("{\"id\":\"minecraft:splash_potion\",\"count\":1}").getAsJsonObject(),
                "SPLASH_POTION", "splash_potion", potionOptions, List.of());

        CapturedMenu menu = new CapturedMenu(
                "0.2.0", "26.3", Instant.parse("2026-12-18T14:30:00Z"), "play.example.com", "minecraft:generic_9x3",
                JsonParser.parseString("{\"text\":\"Shop\"}"), "&6Shop", "Shop", 3, 27,
                List.of(CapturedSlot.at(4, sword), CapturedSlot.at(5, potion)), List.of());
        GrabGuiConfig config = new GrabGuiConfig();
        config.normalize();
        Path file = this.tempDir.resolve("shop.yml");
        Files.writeString(file, DeluxeMenusExporter.exportMenu(menu, config, "shop.yml"), StandardCharsets.UTF_8);

        CatalogueEntry imported = YamlCatalogueImporter.importFile(file, registries);
        assertEquals(CatalogueEntry.ORIGIN_YAML_FILE, imported.origin());
        assertEquals("Shop", imported.titlePlain());
        assertEquals(27, imported.size());
        assertEquals(2, imported.items().size());
        assertTrue(imported.warnings().isEmpty(), "Unexpected import warnings: " + imported.warnings());

        CatalogueItem swordItem = imported.items().get(0);
        assertEquals("minecraft:diamond_sword", swordItem.itemId());
        assertEquals("Excalibur", swordItem.namePlain());
        assertNotNull(swordItem.rawJson());
        List<String> swordWarnings = new ArrayList<>();
        ItemStack decodedSword = InventoryGiveService.decode(swordItem, registries, swordWarnings).orElseThrow();
        assertEquals(2, decodedSword.getCount());
        assertEquals("Excalibur", decodedSword.getHoverName().getString());
        assertEquals(15, decodedSword.getOrDefault(DataComponents.DAMAGE, -1));
        assertTrue(decodedSword.has(DataComponents.UNBREAKABLE));
        assertEquals("minecraft:item/excalibur", String.valueOf(decodedSword.get(DataComponents.ITEM_MODEL)));
        assertTrue(swordWarnings.isEmpty(), "Unexpected decode warnings: " + swordWarnings);

        // Potion reconstructed with effects + custom color (no DeluxeMenus base-potion warning path).
        CatalogueItem potionItem = imported.items().get(1);
        assertEquals("minecraft:splash_potion", potionItem.itemId());
        ItemStack decodedPotion = InventoryGiveService.decode(potionItem, registries, new ArrayList<>()).orElseThrow();
        var contents = decodedPotion.get(DataComponents.POTION_CONTENTS);
        assertNotNull(contents);
        assertEquals(1, contents.customEffects().size());
        assertEquals("instant_health", contents.customEffects().get(0).getEffect().unwrapKey().orElseThrow().identifier().getPath());
        assertEquals(0xF4524F, contents.customColor().orElseThrow() & 0xFFFFFF);
    }

    @Test
    void serviceMergesRecordedAndImportedWithoutDuplicatesAndDeletes() throws IOException {
        Path exportDir = Files.createDirectories(this.tempDir.resolve("exports"));
        Path storeFile = this.tempDir.resolve("config").resolve("grabgui-catalogue.json");

        JsonObject raw = rawStone();
        CapturedItem stone = CapturedItem.of("minecraft:stone", 1, raw, "STONE", "stone", Map.of());
        CapturedMenu menu = new CapturedMenu(
                "0.2.0", "26.3", Instant.parse("2026-12-18T14:30:00Z"), "play.example.com", "minecraft:generic_9x1",
                JsonParser.parseString("{\"text\":\"Tiny\"}"), "Tiny", "Tiny", 1, 9,
                List.of(CapturedSlot.at(0, stone)), List.of());
        Path jsonFile = exportDir.resolve("tiny.json");
        Files.writeString(jsonFile, JsonExporter.exportMenu(menu), StandardCharsets.UTF_8);

        CatalogueService service = new CatalogueService(storeFile);
        service.load();
        service.recordMenu(menu, jsonFile);
        service.recordHeldItem(stone, "play.example.com", Instant.parse("2026-12-18T15:00:00Z"));

        CatalogueService.CatalogueContents contents = service.loadMerged(List.of(exportDir), registries);
        // Recorded menu + imported JSON for the same file dedupe to one; held item is second.
        assertEquals(2, contents.entries().size());
        assertEquals(CatalogueEntry.KIND_HELD_ITEM, contents.entries().get(0).kind());
        assertEquals(CatalogueEntry.KIND_MENU, contents.entries().get(1).kind());
        assertEquals(CatalogueEntry.ORIGIN_RECORDED, contents.entries().get(1).origin());
        assertTrue(contents.scanWarnings().isEmpty(), "Unexpected scan warnings: " + contents.scanWarnings());

        // Persisted recorded entries reload in a fresh service.
        CatalogueService reloaded = new CatalogueService(storeFile);
        reloaded.load();
        assertEquals(2, reloaded.recordedEntries().size());

        // Deleting the recorded menu also deletes its export file so it cannot reappear.
        CatalogueEntry recordedMenu = contents.entries().stream()
                .filter(entry -> !entry.isHeldItem()).findFirst().orElseThrow();
        assertTrue(reloaded.delete(recordedMenu));
        assertFalse(Files.exists(jsonFile));
        CatalogueService.CatalogueContents afterDelete = reloaded.loadMerged(List.of(exportDir), registries);
        assertEquals(1, afterDelete.entries().size());
        assertTrue(afterDelete.entries().get(0).isHeldItem());

        // Deleting the held item removes only the recorded entry.
        assertTrue(reloaded.delete(afterDelete.entries().get(0)));
        assertTrue(reloaded.loadMerged(List.of(exportDir), registries).entries().isEmpty());
    }

    @Test
    void menuPacksIntoShulkerBoxesPreservingSlotsAndSplittingAt27() {
        List<CatalogueItem> items = new ArrayList<>();
        items.add(CatalogueItem.at(0, "minecraft:stone", 1, "STONE", null, null, rawStone()));
        items.add(CatalogueItem.at(26, "minecraft:dirt", 64, "DIRT", null, null,
                JsonParser.parseString("{\"id\":\"minecraft:dirt\",\"count\":64}").getAsJsonObject()));
        items.add(CatalogueItem.at(27, "minecraft:sand", 3, "SAND", null, null,
                JsonParser.parseString("{\"id\":\"minecraft:sand\",\"count\":3}").getAsJsonObject()));
        items.add(CatalogueItem.at(53, "minecraft:gravel", 9, "GRAVEL", null, null,
                JsonParser.parseString("{\"id\":\"minecraft:gravel\",\"count\":9}").getAsJsonObject()));
        CatalogueEntry entry = new CatalogueEntry(
                "pack-test", CatalogueEntry.KIND_MENU, "", "Pack Test", null, "server", "minecraft:generic_9x6",
                Instant.parse("2026-12-18T14:30:00Z"), 6, 54, "0.2.0", CatalogueEntry.ORIGIN_RECORDED, null, List.of(), items);

        List<String> warnings = new ArrayList<>();
        List<ItemStack> boxes = InventoryGiveService.packMenu(entry, registries, warnings);
        assertTrue(warnings.isEmpty(), "Unexpected warnings: " + warnings);
        assertEquals(2, boxes.size());
        assertTrue(boxes.get(0).is(Items.SHULKER_BOX));
        assertEquals("GrabGUI: Pack Test (1/2)", boxes.get(0).getHoverName().getString());
        assertEquals("GrabGUI: Pack Test (2/2)", boxes.get(1).getHoverName().getString());

        ItemContainerContents first = boxes.get(0).get(DataComponents.CONTAINER);
        ItemContainerContents second = boxes.get(1).get(DataComponents.CONTAINER);
        assertNotNull(first);
        assertNotNull(second);
        List<ItemStack> firstStacks = first.nonEmptyItemCopyStream().toList();
        List<ItemStack> secondStacks = second.nonEmptyItemCopyStream().toList();
        assertEquals(2, firstStacks.size());
        assertEquals(2, secondStacks.size());
        // Slot positions are preserved inside each box (0 and 26 in box 1; 0 and 26 in box 2).
        assertTrue(firstStacks.stream().anyMatch(stack -> stack.is(Items.STONE)));
        assertTrue(firstStacks.stream().anyMatch(stack -> stack.is(Items.DIRT) && stack.getCount() == 64));
        assertTrue(secondStacks.stream().anyMatch(stack -> stack.is(Items.SAND) && stack.getCount() == 3));
        assertTrue(secondStacks.stream().anyMatch(stack -> stack.is(Items.GRAVEL) && stack.getCount() == 9));
        // Container slot indices verify placement inside each 27-slot box.
        assertTrue(firstAllList(first).get(0).is(Items.STONE));
        assertTrue(firstAllList(first).get(26).is(Items.DIRT));
        assertTrue(firstAllList(second).get(0).is(Items.SAND));
        assertTrue(firstAllList(second).get(26).is(Items.GRAVEL));
    }

    private static List<ItemStack> firstAllList(ItemContainerContents contents) {
        var list = net.minecraft.core.NonNullList.withSize(27, ItemStack.EMPTY);
        contents.copyInto(list);
        return new ArrayList<>(list);
    }

    @Test
    void shulkerBoxGiveCommandRoundTripsThroughItemParser() throws Exception {
        ItemStack sword = new ItemStack(Items.DIAMOND_SWORD);
        sword.set(DataComponents.CUSTOM_NAME, Component.literal("Excalibur")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        sword.enchant(registries.lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                .getOrThrow(net.minecraft.world.item.enchantment.Enchantments.SHARPNESS), 5);

        List<ItemStack> contents = new ArrayList<>();
        contents.add(sword);
        contents.add(new ItemStack(Items.STONE, 64));
        ItemStack shulker = new ItemStack(Items.SHULKER_BOX);
        shulker.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(contents));
        shulker.set(DataComponents.CUSTOM_NAME, Component.literal("GrabGUI: Shop"));

        String command = InventoryGiveService.buildGiveCommand(shulker, registries);
        assertTrue(command.startsWith("give @s minecraft:shulker_box["), command);
        assertTrue(command.endsWith("] 1"), command);

        String argument = command.substring("give @s ".length(), command.length() - 2);
        ItemStack parsed = new ItemParser(registries).parse(new StringReader(argument)).createItemStack(1);
        assertTrue(parsed.is(Items.SHULKER_BOX));
        assertEquals("GrabGUI: Shop", parsed.getHoverName().getString());
        ItemContainerContents restored = parsed.get(DataComponents.CONTAINER);
        assertNotNull(restored);
        List<ItemStack> restoredItems = restored.nonEmptyItemCopyStream().toList();
        assertEquals(2, restoredItems.size());
        ItemStack restoredSword = restoredItems.get(0);
        assertTrue(restoredSword.is(Items.DIAMOND_SWORD));
        assertEquals(1, restoredSword.getCount());
        assertEquals("Excalibur", restoredSword.getHoverName().getString());
        assertEquals(5, restoredSword.getEnchantments().getLevel(
                registries.lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                        .getOrThrow(net.minecraft.world.item.enchantment.Enchantments.SHARPNESS)));
    }

    @Test
    void singleItemGiveCommandRoundTripsAndRemovedComponentsParse() throws Exception {
        ItemStack apple = new ItemStack(Items.APPLE, 3);
        apple.set(DataComponents.CUSTOM_NAME, Component.literal("Snack & Jam"));
        String command = InventoryGiveService.buildGiveCommand(apple, registries);
        String argument = command.substring("give @s ".length(), command.lastIndexOf(' '));
        ItemStack parsed = new ItemParser(registries).parse(new StringReader(argument)).createItemStack(3);
        assertEquals("Snack & Jam", parsed.getHoverName().getString());
        assertEquals(3, parsed.getCount());

        // A removed component (food removed from an apple prototype) encodes as !food and parses back.
        ItemStack noFood = new ItemStack(Items.APPLE);
        noFood.remove(DataComponents.FOOD);
        String removedArgument = InventoryGiveService.buildItemArgument(noFood, registries);
        assertTrue(removedArgument.contains("!food"), removedArgument);
        ItemStack parsedRemoved = new ItemParser(registries).parse(new StringReader(removedArgument)).createItemStack(1);
        assertFalse(parsedRemoved.has(DataComponents.FOOD));
        assertNull(parsedRemoved.get(DataComponents.FOOD));
    }

    @Test
    void heldItemEntryPacksIntoSingleShulker() {
        CatalogueItem item = CatalogueItem.at(0, "minecraft:stone", 5, "STONE", "Stone", null,
                JsonParser.parseString("{\"id\":\"minecraft:stone\",\"count\":5}").getAsJsonObject());
        List<String> warnings = new ArrayList<>();
        ItemStack shulker = InventoryGiveService.packSingleInShulker(item, registries, warnings).orElseThrow();
        assertTrue(warnings.isEmpty());
        assertTrue(shulker.is(Items.SHULKER_BOX));
        assertEquals("GrabGUI: Stone", shulker.getHoverName().getString());
        var contents = shulker.get(DataComponents.CONTAINER);
        assertNotNull(contents);
        List<ItemStack> inside = contents.nonEmptyItemCopyStream().toList();
        assertEquals(1, inside.size());
        assertEquals(5, inside.get(0).getCount());
    }
    @Test
    void yamlOnlyDirectoryImportsIntoFreshService() throws IOException {
        Path exportDir = Files.createDirectories(this.tempDir.resolve("grabgui-exports"));
        // Simulate a menu grabbed with an older version: only the YAML file exists on disk.
        Map<String, Object> options = new LinkedHashMap<>();
        options.put("display_name", "&r&6Shop Stone");
        CapturedItem stone = new CapturedItem("minecraft:stone", 1, rawStone(), "STONE", "stone", options, List.of());
        CapturedMenu menu = new CapturedMenu(
                "0.1.1", "26.3", Instant.parse("2026-12-18T09:00:00Z"), "play.example.com", "minecraft:generic_9x1",
                JsonParser.parseString("{\"text\":\"Old Shop\"}"), "&6Old Shop", "Old Shop", 1, 9,
                List.of(CapturedSlot.at(3, stone)), List.of());
        GrabGuiConfig config = new GrabGuiConfig();
        config.normalize();
        Files.writeString(exportDir.resolve("grabgui-20261218-090000.yml"),
                DeluxeMenusExporter.exportMenu(menu, config, "grabgui-20261218-090000.yml"), StandardCharsets.UTF_8);

        CatalogueService fresh = new CatalogueService(this.tempDir.resolve("config").resolve("grabgui-catalogue.json"));
        fresh.load();
        CatalogueService.CatalogueContents contents = fresh.loadMerged(List.of(exportDir), registries);
        assertEquals(1, contents.entries().size(), "scanWarnings=" + contents.scanWarnings());
        assertEquals(CatalogueEntry.ORIGIN_YAML_FILE, contents.entries().get(0).origin());
        assertEquals("minecraft:stone", contents.entries().get(0).items().get(0).itemId());
    }

    @Test
    void recordedEntriesSurviveFreshServiceLoad() throws IOException {
        Path storeFile = this.tempDir.resolve("config").resolve("grabgui-catalogue.json");
        CapturedItem stone = CapturedItem.of("minecraft:stone", 1, rawStone(), "STONE", "stone", Map.of());
        CapturedMenu menu = new CapturedMenu(
                "0.2.0", "26.3", Instant.parse("2026-12-18T16:00:00Z"), "play.example.com", "minecraft:generic_9x1",
                JsonParser.parseString("{\"text\":\"New Shop\"}"), "New Shop", "New Shop", 1, 9,
                List.of(CapturedSlot.at(0, stone)), List.of());
        CatalogueService first = new CatalogueService(storeFile);
        first.load();
        first.recordMenu(menu, this.tempDir.resolve("exports").resolve("new.yml"));
        first.recordHeldItem(stone, "play.example.com", Instant.parse("2026-12-18T16:05:00Z"));

        CatalogueService second = new CatalogueService(storeFile);
        second.load();
        assertEquals(2, second.recordedEntries().size());
        var merged = second.loadMerged(List.of(this.tempDir.resolve("exports")), registries);
        assertEquals(2, merged.entries().size(), "scanWarnings=" + merged.scanWarnings());
    }
    @Test
    void oversizedShulkerGiveIsSplitUnderCommandLimit() {
        List<ItemStack> contents = new ArrayList<>();
        for (int i = 0; i < 27; i++) {
            ItemStack stone = new ItemStack(Items.STONE);
            stone.set(DataComponents.CUSTOM_NAME, Component.literal("Stone " + i + " " + "x".repeat(2000)));
            contents.add(stone);
        }
        ItemStack shulker = new ItemStack(Items.SHULKER_BOX);
        shulker.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(contents));
        shulker.set(DataComponents.CUSTOM_NAME, Component.literal("GrabGUI: Huge Menu"));

        String fullCommand = InventoryGiveService.buildGiveCommand(shulker, registries);
        assertTrue(fullCommand.length() > 32767, "test setup must exceed the packet limit, was " + fullCommand.length());

        List<String> warnings = new ArrayList<>();
        List<ItemStack> split = InventoryGiveService.splitForCommand(shulker, registries, warnings);
        assertTrue(split.size() > 1, "oversized shulker should split, got " + split.size());
        int restoredItems = 0;
        for (ItemStack box : split) {
            String command = InventoryGiveService.buildGiveCommand(box, registries);
            assertTrue(command.length() <= InventoryGiveService.MAX_COMMAND_LENGTH,
                    "split command too long: " + command.length());
            assertTrue(command.length() <= 32767, "split command exceeds packet limit: " + command.length());
            var container = box.get(DataComponents.CONTAINER);
            assertNotNull(container);
            restoredItems += container.nonEmptyItemCopyStream().toList().size();
        }
        assertEquals(27, restoredItems);
    }

    @Test
    void singleOversizedItemIsSkippedInsteadOfSent() {
        ItemStack huge = new ItemStack(Items.PAPER);
        huge.set(DataComponents.CUSTOM_NAME, Component.literal("x".repeat(40000)));
        List<String> warnings = new ArrayList<>();
        List<ItemStack> split = InventoryGiveService.splitForCommand(huge, registries, warnings);
        assertTrue(split.isEmpty());
        assertFalse(warnings.isEmpty());
        assertTrue(warnings.stream().anyMatch(w -> w.contains("too large")));
    }

    @Test
    void smallStacksPassThroughUnsplitted() {
        ItemStack stone = new ItemStack(Items.STONE, 5);
        List<String> warnings = new ArrayList<>();
        List<ItemStack> split = InventoryGiveService.splitForCommand(stone, registries, warnings);
        assertEquals(1, split.size());
        assertTrue(warnings.isEmpty());
    }
    @Test
    void paperFamilyBrandsUseThe256CharacterLimit() {
        assertFalse(InventoryGiveService.allowsLongCommands("paper"));
        assertFalse(InventoryGiveService.allowsLongCommands("Paper"));
        assertFalse(InventoryGiveService.allowsLongCommands("folia"));
        assertFalse(InventoryGiveService.allowsLongCommands("pufferfish"));
        assertFalse(InventoryGiveService.allowsLongCommands("purpur"));
        assertFalse(InventoryGiveService.allowsLongCommands("velocity"));
        assertFalse(InventoryGiveService.allowsLongCommands(null));
        assertFalse(InventoryGiveService.allowsLongCommands(""));
        assertEquals(InventoryGiveService.PAPER_COMMAND_LIMIT, InventoryGiveService.commandLimitForBrand("paper"));

        assertTrue(InventoryGiveService.allowsLongCommands("vanilla"));
        assertTrue(InventoryGiveService.allowsLongCommands("fabric"));
        assertTrue(InventoryGiveService.allowsLongCommands("spigot"));
        assertEquals(InventoryGiveService.MAX_COMMAND_LENGTH, InventoryGiveService.commandLimitForBrand("vanilla"));
    }

    @Test
    void narrowPlanKeepsEveryCommandWithinPaperLimit() {
        // Simple item fits.
        var stonePlan = InventoryGiveService.narrowPlanForStack(new ItemStack(Items.STONE, 5), registries);
        assertEquals(1, stonePlan.commands().size());
        assertEquals(0, stonePlan.skippedItems());
        for (String command : stonePlan.commands()) {
            assertTrue(command.length() <= 256, command);
        }

        // Shulker with simple contents fits packed in a single short command.
        List<ItemStack> contents = new ArrayList<>();
        contents.add(new ItemStack(Items.STONE, 64));
        contents.add(new ItemStack(Items.TORCH, 16));
        ItemStack shulker = new ItemStack(Items.SHULKER_BOX);
        shulker.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(contents));
        shulker.set(DataComponents.CUSTOM_NAME, Component.literal("GrabGUI: Kit"));
        var plan = InventoryGiveService.narrowPlanForStack(shulker, registries);
        assertTrue(plan.hadContainerContents());
        assertEquals(0, plan.skippedItems());
        assertEquals(1, plan.commands().size());
        for (String command : plan.commands()) {
            assertTrue(command.length() <= 256, command);
        }
        assertTrue(plan.commands().get(0).startsWith("give @s minecraft:shulker_box[container="),
                plan.commands().get(0));

        // Oversized single item is skipped, never sent.
        ItemStack huge = new ItemStack(Items.PAPER);
        huge.set(DataComponents.CUSTOM_NAME, Component.literal("x".repeat(400)));
        var hugePlan = InventoryGiveService.narrowPlanForStack(huge, registries);
        assertTrue(hugePlan.commands().isEmpty());
        assertEquals(1, hugePlan.skippedItems());

        // Decorated item inside a shulker is skipped while simple contents still go through loose.
        List<ItemStack> mixed = new ArrayList<>();
        mixed.add(new ItemStack(Items.STONE));
        ItemStack fancy = new ItemStack(Items.DIAMOND_SWORD);
        fancy.set(DataComponents.CUSTOM_NAME, Component.literal("y".repeat(300)));
        mixed.add(fancy);
        ItemStack mixedShulker = new ItemStack(Items.SHULKER_BOX);
        mixedShulker.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(mixed));
        var mixedPlan = InventoryGiveService.narrowPlanForStack(mixedShulker, registries);
        assertEquals(1, mixedPlan.skippedItems());
        assertEquals(1, mixedPlan.commands().size());
        assertTrue(mixedPlan.commands().get(0).startsWith("give @s minecraft:stone"), mixedPlan.commands().get(0));
        for (String command : mixedPlan.commands()) {
            assertTrue(command.length() <= 256, command);
        }
    }
}
