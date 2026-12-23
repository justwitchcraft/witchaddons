package net.livaddons.feature;

import net.livaddons.data.PlayerDataManager;

import java.util.List;
import java.util.function.BooleanSupplier;

/** Every module shown in the menu, with its category, description and on/off state. */
public final class ModuleRegistry {
    /** enabled/toggle are null for modules that cannot be switched on and off (e.g. Click GUI). */
    public record Module(String category, String name, String note, BooleanSupplier enabled, Runnable toggle) {
        public boolean toggleable() {
            return enabled != null && toggle != null;
        }
    }

    private static final List<Module> MODULES = List.of(
            new Module("General", "Copy Chat", "Copy any chat message to your clipboard by clicking it. Choose left click, shift + left click or right click in the settings.",
                    FeatureSettings::copyChatEnabled,
                    () -> FeatureSettings.setCopyChatEnabled(!FeatureSettings.copyChatEnabled())),
            new Module("General", "Command Keybinds", "Bind any command to a key. Pressing the key in-game sends the command, for example /pets or /warp dh.",
                    FeatureSettings::commandKeybindsEnabled,
                    () -> FeatureSettings.setCommandKeybindsEnabled(!FeatureSettings.commandKeybindsEnabled())),
            new Module("General", "Party Commands", "Lets party members use !commands in party chat, such as !w (warp), !pt (transfer), !coords and !dice. Each command can be turned on or off.",
                    FeatureSettings::partyCommandsEnabled,
                    () -> FeatureSettings.setPartyCommandsEnabled(!FeatureSettings.partyCommandsEnabled())),
            new Module("General", "Auto Sprint", "Holds the sprint key for you so you always sprint while walking. Can be turned off in water.",
                    () -> AutoSprint.enabled,
                    () -> {
                        AutoSprint.enabled = !AutoSprint.enabled;
                        FeatureSettings.save();
                    }),
            new Module("General", "Item Finder", "Press a key (O by default) to open a menu where you can search every item in your inventory, armor, ender chest, backpacks and the chests you have opened on your island. Click an item to open the place it is stored in, or to highlight its chest.",
                    () -> ItemFinder.enabled,
                    () -> {
                        ItemFinder.enabled = !ItemFinder.enabled;
                        FeatureSettings.save();
                    }),
            new Module("General", "Storage Overlay", "Replaces the Storage, Ender Chest and Backpack menus with one scrollable overlay that shows every page at once, so you can move items between pages without reopening menus.",
                    () -> net.livaddons.feature.storage.StorageOverlay.enabled,
                    () -> {
                        net.livaddons.feature.storage.StorageOverlay.enabled = !net.livaddons.feature.storage.StorageOverlay.enabled;
                        FeatureSettings.save();
                    }),
            new Module("General", "Ragnarock", "Alerts you when you cast the Ragnarock or it gets cancelled, and tells you how much strength you gained.",
                    () -> Ragnarock.enabled,
                    () -> {
                        Ragnarock.enabled = !Ragnarock.enabled;
                        FeatureSettings.save();
                    }),

            new Module("Dungeons", "Mob Highlights", "Draws a box around starred mobs in dungeons so they are easy to spot. Color and box style can be changed.",
                    FeatureSettings::highlightsEnabled,
                    () -> FeatureSettings.setHighlightsEnabled(!FeatureSettings.highlightsEnabled())),
            new Module("Dungeons", "Lava to Water", "Renders lava as water so it is easier to see through (helpful in Floor 7 and Master Mode 7).",
                    FeatureSettings::lavaToWaterEnabled,
                    () -> FeatureSettings.setLavaToWaterEnabled(!FeatureSettings.lavaToWaterEnabled())),
            new Module("Dungeons", "Diorite To Glass", "Renders diorite and polished diorite as gray glass in the Storm area of the Floor 7 and Master Mode 7 boss (37 169 32 to 112 200 75), so you can see through it.",
                    FeatureSettings::dioriteToGlassEnabled,
                    () -> FeatureSettings.setDioriteToGlassEnabled(!FeatureSettings.dioriteToGlassEnabled())),
            new Module("Dungeons", "Dungeon Finish Song", "Plays EZ4ENCE when your dungeon run is completed.",
                    FeatureSettings::dungeonFinishSongEnabled,
                    () -> FeatureSettings.setDungeonFinishSongEnabled(!FeatureSettings.dungeonFinishSongEnabled())),
            new Module("Dungeons", "Leap Alert", "Sends a party chat message saying who you leaped to (and their class) whenever you use Spirit Leap. The message can be changed in the settings.",
                    FeatureSettings::leapAlertEnabled,
                    () -> FeatureSettings.setLeapAlertEnabled(!FeatureSettings.leapAlertEnabled())),
            new Module("Dungeons", "Dungeon Map", "Shows a dungeon map on your screen. Move it with GUI Positions.",
                    FeatureSettings::dungeonMapEnabled,
                    () -> FeatureSettings.setDungeonMapEnabled(!FeatureSettings.dungeonMapEnabled())),
            new Module("Dungeons", "Leap Menu", "Replaces the Spirit Leap menu with a custom one that shows teammates' heads and classes, sorted your way, with keybinds for fast leaps and an option to hide players after leaping.",
                    () -> LeapMenu.enabled,
                    () -> {
                        LeapMenu.enabled = !LeapMenu.enabled;
                        FeatureSettings.save();
                    }),
            new Module("Dungeons", "Better Party Finder", "Shows a player's dungeon stats (Catacombs level, secrets, classes, PBs, magical power) when they join your party through the Party Finder, with a click-to-kick line. Can also auto-kick players who don't meet your requirements.",
                    () -> BetterPartyFinder.enabled,
                    () -> {
                        BetterPartyFinder.enabled = !BetterPartyFinder.enabled;
                        FeatureSettings.save();
                    }),
            new Module("Dungeons", "Door Highlight", "Highlights wither and blood doors in dungeons (green when your party has the key) and the keys themselves, and alerts you when a key spawns.",
                    () -> DoorHighlight.enabled,
                    () -> {
                        DoorHighlight.enabled = !DoorHighlight.enabled;
                        FeatureSettings.save();
                    }),
            new Module("Dungeons", "Salvage Overlay", "Colors the slot background of dungeon gear that can be salvaged, with a separate color for items with 50% stats. Starred items and your worn armor are skipped.",
                    () -> SalvageOverlay.enabled,
                    () -> {
                        SalvageOverlay.enabled = !SalvageOverlay.enabled;
                        FeatureSettings.save();
                    }),
            new Module("Dungeons", "Item Quality", "Adds a Quality Bonus line to dungeon item tooltips showing the item's base stat boost percentage and the floor it dropped from.",
                    () -> ItemQuality.enabled,
                    () -> {
                        ItemQuality.enabled = !ItemQuality.enabled;
                        FeatureSettings.save();
                    }),
            new Module("Dungeons", "Room Clear", "Notifies you when a dungeon room is cleared or completed.",
                    FeatureSettings::roomClearEnabled,
                    () -> FeatureSettings.setRoomClearEnabled(!FeatureSettings.roomClearEnabled())),
            new Module("Dungeons", "Hide Lightnings", "Hides lightning bolts and the sky flash they cause while you are in a dungeon. You still hear the thunder.",
                    () -> HideLightnings.enabled,
                    () -> {
                        HideLightnings.enabled = !HideLightnings.enabled;
                        FeatureSettings.save();
                    }),
            new Module("Dungeons", "Mage Beam", "Draws the Mage beam ability as one solid line. You can change its color and length, and hide the firework particles it is made of.",
                    () -> MageBeam.enabled,
                    () -> {
                        MageBeam.enabled = !MageBeam.enabled;
                        FeatureSettings.save();
                    }),
            new Module("Dungeons", "Map Info", "Shows dungeon stats: score, secrets found and needed, crypts, deaths and Mimic/Prince/Bat kills, plus the secrets in your current room. Alerts you at 300 score and highlights the blood room portal. Move the HUDs with GUI Positions.",
                    () -> MapInfo.enabled,
                    () -> {
                        MapInfo.enabled = !MapInfo.enabled;
                        FeatureSettings.save();
                    }),
            new Module("Dungeons", "Mimic", "Says in party chat when you kill the Mimic, a Prince or a Bat, so your team's score stays right, and tints trapped chests red on Floor 6 and 7 until the Mimic is dead.",
                    () -> Mimic.enabled,
                    () -> {
                        Mimic.enabled = !Mimic.enabled;
                        FeatureSettings.save();
                    }),
            new Module("Dungeons", "Invincibility Timer", "Shows timers for Spirit Mask, Bonzo's Mask and Phoenix pet invincibility and their cooldowns, with an alert and a party message when one procs. Move the HUD with GUI Positions.",
                    () -> InvincibilityTimer.enabled,
                    () -> {
                        InvincibilityTimer.enabled = !InvincibilityTimer.enabled;
                        FeatureSettings.save();
                    }),
            new Module("Dungeons", "Blood Camp", "Helps with blood camping: tells you when the Watcher will move, draws boxes where blood mobs will spawn with a countdown, and shows how many mobs the Watcher has left on its boss bar.",
                    () -> BloodCamp.enabled,
                    () -> {
                        BloodCamp.enabled = !BloodCamp.enabled;
                        FeatureSettings.save();
                    }),

            new Module("Floor 7", "Terminal Waypoints", "Shows waypoints for the terminals in the Floor 7 boss. A waypoint disappears once its terminal is completed.",
                    FeatureSettings::terminalWaypointsEnabled,
                    () -> FeatureSettings.setTerminalWaypointsEnabled(!FeatureSettings.terminalWaypointsEnabled())),
            new Module("Floor 7", "Terminal Solver", "Solves Floor 7 terminals for you in a clean custom menu: it shows which slots to click and predicts clicks so you can go faster.",
                    FeatureSettings::terminalSolverEnabled,
                    () -> FeatureSettings.setTerminalSolverEnabled(!FeatureSettings.terminalSolverEnabled())),
            new Module("Floor 7", "Device Solver", "Solves the Floor 7 devices: highlights the next Simon Says buttons, shows how many clicks each Arrow Align frame needs, marks the levers left in Lights On and the targets already hit in Target Practice. Each solver can be turned off.",
                    FeatureSettings::deviceSolverEnabled,
                    () -> FeatureSettings.setDeviceSolverEnabled(!FeatureSettings.deviceSolverEnabled())),
            new Module("Floor 7", "Melody Alert", "Sends a message to party chat when you open the Melody terminal, so your team knows you are on it.",
                    FeatureSettings::melodyAlertEnabled,
                    () -> FeatureSettings.setMelodyAlertEnabled(!FeatureSettings.melodyAlertEnabled())),
            new Module("Floor 7", "Terminals GUI", "Shows a HUD with how many terminals are done in each phase of the Floor 7 boss. Move it with GUI Positions.",
                    FeatureSettings::terminalsGuiEnabled,
                    () -> FeatureSettings.setTerminalsGuiEnabled(!FeatureSettings.terminalsGuiEnabled())),
            new Module("Floor 7", "Tick Timers", "Shows timers for Storm (pad, lightning, PY), Goldor, fire freeze in M3 and time lost to server lag. Each timer can be turned off, moved and resized in GUI Positions.",
                    () -> TickTimers.enabled,
                    () -> {
                        TickTimers.enabled = !TickTimers.enabled;
                        FeatureSettings.save();
                    }),
            new Module("Floor 7", "3x3 Highlights", "Highlights the blocks that need to be broken during Necron's phase.",
                    FeatureSettings::threeByThreeHighlightsEnabled,
                    () -> FeatureSettings.setThreeByThreeHighlightsEnabled(
                            !FeatureSettings.threeByThreeHighlightsEnabled())),

            new Module("Render", "Disable Fire", "Hides the fire overlay that covers your screen while you are burning.",
                    FeatureSettings::disableFireEnabled,
                    () -> FeatureSettings.setDisableFireEnabled(!FeatureSettings.disableFireEnabled())),
            new Module("Render", "Etherwarp", "Shows a box where Etherwarp will take you while you hold an etherwarp item and sneak. Green means the warp will work, red means it will fail.",
                    () -> Etherwarp.enabled,
                    () -> {
                        Etherwarp.enabled = !Etherwarp.enabled;
                        FeatureSettings.save();
                    }),
            new Module("Render", "Fullbright", "Makes everything fully lit, like Night Vision with maximum brightness, so dark caves and rooms are easy to see.",
                    () -> Fullbright.enabled,
                    () -> {
                        Fullbright.enabled = !Fullbright.enabled;
                        FeatureSettings.save();
                    }),
            new Module("Render", "Animations", "Changes how your held item looks: size, position, rotation and swing speed. You can also turn off the swing, equip and hand-sway animations.",
                    () -> Animations.enabled,
                    () -> Animations.setEnabled(!Animations.enabled)),

            new Module("Misc", "Click GUI", "Settings for this menu, such as the accent color.", null, null),
            new Module("Misc", "GUI Positions", "Move HUD elements such as the Dungeon Map, Terminals GUI and Tick Timers.", null, null),
            new Module("Misc", "Time Changer", "Changes the time of day you see in the sky (Day, Night, Sunset, your real time or a custom time). It only changes what you see, not the server time.",
                    () -> TimeChanger.enabled,
                    () -> {
                        TimeChanger.enabled = !TimeChanger.enabled;
                        FeatureSettings.save();
                    }),
            new Module("Misc", "Auto Meow", "Replies with meow (or your own message) when someone says meow (or any words you choose) in party, guild, co-op or all chat. Each chat can be turned on or off.",
                    () -> AutoMeow.enabled,
                    () -> {
                        AutoMeow.enabled = !AutoMeow.enabled;
                        FeatureSettings.save();
                    }),
            new Module("Misc", "Tweaks", "Small quality of life tweaks.",
                    () -> Tweaks.enabled,
                    () -> {
                        Tweaks.enabled = !Tweaks.enabled;
                        FeatureSettings.save();
                    }),
            new Module("Misc", "Old Masterstars", "Shows master stars the old way: hides the red number after an item's stars and colors that many stars red instead, starting from the left.",
                    () -> OldMasterstars.enabled,
                    () -> {
                        OldMasterstars.enabled = !OldMasterstars.enabled;
                        FeatureSettings.save();
                    }),
            new Module("Misc", "Particles", "Lists every particle in the game so you can turn off the ones you do not want, or hide all particles at once.",
                    () -> Particles.enabled,
                    () -> {
                        Particles.enabled = !Particles.enabled;
                        FeatureSettings.save();
                    }),
            new Module("Misc", "Discord RPC", "Shows WitchAddons in your Discord status, with where you are on SkyBlock, the item you are holding and a GitHub button. Discord must be running on this computer.",
                    () -> DiscordRpc.enabled,
                    () -> {
                        DiscordRpc.enabled = !DiscordRpc.enabled;
                        FeatureSettings.save();
                    }),

            new Module("Cosmetics", "Cosmetics", "Set a custom nickname with a color gradient, bold, italic and size. Other WitchAddons users see it above your head and in chat.",
                    () -> PlayerDataManager.getInstance().areCosmeticsVisible(),
                    () -> {
                        PlayerDataManager.getInstance().setCosmeticsVisible(
                                !PlayerDataManager.getInstance().areCosmeticsVisible());
                        FeatureSettings.save();
                    })
    );

    private ModuleRegistry() {}

    public static List<Module> all() {
        return MODULES;
    }
}
