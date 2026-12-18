# Mek Energistics

[中文说明](README_ZH.md)

Mek Energistics adds three ME upgrades to Mekanism and compatible addon machines. Install them in the original machine’s upgrade slot to connect it to AE2, supply ingredients and automate patterns.

**Migration from the old 1.21.1 version:** the standalone ME machines, ME factories and ME Factory Installer are removed from this branch. Back up existing worlds and remove or replace those blocks using the `1.21.1old` branch before loading a world with this version.

## Features

- Adds ME pattern provider, passive crafting and supply interface upgrades to original Mekanism machines.
- Discovers item, fluid, chemical and extra input slots from the native Mekanism I/O configuration.
- Supports original factory tiers and native Mekanism tier upgrades.
- Built-in pattern provider assembly for AE2 encoded patterns.
- Machines act as AE2 crafting providers when connected to an ME network.
- Accepts crafting requests from AE2, pushes ingredients into the machine, and processes Mekanism recipes.
- Returns item, fluid, and chemical outputs to the ME network when configured.
- Supports AE power usage while keeping FE compatibility.
- Supports AE channel passthrough using the default AE channel behavior.
- Preserves Mekanism-style GUIs, side configuration, auto-eject configuration, upgrades, and configurator behavior.
- Adds AE output toggles to Mekanism item, chemical, and fluid side configuration screens.
- Shows the three ME upgrade cards in JEI and supports JEI ghost dragging into supply interface slots.
- Supports Jade integration for displaying AE network status.
- Publishes a first-party ME pattern-automation SPI so third-party Mekanism machines can take ME pattern-provider upgrades without shipping ME block variants. See [ME Pattern Automation SPI](docs/me-pattern-automation.md).

## Configuration

Mek Energistics uses NeoForge's built-in mod configuration screen: open the Mods list, select Mek Energistics, and press Config. Server options live in `<world>/serverconfig/`.

| Option (key) | File | Default | Range | Description |
| --- | --- | --- | --- | --- |
| Pattern Pages (`patternPages`) | server | 2 | 1–16 | Pages in each machine's built-in pattern provider assembly; each page has 36 encoded pattern slots. **Requires a world restart.** Lowering it hides the higher slots but keeps their patterns saved on the machine. |
| Prefer Network Energy (`preferNetworkEnergy`) | server | Enabled | – | When connected to an AE network, drain AE network (and Applied Flux) energy before the machine's local FE buffer. Disable to use the local buffer first. |
| Prefer Applied Flux FE (`preferAppliedFluxNetworkFe`) | server | Disabled | – | With Applied Flux installed, drain FE stored by Applied Flux before AE network energy. |
| Passive Crafting Uses Energy (`passiveCraftingUsesEnergy`) | server | Disabled | – | The ME Passive Crafting Upgrade pays AE power for the inputs it takes from the network. |

Server options are per world and synced to connected clients, so in multiplayer only the server operator can change them.

## Required Dependencies

| Mod | Minimum version | Description |
| --- | --- | --- |
| Minecraft | 1.21.1 | |
| NeoForge | 21.1.265 | |
| Applied Energistics 2 | 19.2.17 | ME network, channels, power, and pattern provider behavior |
| Mekanism | 10.7.19 | Base machines, recipes, GUIs, and factory system |
| Applied Mekanistics | 1.6.3 | Chemical AE key support |

## Compatible Mods

| Mod | Integration |
| --- | --- |
| JEI | Upgrade recipes and supply interface ghost dragging |
| Jade | Displays whether a machine is connected to an AE network |
| Mekanism Extras | ME upgrades on higher-tier factories |
| Mekanism More Machine (1.4.0+) | ME upgrades on additional machines, large machines and factories |
| Evolved Mekanism / Evolved Mekanism Extras | Alloyer, Chemixer, Solidification Chamber, Thermalizer and higher-tier factories |
| Mekanism Magic | ME upgrade cards for its machines through the pattern automation SPI |
| ExtendedAE | Rename machines in pattern access terminals with the quartz cutting knife |
| Applied Flux | Optional network FE storage support |
| Mekanism Generators, AE2 JEI Integration, Advanced AE, Omni Cells, Mekanism Unleashed | Can be loaded alongside this mod |

If an optional mod is installed but its version is not supported, the matching integration switches itself off and the log says so (`Mek Energistics integration ... disabled`).

## Usage

1. Install the ME Pattern Provider Upgrade in a compatible machine and connect it to an AE network.
2. Open the machine GUI and use the pattern button to access the built-in pattern provider assembly.
3. Insert AE2 encoded patterns.
4. Request the pattern from an AE terminal.
5. The machine receives ingredients, processes the matching Mekanism recipe, and returns completed products according to its configuration.

The crafting CPU determines the size of each AE2 submission. The passive crafting multiplier only applies to jobs initiated by the passive crafting upgrade.

## ME Upgrade Cards

Install the ME upgrade cards directly in the Mekanism upgrade slot:

- **ME Pattern Provider Upgrade** – uses AE2’s native pattern provider to feed the same machine, including eligible extra input slots. The machine handles recipe selection. Empty the pattern slots and let pending transfers finish before removing the card.
- **ME Passive Crafting Upgrade** – requires the pattern provider; periodically submits the installed patterns directly from ME storage (interval 1–72000 ticks, multiplier 1–64 per order; up to four cards, each further one doubles the maximum, up to 512). An optional stock target starts crafting below one amount and stops at another, a reserve stays in the network untouched, and patterns run in rotation, in slot order or lowest stock first.
- **ME Supply Interface Upgrade** – keeps configured items, fluids and chemicals stocked in the machine from ME storage. With auto-crafting switched on it orders what the network lacks. Together with the pattern provider card it keeps some inputs stocked, such as a catalyst or a chemical, and patterns only contain the other ingredients; each input then holds the configured amount, at most half of its capacity, so that patterns which list the ingredient themselves still fit. Alone it runs no patterns and cannot be combined with passive crafting. It cannot be removed while it still holds stock.

## Troubleshooting

| Symptom | What to check |
| --- | --- |
| ME upgrade card is rejected by an addon machine | Search the log for `Mek Energistics integration ... disabled`: the installed addon version is not supported. |
| `Skipping invalid encoded pattern` in the log | The pattern no longer decodes (for example its recipe was removed by a datapack). Re-encode it. |

## Build and development environment

Use JDK 21 and the Gradle wrapper included in this repository. Gradle manages Maven dependencies. Place local mod JARs in `run/mods/` and keep one version of each mod. For local overrides listed in `build.gradle`, Gradle uses filename prefixes to select compile dependencies and NeoForge loads the JARs directly from that directory. Check the prefixes when upgrading to avoid also loading a Maven version. Local JARs are excluded from releases.

```powershell
.\gradlew.bat build --no-problems-report                  # compile and package
.\gradlew.bat runClient "-Pmekenergistics.debugRuns=true"   # client with DEBUG logging
```

## License

The code is licensed under [MIT](LICENSE). Textures in the default and optional resource packs use [CC BY-NC-SA 3.0](https://creativecommons.org/licenses/by-nc-sa/3.0/). See the [texture credits](src/main/resources/META-INF/TEXTURE-LICENSE.txt).
