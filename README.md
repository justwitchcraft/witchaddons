# WitchAddons

A Fabric mod for Hypixel SkyBlock with dungeon utilities, quality-of-life features and cosmetics that sync between WitchAddons users. **Works only on Hypixel.**

Open the menu with `/witchaddons` or `/wa`. Left click a module to toggle it, right click it for settings, and hover over it for a description.

## Features

- **General:** Copy Chat, Command Keybinds, Auto Sprint, Party Commands, Item Finder, Storage Overlay, Ragnarock
- **Dungeons:** Mob Highlights, Lava to Water, Diorite to Glass, Dungeon Finish Song, Leap Alert, Leap Menu, Dungeon Map, Better Party Finder, Door Highlight, Salvage Overlay, Room Clear, Hide Lightnings, Mage Beam, Blood Camp, Invincibility Timer, Map Info, Mimic
- **Floor 7:** Terminal Waypoints, Terminal Solver, Device Solver, Melody Alert, Terminals GUI, Tick Timers, 3x3 Highlights
- **Render:** Disable Fire, Etherwarp, Animations, Fullbright
- **Misc:** Click GUI, GUI Positions, Time Changer, Auto Meow, Particles, Tweaks, Old Masterstars
- **Cosmetics:** custom nickname with color gradient, bold, italic and size

## Installation

Requires Minecraft `26.2`, Fabric Loader `0.20.1+`, Fabric API and Java `25+`.

Download the latest jar from [Releases](https://github.com/justwitchcraft/witchaddons/releases) and put it in your `.minecraft/mods` folder.

## Building

```bash
./gradlew build
```

Requires JDK 25. The jar is written to `build/libs/`. The cosmetics server is in [`backend/`](backend).

## License

MIT. Some features are ported from [Odin](https://github.com/odtheking/Odin) (BSD 3-Clause), [Skyblocker](https://github.com/SkyblockerMod/Skyblocker) (LGPL-3.0) and [NoammAddons](https://github.com/Noamm9/NoammAddons) (GPL-3.0); those files keep their original licenses.
