<p align="center">
  <img src="src/main/resources/assets/grabgui/icon.png" width="128" alt="GrabGUI logo" />
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Minecraft-26.3-62A63B?style=for-the-badge&logo=minecraft&logoColor=white" />
  <img src="https://img.shields.io/badge/Loader-Fabric-DDBB77?style=for-the-badge" />
  <img src="https://img.shields.io/badge/Environment-Client--Side-blue?style=for-the-badge" />
  <img src="https://img.shields.io/badge/License-MIT-purple?style=for-the-badge" />
</p>

<p align="center">
  <b>Capture Minecraft server GUIs. Export menus. Preserve items.</b>
</p>

<p align="center">
  A client-side Fabric mod that captures server menus and held items, exporting them as DeluxeMenus YAML or lossless JSON.
  No server-side installation required.
</p>

# GrabGUI

A client-side Fabric mod for **Minecraft 26.3** that captures server GUIs and held items and exports them as **DeluxeMenus YAML** or **JSON**.

GrabGUI reads only what the server already sends to your client. No server-side plugin or mod is required.

## Features

- **Grab GUI** (`F6` by default): captures the container GUI currently open (for example a DeluxeMenus menu or a chest GUI) and writes it to a timestamped export file.
- **Grab Held Item** (`F7` by default): copies only the item in your main hand to the clipboard as a ready-to-paste DeluxeMenus item entry or as a JSON item object. No file is written.
- **Open Settings** (`F8` by default): in-game settings screen for switching export format and editing the other options.
- **Saved Menus Catalogue**: every grabbed menu and held item is recorded, and existing `grabgui-exports/` JSON/DeluxeMenus YAML files are listed too. Give a whole menu packed into shulker box(es), or give single items, on any server where you are OP (see [Saved menus catalogue](#saved-menus-catalogue)).
- **Two export formats**, selected in-game or in `config/grabgui.json`:
  - `DELUXEMENUS`: a `.yml` file compatible with DeluxeMenus menus, plus copy-to-clipboard.
  - `JSON`: a pretty-printed `.json` document with every item preserved losslessly using Minecraft's item-stack JSON codec.
- All keybinds can be changed in **Options → Controls → Key Binds → GrabGUI**.

> GrabGUI only works while you are connected to a world/server. Capturing your own player inventory is intentionally rejected; open a chest/server GUI first.

## Requirements

| Component | Version |
| --- | --- |
| Minecraft | 26.3 |
| Fabric Loader | 0.20.1 or newer |
| Fabric API | 0.170.0+26.3 (any 26.3 build) |
| Java | 25 |

## Installation

1. Install Fabric Loader for Minecraft 26.3.
2. Put [Fabric API](https://modrinth.com/mod/fabric-api) and `grabgui-1.0.0.jar` into your `mods` folder.
3. Launch the game. GrabGUI is client-only (`environment: client`).

## Using GrabGUI

### Grabbing a GUI

1. Join a server (or a singleplayer world) and open the GUI you want to export.
2. Press **Grab GUI** (`F6` by default).
3. GrabGUI copies the top container inventory to a file in `grabgui-exports/` and, if enabled, also puts the whole export on your clipboard. Success and error messages appear on the action bar and in chat.

The player inventory rows at the bottom of a container are not part of the export, and neither is the item carried on your cursor. The menu title, menu size, every occupied top-container slot, and positions (slot, row, column) are recorded.

### Grabbing the held item

Hold an item in your main hand and press **Grab Held Item** (`F7` by default). This works in game and while a screen is open.

- In **DeluxeMenus** mode, the clipboard receives an indented YAML snippet for the `items:` section, with `slot: 0` as a placeholder.
- In **JSON** mode, the clipboard receives the item's JSON object (`id`, `count`, and its component patch).

### Saved menus catalogue

Press **F8** to open Settings, then **Catalogue** to open the saved-menus catalogue.

- The left pane lists saved menus and held items (newest first) with title, capture time, item count and origin. Use the mouse wheel to scroll.
- The right pane previews the selected entry's items. Each item row has **Give** (give just that item) and **Shulker** (give just that item inside its own shulker box).
- **Give in Shulker** packs the whole menu into one or more named shulker boxes (`GrabGUI: <menu title>`), preserving menu slot positions in 27-slot chunks. Menus over 27 slots use multiple boxes.
- **Delete** removes the catalogue entry and, for file-backed entries, deletes the source export file so it does not reappear. **Refresh** rescans the export folders.
- **Back** returns to Settings (unsaved settings edits are kept).

**How giving works**

- Grabbed menus and held items are recorded with full item data in `config/grabgui-catalogue.json`, so catalogue entries restore exactly even when the export format is DeluxeMenus YAML. Existing files in your output folder (and the default `grabgui-exports/` folder) are also imported: JSON exports restore losslessly, DeluxeMenus YAML exports are reconstructed on a best-effort basis (plugin/custom materials and dynamic heads cannot be restored).
- In singleplayer (or when you host the integrated server), items are inserted directly into your server-side inventory.
- On a remote server, GrabGUI sends real `/give` commands, which require you to be OP there (permission level 2). If `/give` is not available to you, GrabGUI tells you instead of pretending to work. Make sure you have a free inventory slot for each shulker box.
- Oversized menus are split automatically: Minecraft chat commands are capped at 32,767 characters, so a large shulker give that would exceed the limit is sent as several smaller shulker boxes instead of kicking you. A single item that is oversized on its own is skipped with a warning.
- **Paper servers:** Paper-family servers (Paper, Folia, Pufferfish, Purpur) limit player commands to 256 characters by default (`paper.maxChatCommandInputSize`), and longer commands disconnect you. GrabGUI detects the server brand and then only sends short commands: small menus still arrive packed inside the shulker when the packed command fits, larger ones arrive as loose items that fit individually (with skipped items reported), never causing a disconnect. To allow full shulker giving on Paper, restart the server with `-Dpaper.maxChatCommandInputSize=32767` in its startup flags.

### DeluxeMenus setup

A generated menu file is a complete DeluxeMenus menu, not a fragment. For a file named `grabgui-20261218-143000.yml`:

1. Copy it to `plugins/DeluxeMenus/gui_menus/`.
2. Register it in `plugins/DeluxeMenus/config.yml`:

   ```yml
   gui_menus:
     grabgui:
       file: grabgui-20261218-143000.yml
   ```

3. Run `/dm reload`. Open the menu with `/grabgui` (registered because `register_command: true` is included by default) or `/dm open grabgui`.

Each export includes these setup steps in its comment header, using your configured menu name, file name and command.

DeluxeMenus exports are visual templates. GrabGUI does not invent `left_click_commands`, requirements, or other behaviour that cannot be observed from the client; add those yourself after importing.

### JSON output

The JSON format is intended for tooling, backups and lossless round-tripping. Menu exports look like this:

```json
{
  "schema": "grabgui.menu",
  "schema_version": 1,
  "generator": { "name": "GrabGUI", "version": "1.0.0" },
  "captured_at": "2026-12-18T14:30:00Z",
  "minecraft_version": "26.3",
  "source": { "server": "play.example.com", "menu_type": "minecraft:generic_9x3" },
  "menu": {
    "title": { "text": "Server Shop", "color": "gold" },
    "title_legacy": "&6Server Shop",
    "title_plain": "Server Shop",
    "rows": 3,
    "size": 27,
    "occupied_slots": 2,
    "empty_slots": 25,
    "items": [
      {
        "slot": 0,
        "row": 0,
        "column": 0,
        "item": {
          "id": "minecraft:player_head",
          "count": 1,
          "components": {
            "minecraft:profile": { "...": "..." }
          }
        }
      }
    ]
  },
  "warnings": []
}
```

- `menu.title` is the Minecraft text-component JSON of the screen title.
- Every `item` object is Minecraft's own item-stack JSON encoding (`id`, `count`, `components`). Component keys in 26.3 are namespaced, for example `minecraft:custom_name` and `minecraft:custom_model_data`.
- `occupied_slots` is the number of entries in `items`; `empty_slots` is `size - occupied_slots`.
- `warnings` lists non-fatal translation notes (for example unsupported custom attributes on a DeluxeMenus export).
- Item JSON copied by **Grab Held Item** is exactly the inner `item` object.

## Configuration

Settings live in `config/grabgui.json` and can be edited there or through the in-game settings screen (`F8`). Missing files are created with defaults on first launch. A corrupt file is left untouched and defaults are used for that session.

```json
{
  "exportFormat": "DELUXEMENUS",
  "outputDirectory": "grabgui-exports",
  "copyGuiExportToClipboard": true,
  "menuName": "grabgui",
  "openCommand": "grabgui",
  "registerCommand": true,
  "forceLongCommands": false
}
```

| Key | Default | Description |
| --- | --- | --- |
| `exportFormat` | `DELUXEMENUS` | `DELUXEMENUS` produces `.yml`; `JSON` produces `.json`. Also accepts `YAML`, `YML` and `JSON` case-insensitively. Applies to both GUI grabs and Grab Held Item. |
| `outputDirectory` | `grabgui-exports` | Folder for GUI export files. Relative paths resolve against the Minecraft game directory; absolute paths are used as-is. |
| `copyGuiExportToClipboard` | `true` | Copies the full GUI export (including instructions) to the clipboard after saving. Grab Held Item always copies to the clipboard. |
| `menuName` | `grabgui` | Used for generated file names, the DeluxeMenus `gui_menus` key shown in the header, and `menu_title` fallback. Normalized to lowercase letters, digits, `_` and `-`. |
| `openCommand` | `grabgui` | DeluxeMenus `open_command` value (without slash). A leading `/` is stripped and the value is normalized. |
| `registerCommand` | `true` | When true, DeluxeMenus files include `register_command: true` so the open command is registered. |
| `forceLongCommands` | `false` | Treat the server as allowing long player commands (packed shulker giving in one command per box, split at 30,000 chars). Enable **only** after raising your Paper-family server's limit, e.g. restarting with `-Dpaper.maxChatCommandInputSize=32767`; otherwise long commands may disconnect you. The client cannot detect the raised limit from the server brand alone. |

Recorded catalogue entries (full item snapshots) are stored separately in `config/grabgui-catalogue.json`; delete that file to clear recorded history. Export files in the output folder remain listed in the catalogue until deleted from there as well.

### File naming

GUI exports are written as `<menuName>-<yyyyMMdd-HHmmss>.<ext>` using UTC time. If that name already exists, `-2`, `-3`, and so on are appended. Grab Held Item does not write a file.

## DeluxeMenus compatibility

GrabGUI targets modern DeluxeMenus (1.14.x line on current Paper, including Minecraft 26.3) and emits the option names that DeluxeMenus currently reads.

| Captured item data | DeluxeMenus output |
| --- | --- |
| Vanilla item id | `material` (upper-case Bukkit material name; all 26.3 vanilla item ids map to valid materials) |
| Player head profile | `material: basehead-<texture value>`, then `head-<name>`, then `PLAYER_HEAD` |
| Stack count (when > 1) | `amount` |
| `custom_name` / non-default `item_name` | `display_name` with rarity colour and italic defaults applied, using `&` codes and `&#RRGGBB` |
| `lore` | `lore` lines using `&` codes; each line starts with `&r` so vanilla lore styling does not depend on DeluxeMenus' `suppress_default_italics` setting |
| `damage` | `damage` |
| `custom_model_data` | `model_data_component` (`strings`, `floats`, `flags`, `colors`) |
| Non-default `item_model` / `tooltip_style` | `item_model` / `tooltip_style` |
| `tooltip_display` | `hide_tooltip`, plus `item_flags` (`HIDE_ENCHANTS`, `HIDE_STORED_ENCHANTS`, `HIDE_ATTRIBUTES`, `HIDE_UNBREAKABLE`, `HIDE_DESTROYS`, `HIDE_PLACED_ON`, `HIDE_DYE`, `HIDE_ARMOR_TRIM`, or `HIDE_ADDITIONAL_TOOLTIP` for other hidden components) |
| Cleared attribute modifiers | `item_flags: [HIDE_ATTRIBUTES]` |
| `enchantment_glint_override` | `enchantment_glint_override` (as the string `"true"`/`"false"`) |
| Non-default `rarity` | `rarity` |
| `unbreakable` | `unbreakable: true` |
| `enchantments` + `stored_enchantments` | `enchantments` as `NAME;level` (vanilla entries use legacy names such as `SHARPNESS;5`; custom namespaced entries use their full id) |
| `trim` | `trim_material` and `trim_pattern` (namespaced ids) |
| Potion contents (base potion effects + custom effects) | `potion_effects` entries `<effect>;<duration ticks>;<amplifier>`; custom effects override duplicate effect types, and vanilla duration scaling is applied (splash ×1, lingering ×0.25, tipped arrow ×0.125) |
| Potion custom colour / derived potion tint / `dyed_color` | `rgb: "r, g, b"` |
| Potion / tipped-arrow name when no custom name is set | `display_name` synthesized from the displayed item name (for example `Splash Potion of Healing`) so the name survives even though DeluxeMenus has no base-potion option |
| `base_color` | `base_color` |
| `banner_patterns` | `banner_meta` entries `<COLOR>;<namespaced pattern id>` |

Each YAML item is stored under `slot_<n>_<item>` inside `items:`.

### What DeluxeMenus cannot represent

The DeluxeMenus format is limited by what the plugin accepts. GrabGUI keeps these in the **JSON** export and, where relevant, notes them in the export warnings/header:

- Arbitrary `custom_data` / NBT (plugin item ids, internal metadata, etc.). Modern DeluxeMenus no longer applies `nbt_*` item options.
- Custom attribute modifier values (cleared or hidden attributes can be approximated with `HIDE_ATTRIBUTES`).
- A true base potion type (DeluxeMenus has no option for it). GrabGUI translates the base potion's effects into `potion_effects`, its colour/tint into `rgb`, and its name into `display_name`. Effect-less base potions (water, awkward, mundane, thick) are approximated by name and colour; the underlying base type is not set.
- Food, consumable, tool, weapon, equippable, cooldown, container contents, fireworks, map, book and other gameplay components.
- Non-`minecraft` item ids: DeluxeMenus cannot create them, so `material` falls back to `STONE` with a warning. Use JSON for exact data.
- Player inventory rows, cursor/carried items, and click actions/requirements (the client cannot observe them).

### Layout handling

- Standard chest-style GUIs (9 columns) map one-to-one to DeluxeMenus slots `0..53`.
- Non-9-column containers (hoppers, furnaces, 3x3 grids, etc.) are re-flowed in visual order into rows of 9, and the export notes that.
- Slots beyond DeluxeMenus' 54-slot limit are omitted with a warning.
- The player inventory screen and creative inventory are rejected; open a container/server GUI instead.

## Building from source

Java 25 is required.

```bash
./gradlew build
# jar: build/libs/grabgui-1.0.0.jar
# run tests only:
./gradlew test
```

The test suite covers layout mapping, YAML/JSON generation, legacy text conversion/parsing, config handling, path naming, catalogue store/import/merge/delete, shulker packing and `/give` command round-tripping through Minecraft's own item parser, and live Minecraft item capture (components, enchantments, base/custom potion effects with duration scaling, trims, banners, heads and attributes) against the real 26.3 codec.

## Project layout

```
src/main/java/me/sparklee/grabgui/
  ../GrabGUI.java              client entrypoint (me.sparklee.GrabGUI), key mappings, tick handling
  capture/                    GUI/item capture and slot layout (Minecraft-facing)
  catalogue/                  saved-menus catalogue: store, JSON/YAML importers, DeluxeMenus reconstruction
  config/                     config model, format enum, JSON store
  export/                     DeluxeMenus YAML, JSON, legacy text, path helpers
  client/                     controller and settings screen
src/main/resources/
  fabric.mod.json, assets/grabgui/{icon.png,lang/en_us.json}
src/test/                     JUnit 5 tests
```

## Contributing

See [CONTRIBUTING.md](CONTRIBUTING.md) for build setup, development workflow and pull-request requirements. `main` is protected: changes land via pull request with passing CI.

## License

MIT © 2026 Sparkleeop. See [LICENSE](LICENSE).
