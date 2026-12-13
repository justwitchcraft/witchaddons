# WitchAddons (This mod works only on Hypixel)

**WitchAddons** is a feature-packed Minecraft Fabric mod focused on improving the Hypixel SkyBlock experience. It includes a wide range of Dungeon utilities, quality-of-life features, and synchronized cosmetics that are shared with other WitchAddons users.

All cosmetics are automatically synchronized and visible to any other players running the WitchAddons mod.

<img width="2559" height="1366" alt="image" src="https://github.com/user-attachments/assets/8315d8a1-8408-497a-925a-b2f8dc877fee" />

---

# Click GUI

Open it with `/witchaddons` or `/wa`.

- Every category is its own panel: **drag** it by the header, **right click** the header to collapse it.
- **Left click** a module to toggle it, **right click** it to open its settings window.
- Settings windows can be moved, resized, scrolled and closed with `×` or `Esc`.
- **Search bar** at the bottom of the screen (or `Ctrl + F`), with a HUD editor button next to it.
- Hover a module or setting to see its description.

---

# Features

## General
- **Copy Chat** — Copy messages directly from chat (left click, shift + left click or right click).
- **Command Keybinds** — Bind any command to a key.
- **Auto Sprint** — Automatically sprints for you, with an option to stop sprinting in water.
- **Party Commands** — Custom party commands (`!w`, `!pt`, `!coords`, `!dice` and more), each one can be toggled.
- **Item Finder** — Press a key (`O` by default, changeable in the settings) to search every item in your inventory, armor, ender chest and backpacks by name or lore. Click an item to open the page it is stored in.
- **Storage Overlay** — Shows all your ender chest pages and backpacks in one scrollable overlay when you open storage. Click a page to open it; pages are remembered between sessions.

## Dungeons
- **Highlights** — Highlight starred mobs in dungeons, with a custom style and color.
- **Lava to Water** — Replace lava textures with water (helpful in Floor 7 and Master Mode 7).
- **Diorite to Glass** — Replace Diorite and Polished Diorite textures with gray glass (helpful in Floor 7 and Master Mode 7).
- **Dungeon Finish Song** — Play **EZ4ENCE** when a dungeon is completed.
- **Leap Alert** — Send a party chat message whenever you leap to another player. The message is customizable, with `{name}` and `{class}` placeholders.
- **Leap Menu** — Custom Spirit Leap menu (2x2 grid or wheel) with player heads and classes, sorting options, leap keybinds, a leap announcement in party chat and an option to hide players right after leaping.
- **Dungeon Map** — Built-in dungeon map (ported from Odin).
- **Better Party Finder** — Shows the stats of players who join your party through the Party Finder (Catacombs level, secrets, class levels, floor PBs, magical power) with a click-to-kick line, plus optional auto-kick by PB, secrets and magical power (ported from Odin).
- **Door Highlight** — Highlights wither and blood doors (green when your party has the key) and the keys themselves, with an alert when a key spawns (ported from Odin).
- **Salvage Overlay** — Highlights salvageable dungeon gear in your inventory and containers, with a separate color for 50% stat items. Starred items and equipped armor are skipped.
- **Room Clear** — Notify when a room is cleared or completed (ported from Odin).

## Floor 7
- **Terminal Waypoints** — Display waypoints for terminals. Waypoints disappear after the terminal is completed.
- **Terminal Solver** — Replaces terminal windows with a clean custom menu that shows only the solution. Supports Red-Green, Colors, Starts-With, Rubix, Numbers and Melody, with click prediction, first-click delay, drop-key clicking and fully customizable colors.
- **Device Solver** — Solves the Floor 7 devices: Simon Says, Arrow Align, Lights On and Target Practice, each with its own toggle (ported from Skyblocker, LGPL-3.0).
- **Melody Alert** — Automatically send a party chat message when opening the Melody terminal.
- **Terminals GUI** — Display the current terminal progress for each phase.
- **3x3 Highlights** — Highlight the blocks that need to be broken during Necron's phase.

## Render
- **Disable Fire** — Hide fire overlay textures while you are on fire.
- **Etherwarp** — Shows where Etherwarp will take you, with separate colors for valid and failed warps, box style, server-position and through-walls options (ported from Odin).
- **Animations** — Change your held item: size, position, rotation, swing direction and speed, and turn off the swing, equip or hand-sway animations.

## Misc
- **Click GUI** — Change the accent color and open the HUD editor.
- **Time Changer** — Changes the time the sky is rendered with: Day, Noon, Sunset, Night, Midnight, Sunrise, your real time or a custom tick value.
- **Auto Meow** — Replies with `meow` (or a custom message) when someone says meow in party, guild or all chat, with a toggle for each chat and a cooldown.
- **Particles** — Lists every particle in the game (plus block break and block crack effects) so you can turn each one off, or hide all of them at once.
- **GUI Positions** — Freely move the Dungeon Map and Terminals GUI.

## Cosmetics
- **Custom Nicknames** — Customize your display name.
- **Color Gradients** — Pick the gradient start and end colors with a color picker.
- **Text Formatting** — Toggle bold and italic formatting.
- **Dynamic Player Height** — Change your visual player height.
- **Real-Time Synchronization** — Cosmetics are synchronized between WitchAddons users.

---

# Commands

| Command | Description |
|---------|-------------|
| `/witchaddons`, `/wa` | Opens the WitchAddons Click GUI. |

---

# Installation

1. Install **Minecraft 26.2**.
2. Install **Fabric Loader** (`0.20.1` or newer) and **Fabric API**.
3. Download the latest **WitchAddons** release.
4. Place the `.jar` file into your `.minecraft/mods` folder.
5. Launch Minecraft, join **Hypixel**, and run `/witchaddons` (or `/wa`).

---

# Requirements

| Component | Version |
|-----------|---------|
| Minecraft | `26.2` |
| Fabric Loader | `0.20.1+` |
| Fabric API | `0.161.1+26.2` |
| Java | `25+` |

---

# Building

Requires **JDK 25**.

```bash
./gradlew build
```

The mod jar is written to `build/libs/`.

---

# License

This project is licensed under the **MIT License**.
