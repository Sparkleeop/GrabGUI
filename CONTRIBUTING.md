# Contributing to GrabGUI

Thanks for your interest in contributing! GrabGUI is open source under the MIT license, and contributions of all kinds are welcome — bug reports, fixes, features, docs and tests.

## Getting started

You need:

- **Java 25** (Temurin/Adoptium recommended)
- **Minecraft 26.3** with Fabric Loader 0.20.1+ and Fabric API (for running the mod)
- Git

Clone and build:

```bash
git clone https://github.com/Sparkleeop/GrabGUI.git
cd GrabGUI
./gradlew build
```

This compiles the mod, runs the test suite, and produces `build/libs/grabgui-<version>.jar`.

Useful commands:

```bash
./gradlew test          # run the JUnit test suite only
./gradlew runClient     # launch a Minecraft client with GrabGUI loaded (dev environment)
./gradlew clean build   # clean build from scratch
```

The project uses Fabric Loom (`net.fabricmc.fabric-loom`), the Fabric example-mod layout for 26.3, and Java 25 throughout. No server-side component exists — GrabGUI is client-only.

## Project layout

```
src/main/java/me/sparklee/
  GrabGUI.java                 client entrypoint (fabric.mod.json: me.sparklee.GrabGUI)
  grabgui/
    capture/                   GUI/item capture from live client state, slot layout
    catalogue/                 saved-menus catalogue: store, importers, DeluxeMenus reconstruction
    client/                    controller, settings/catalogue screens, inventory giving
    config/                    config model + JSON store (config/grabgui.json)
    export/                    DeluxeMenus YAML / JSON exporters, legacy text conversion
src/main/resources/
  fabric.mod.json, assets/grabgui/{icon.png, lang/en_us.json}
src/test/                      JUnit 5 tests (config, exporters, catalogue, live item capture)
```

## Making changes

1. **Branch from `main`** with a descriptive name, e.g. `fix/catalogue-selection` or `feat/xyz`.
2. Keep changes focused: one fix/feature per pull request where practical.
3. Follow the existing code style — Java 25, 4-space indent, same package layout and naming as neighbouring code. Prefer small, clear methods; keep Minecraft-facing capture code in `capture/` and pure logic (exporters, parsers, config) free of client state where possible so it stays unit-testable.
4. **Add or update tests** for behaviour changes. The suite covers exporters, legacy text, config, catalogue import/merge, shulker packing and `/give` encoding, plus live 26.3 item capture. Run `./gradlew test` (or the full `build`) before opening your PR.
5. Update `README.md` if you change user-facing behaviour, config keys, or keybinds, and add language strings to `src/main/resources/assets/grabgui/lang/en_us.json` instead of hard-coding new UI text where the surrounding code already localizes it.

### Running the mod

`./gradlew runClient` starts a development client. Note that commands used by the giving feature require you to be OP (or cheats in singleplayer) on the target server — see the README for the Paper `paper.maxChatCommandInputSize` caveat.

## Pull requests

- `main` is protected: direct pushes are not allowed, force pushes and deletions are blocked, and the branch must be up to date with passing CI before merging.
- Open your PR against `main` with a clear title and description: what changed, why, and how you tested it (commands run, in-game steps, screenshots/GIFs for UI changes).
- CI (`build`) must pass — it runs `./gradlew build` on Java 25.
- Keep commits reasonably scoped and messages descriptive (imperative mood, e.g. `Fix catalogue selection on touch clients`).
- By submitting a contribution you agree it will be distributed under the project's MIT license.

## Reporting bugs

Please open an issue with:

- GrabGUI version (Mods screen) and Minecraft/Fabric Loader/Fabric API versions
- What you did, what you expected, and what happened
- Relevant `latest.log` lines — for catalogue problems search for `GrabGUI catalogue:` / `Could not import catalogue file`, and for giving problems `GrabGUI give:` (including the server brand line)
- Server software/brand when relevant (e.g. Paper/Leaf + version), since command limits differ per server

## Code review & ownership

The maintainer is [@Sparkleeop](https://github.com/Sparkleeop) (see `.github/CODEOWNERS`). Reviews may be requested on PRs touching sensitive areas (capture, catalogue storage, giving/commands, export formats).

Thanks for helping make GrabGUI better!
