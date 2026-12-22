# AE2 UEL Comfort

[![Build](https://github.com/Vendory/AE2-UEL-Comfort/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/Vendory/AE2-UEL-Comfort/actions/workflows/ci.yml)
![Minecraft](https://img.shields.io/badge/Minecraft-1.12.2-green)
[![License](https://img.shields.io/badge/License-LGPL--3.0--only-blue)](LICENSE)

A quality-of-life addon for **AE2 Unofficial Extended Life** on **Minecraft 1.12.2** with Cleanroom. One wireless terminal gives you access to crafting, patterns, interfaces and fluids.

AE2 UEL Comfort was created with the help of AI for personal use. Its features and default settings reflect the needs of one specific modpack and playstyle.

## Features

- **Universal Wireless Terminal** — switch tabs, rearrange them and choose a standard or split layout in classic gray or graphite.
- **Craftable items** — a `+` marks items your ME network can craft, even when you already have some in stock.
- **Pattern editing** — enter exact amounts for processing patterns and refill blank patterns from ME storage.
- **Crafting CPUs** — compare available memory, co-processors and active jobs before choosing a CPU.
- **Completed orders** — collect finished items directly from the order list.
- **Building tools** — refill the stack in your hand, check remaining supplies on the hotbar and pick blocks from your ME network.

## Installation

1. Set up Minecraft **1.12.2** with **Java 25**, **Cleanroom 0.7.14-alpha** and **AE2 UEL v0.56.7** with its dependencies.
2. Download `ae2uelcomfort-0.1.1.jar` from [Releases](https://github.com/Vendory/AE2-UEL-Comfort/releases) and place it in your `mods` folder.
3. For the full multiplayer feature set, install the same addon version on the client and server.

When updating from 0.1, back up your world and replace the old JAR. Do not load both versions at once.

To craft the **Universal Wireless Terminal**, combine an AE2 **Wireless Terminal** and a **Wireless Pattern Terminal** anywhere in the crafting grid. Link it to your ME network and charge it as you would a regular AE2 wireless terminal.

## Mod Compatibility

These integrations are optional.

| Mod | Integration |
|---|---|
| Had Enough Items (HEI) | Transfer supported recipes to the pattern terminal and bookmark ingredients from a crafting plan |
| [ChromaticTooltips](https://github.com/Vendory/ChromaticTooltips-1.12.2-port) | Preview encoded patterns and check ME stock and its rate of change in item tooltips |

The test setup included Baubles 1.5.2, HEI 4.36.1 and ChromaticTooltips 1.0.0.

## Controls

| Default input | Action |
|---|---|
| `Shift + U` | Open the Universal Wireless Terminal |
| Middle-click a processing pattern slot with an empty cursor | Edit the item amount |
| Left-click / right-click a completed order | Take a stack / half a stack |
| `Shift` + left-click / right-click a completed order | Move items to your inventory / take one item |

Reassign the terminal shortcut under **Options → Controls → AE2 UEL Comfort**.

## Configuration

Open the terminal’s **Settings** tab to change the layout, tab order, hotbar restocking, Pick Block behavior and blank pattern refills.

For compatibility settings, edit `config/ae2uelcomfort.cfg` and restart the game.

| Section | Settings |
|---|---|
| `general` | Crafting CPU table, server CPU data collection and recipe transfer behavior |
| `compatibility` | Disable individual groups of mixins if another addon changes the same part of AE2 |

## Known Limitations

- When you hover over several encoded patterns in quick succession, ChromaticTooltips may show the previous recipe for a frame or two.
- The CPU table needs the addon on the server. Testing so far covers single-player. Dedicated server testing is still pending.

## Building from Source

Use **JDK 25** as your default JDK and install **JDK 8** alongside it for the `reobfJar` packaging task. Java 8 is only needed for building.

```bash
git clone https://github.com/Vendory/AE2-UEL-Comfort.git
cd AE2-UEL-Comfort
./gradlew build "-PreleaseVersion=0.1.1"
```

On Windows, run `.\gradlew.bat build "-PreleaseVersion=0.1.1"` in PowerShell. Use `.\gradlew.bat runClient` to launch a development client. Its maximum heap is 6 GB by default. Change `client_max_heap` in `gradle.properties` to adjust it.

The playable JAR is `build/libs/ae2uelcomfort-0.1.1.jar`. Without `releaseVersion`, Gradle derives the development version from Git.

## Issues

[Report a bug](https://github.com/Vendory/AE2-UEL-Comfort/issues) with your Cleanroom and AE2 UEL versions, the steps to reproduce it and any relevant logs.

## License

Distributed under the [GNU LGPL v3.0 only](LICENSE).
