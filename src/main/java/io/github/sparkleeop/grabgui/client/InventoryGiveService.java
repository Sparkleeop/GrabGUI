package io.github.sparkleeop.grabgui.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.DataResult;
import io.github.sparkleeop.grabgui.catalogue.CatalogueEntry;
import io.github.sparkleeop.grabgui.catalogue.CatalogueItem;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Restores catalogue items as live stacks, packs menus into shulker boxes, and encodes
 * {@code /give} commands for servers where the player has permission to use them.
 */
public final class InventoryGiveService {
    private static final Logger LOGGER = LoggerFactory.getLogger("GrabGUI");

    public static final int SHULKER_SLOTS = 27;

    /**
     * Vanilla chat-command packets allow at most 32767 characters; exceeding it breaks the
     * connection (kick). Stay comfortably below that so large shulker gives are split instead.
     */
    public static final int MAX_COMMAND_LENGTH = 30000;

    private InventoryGiveService() {
    }

    /**
     * Decodes a catalogue item's raw JSON back into a live stack.
     */
    public static Optional<ItemStack> decode(CatalogueItem item, HolderLookup.Provider registries, List<String> warnings) {
        JsonObject raw = item.rawJson();
        if (raw == null) {
            warnings.add("Slot " + item.slot() + " (" + item.displayName() + ") could not be restored exactly (no item JSON).");
            return Optional.empty();
        }
        if (registries == null) {
            warnings.add("Slot " + item.slot() + " (" + item.displayName() + ") needs a loaded world/registries to restore.");
            return Optional.empty();
        }
        try {
            var ops = RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE, registries);
            DataResult<ItemStack> result = ItemStack.CODEC.parse(ops, raw);
            ItemStack stack = result.resultOrPartial(message ->
                    warnings.add("Slot " + item.slot() + ": item JSON codec: " + message)).orElse(null);
            if (stack == null || stack.isEmpty()) {
                warnings.add("Slot " + item.slot() + " (" + item.displayName() + ") could not be decoded.");
                return Optional.empty();
            }
            return Optional.of(stack);
        } catch (RuntimeException exception) {
            warnings.add("Slot " + item.slot() + " (" + item.displayName() + ") failed to decode: " + exception.getMessage());
            return Optional.empty();
        }
    }

    /**
     * Packs a whole catalogue menu into shulker box(es), preserving menu slot positions.
     * Menus larger than 27 slots use one box per 27-slot chunk (slots 0-26, 27-53).
     */
    public static List<ItemStack> packMenu(CatalogueEntry entry, HolderLookup.Provider registries, List<String> warnings) {
        List<CatalogueItem> items = new ArrayList<>(entry.items());
        items.sort(Comparator.comparingInt(CatalogueItem::slot));

        Map<Integer, List<ItemStack>> boxesByChunk = new LinkedHashMap<>();
        for (CatalogueItem item : items) {
            decode(item, registries, warnings).ifPresent(stack -> {
                int chunk = item.slot() / SHULKER_SLOTS;
                int inside = item.slot() % SHULKER_SLOTS;
                List<ItemStack> contents = boxesByChunk.computeIfAbsent(chunk, key -> {
                    List<ItemStack> list = new ArrayList<>(SHULKER_SLOTS);
                    for (int i = 0; i < SHULKER_SLOTS; i++) {
                        list.add(ItemStack.EMPTY);
                    }
                    return list;
                });
                contents.set(inside, stack);
            });
        }

        List<ItemStack> boxes = new ArrayList<>();
        int total = boxesByChunk.size();
        int index = 0;
        for (List<ItemStack> contents : boxesByChunk.values()) {
            index++;
            ItemStack shulker = new ItemStack(Items.SHULKER_BOX);
            shulker.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(contents));
            String label = "GrabGUI: " + entry.displayTitle();
            if (total > 1) {
                label += " (" + index + "/" + total + ")";
            }
            shulker.set(DataComponents.CUSTOM_NAME, Component.literal(label));
            boxes.add(shulker);
        }
        return boxes;
    }

    /**
     * Packs a single catalogue item into its own labelled shulker box (item at slot 0).
     */
    public static Optional<ItemStack> packSingleInShulker(CatalogueItem item, HolderLookup.Provider registries, List<String> warnings) {
        return decode(item, registries, warnings).map(stack -> {
            List<ItemStack> contents = new ArrayList<>(SHULKER_SLOTS);
            contents.add(stack);
            for (int i = 1; i < SHULKER_SLOTS; i++) {
                contents.add(ItemStack.EMPTY);
            }
            ItemStack shulker = new ItemStack(Items.SHULKER_BOX);
            shulker.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(contents));
            shulker.set(DataComponents.CUSTOM_NAME, Component.literal("GrabGUI: " + item.displayName()));
            return shulker;
        });
    }

    /**
     * Builds the item argument ({@code minecraft:id[components]}) for an item stack.
     */
    public static String buildItemArgument(ItemStack stack, HolderLookup.Provider registries) {
        String id = stack.typeHolder().getRegisteredName();
        DataComponentPatch patch = stack.getComponentsPatch();
        if (patch == null || patch.isEmpty() || registries == null) {
            return id;
        }

        var ops = RegistryOps.create(NbtOps.INSTANCE, registries);
        Tag encoded = DataComponentPatch.CODEC.encodeStart(ops, patch)
                .getOrThrow(message -> new IllegalStateException("Could not encode item components: " + message));
        if (!(encoded instanceof CompoundTag compound) || compound.isEmpty()) {
            return id;
        }

        List<String> entries = new ArrayList<>();
        for (Map.Entry<String, Tag> entry : compound.entrySet()) {
            String key = entry.getKey();
            Tag value = entry.getValue();
            if (key.startsWith("!")) {
                entries.add("!" + shortComponentKey(key.substring(1)));
            } else {
                entries.add(shortComponentKey(key) + "=" + value);
            }
        }
        entries.sort(String::compareTo);
        return id + "[" + String.join(",", entries) + "]";
    }

    /**
     * Builds a full {@code give @s ...} command (without the leading slash).
     */
    public static String buildGiveCommand(ItemStack stack, HolderLookup.Provider registries) {
        return "give @s " + buildItemArgument(stack, registries) + " " + Math.max(1, stack.getCount());
    }

    private static String shortComponentKey(String key) {
        return key.startsWith("minecraft:") ? key.substring("minecraft:".length()) : key;
    }


    /**
     * Delivers stacks to the local player. On an integrated (singleplayer/LAN-host) server the
     * stacks are inserted into the server-side player inventory directly. Otherwise they are sent
     * as {@code /give} commands, which requires the player to be OP (permission level 2) on the
     * server.
     */
    public static GiveOutcome deliver(net.minecraft.client.Minecraft minecraft, List<ItemStack> stacks) {
        if (minecraft == null || minecraft.player == null || minecraft.level == null) {
            return new GiveOutcome(false, 0, stacks.size(), "NONE", "Join a world before giving catalogue items.");
        }
        if (stacks.isEmpty()) {
            return new GiveOutcome(false, 0, 0, "NONE", "Nothing to give.");
        }

        var integrated = minecraft.getSingleplayerServer();
        if (integrated != null) {
            var serverPlayer = integrated.getPlayerList().getPlayer(minecraft.player.getUUID());
            if (serverPlayer != null) {
                int given = 0;
                int failed = 0;
                for (ItemStack stack : stacks) {
                    try {
                        if (serverPlayer.getInventory().add(stack.copy())) {
                            given++;
                        } else {
                            failed++;
                        }
                    } catch (RuntimeException exception) {
                        LOGGER.warn("Could not add a catalogue stack to the player inventory", exception);
                        failed++;
                    }
                }
                try {
                    serverPlayer.inventoryMenu.broadcastChanges();
                } catch (RuntimeException ignored) {
                    // Inventory sync happens on the next tick regardless.
                }
                if (given == 0) {
                    return new GiveOutcome(false, 0, failed, "DIRECT", "Your inventory is full; free a slot and try again.");
                }
                return new GiveOutcome(true, given, failed, "DIRECT", "");
            }
        }

        var connection = minecraft.getConnection();
        if (connection == null) {
            return new GiveOutcome(false, 0, stacks.size(), "NONE", "Not connected to a server.");
        }

        try {
            var root = connection.getCommands() == null ? null : connection.getCommands().getRoot();
            if (root != null && !root.getChildren().isEmpty() && root.getChild("give") == null) {
                return new GiveOutcome(false, 0, stacks.size(), "NONE",
                        "You need OP (permission to use /give) on this server to give catalogue items.");
            }
        } catch (RuntimeException ignored) {
            // If the client command tree is unavailable, still try sending the commands.
        }

        int given = 0;
        int failed = 0;
        for (ItemStack stack : stacks) {
            List<String> splitWarnings = new ArrayList<>();
            List<ItemStack> toSend = splitForCommand(stack, minecraft.level.registryAccess(), splitWarnings);
            for (String warning : splitWarnings) {
                LOGGER.warn("GrabGUI give: {}", warning);
            }
            if (toSend.isEmpty()) {
                failed++;
                continue;
            }
            for (ItemStack sendStack : toSend) {
                try {
                    String command = buildGiveCommand(sendStack, minecraft.level.registryAccess());
                    if (command.length() > MAX_COMMAND_LENGTH) {
                        LOGGER.warn("Skipping an oversized /give command ({} chars) for {}", command.length(), sendStack.getHoverName().getString());
                        failed++;
                        continue;
                    }
                    connection.sendCommand(command);
                    given++;
                } catch (RuntimeException exception) {
                    LOGGER.warn("Could not send a /give command for a catalogue stack", exception);
                    failed++;
                }
            }
        }
        if (given == 0) {
            return new GiveOutcome(false, 0, failed, "COMMAND",
                    "Could not give the items. Check that you are OP on this server and try again.");
        }
        return new GiveOutcome(true, given, failed, "COMMAND", "");
    }

    public record GiveOutcome(boolean success, int given, int failed, String mode, String message) {
    }


    /**
     * Splits a stack into one or more stacks whose {@code /give} commands fit the packet length
     * limit. Shulker boxes are repacked greedily (contents keep their order); a non-shulker stack
     * that is oversized on its own yields an empty list and a warning.
     */
    public static List<ItemStack> splitForCommand(ItemStack stack, HolderLookup.Provider registries, List<String> warnings) {
        if (stack == null || stack.isEmpty()) {
            return List.of();
        }
        String command;
        try {
            command = buildGiveCommand(stack, registries);
        } catch (RuntimeException exception) {
            warnings.add("Could not encode '" + stack.getHoverName().getString() + "' for /give: " + exception.getMessage());
            return List.of();
        }
        if (command.length() <= MAX_COMMAND_LENGTH) {
            return List.of(stack);
        }

        ItemContainerContents container = stack.get(DataComponents.CONTAINER);
        boolean isShulker = stack.typeHolder().getRegisteredName().endsWith("shulker_box");
        if (container == null || !isShulker) {
            warnings.add("'" + stack.getHoverName().getString() + "' is too large for a single /give command ("
                    + command.length() + " chars) and was skipped.");
            return List.of();
        }

        var withSize = net.minecraft.core.NonNullList.withSize(SHULKER_SLOTS, ItemStack.EMPTY);
        container.copyInto(withSize);
        java.util.List<ItemStack> contents = new ArrayList<>(withSize);

        Component customName = stack.get(DataComponents.CUSTOM_NAME);
        List<ItemStack> boxes = new ArrayList<>();
        List<ItemStack> current = new ArrayList<>();
        for (int i = 0; i < SHULKER_SLOTS; i++) {
            current.add(ItemStack.EMPTY);
        }
        int currentCount = 0;
        for (ItemStack item : contents) {
            if (item.isEmpty()) {
                continue;
            }
            // Try placing the item in the current box at the next sequential slot.
            List<ItemStack> trialContents = new ArrayList<>(current);
            trialContents.set(currentCount, item.copy());
            ItemStack trialBox = buildShulker(trialContents, customName);
            String trialCommand;
            try {
                trialCommand = buildGiveCommand(trialBox, registries);
            } catch (RuntimeException exception) {
                warnings.add("Skipped an item that could not be encoded for /give: " + exception.getMessage());
                continue;
            }
            if (trialCommand.length() <= MAX_COMMAND_LENGTH) {
                current.set(currentCount, item.copy());
                currentCount++;
                continue;
            }
            if (currentCount > 0) {
                boxes.add(buildShulker(current, customName));
                current = new ArrayList<>();
                for (int i = 0; i < SHULKER_SLOTS; i++) {
                    current.add(ItemStack.EMPTY);
                }
                currentCount = 0;
                trialContents = new ArrayList<>(current);
                trialContents.set(0, item.copy());
                trialBox = buildShulker(trialContents, customName);
                try {
                    trialCommand = buildGiveCommand(trialBox, registries);
                } catch (RuntimeException exception) {
                    warnings.add("Skipped an item that could not be encoded for /give: " + exception.getMessage());
                    continue;
                }
                if (trialCommand.length() > MAX_COMMAND_LENGTH) {
                    warnings.add("Skipped '" + item.getHoverName().getString()
                            + "' because even alone it exceeds the /give command size limit.");
                    continue;
                }
                current.set(0, item.copy());
                currentCount = 1;
            } else {
                warnings.add("Skipped '" + item.getHoverName().getString()
                        + "' because even alone it exceeds the /give command size limit.");
            }
        }
        if (currentCount > 0) {
            boxes.add(buildShulker(current, customName));
        }
        if (boxes.size() > 1) {
            warnings.add("Split an oversized shulker into " + boxes.size() + " boxes to fit the /give command size limit.");
        }
        return boxes;
    }

    private static ItemStack buildShulker(List<ItemStack> contents27, Component customName) {
        ItemStack shulker = new ItemStack(Items.SHULKER_BOX);
        shulker.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(contents27));
        if (customName != null) {
            shulker.set(DataComponents.CUSTOM_NAME, customName.copy());
        }
        return shulker;
    }

    /**
     * Parses a raw item JSON string (helper for tests/tools).
     */
    public static JsonObject parseRaw(String json) {
        JsonElement element = JsonParser.parseString(json);
        return element != null && element.isJsonObject() ? element.getAsJsonObject() : null;
    }

}
