package net.livaddons.feature;

import net.livaddons.data.PlayerDataManager;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;

/**
 * Every module shown in the menu, with its on/off state. Also handles the per-module toggle keys
 * configured in each module's settings.
 */
public final class ModuleRegistry {
    /** enabled/toggle are null for modules that cannot be switched on and off (e.g. Click GUI). */
    public record Module(String category, String name, String note, BooleanSupplier enabled, Runnable toggle) {
        public boolean toggleable() {
            return enabled != null && toggle != null;
        }
    }

    private static final List<Module> MODULES = List.of(
            new Module("General", "Copy Chat", "Click chat messages to copy them",
                    FeatureSettings::copyChatEnabled,
                    () -> FeatureSettings.setCopyChatEnabled(!FeatureSettings.copyChatEnabled())),
            new Module("General", "Command Keybinds", "Run commands with your own keys",
                    FeatureSettings::commandKeybindsEnabled,
                    () -> FeatureSettings.setCommandKeybindsEnabled(!FeatureSettings.commandKeybindsEnabled())),
            new Module("General", "Party Commands", "!commands in party chat",
                    FeatureSettings::partyCommandsEnabled,
                    () -> FeatureSettings.setPartyCommandsEnabled(!FeatureSettings.partyCommandsEnabled())),

            new Module("Dungeons", "Highlights", "Highlight entities in dungeons",
                    FeatureSettings::highlightsEnabled,
                    () -> FeatureSettings.setHighlightsEnabled(!FeatureSettings.highlightsEnabled())),
            new Module("Dungeons", "Lava to Water", "Render lava as water",
                    FeatureSettings::lavaToWaterEnabled,
                    () -> FeatureSettings.setLavaToWaterEnabled(!FeatureSettings.lavaToWaterEnabled())),
            new Module("Dungeons", "Diorite To Glass", "Replace diorite with glass",
                    FeatureSettings::dioriteToGlassEnabled,
                    () -> FeatureSettings.setDioriteToGlassEnabled(!FeatureSettings.dioriteToGlassEnabled())),
            new Module("Dungeons", "Dungeon Finish Song", "Play a song when the run ends",
                    FeatureSettings::dungeonFinishSongEnabled,
                    () -> FeatureSettings.setDungeonFinishSongEnabled(!FeatureSettings.dungeonFinishSongEnabled())),
            new Module("Dungeons", "Leap Alert", "Notify about leaps",
                    FeatureSettings::leapAlertEnabled,
                    () -> FeatureSettings.setLeapAlertEnabled(!FeatureSettings.leapAlertEnabled())),
            new Module("Dungeons", "Dungeon Map", "Show the dungeon map on screen",
                    FeatureSettings::dungeonMapEnabled,
                    () -> FeatureSettings.setDungeonMapEnabled(!FeatureSettings.dungeonMapEnabled())),
            new Module("Dungeons", "Room Clear", "Mark cleared rooms",
                    FeatureSettings::roomClearEnabled,
                    () -> FeatureSettings.setRoomClearEnabled(!FeatureSettings.roomClearEnabled())),

            new Module("Floor 7", "Terminal Waypoints", "Waypoints for terminals",
                    FeatureSettings::terminalWaypointsEnabled,
                    () -> FeatureSettings.setTerminalWaypointsEnabled(!FeatureSettings.terminalWaypointsEnabled())),
            new Module("Floor 7", "Terminal Solver", "Solve terminals",
                    FeatureSettings::terminalSolverEnabled,
                    () -> FeatureSettings.setTerminalSolverEnabled(!FeatureSettings.terminalSolverEnabled())),
            new Module("Floor 7", "Device Solver", "Solve devices",
                    FeatureSettings::deviceSolverEnabled,
                    () -> FeatureSettings.setDeviceSolverEnabled(!FeatureSettings.deviceSolverEnabled())),
            new Module("Floor 7", "Melody Alert", "Tell your party when you get melody",
                    FeatureSettings::melodyAlertEnabled,
                    () -> FeatureSettings.setMelodyAlertEnabled(!FeatureSettings.melodyAlertEnabled())),
            new Module("Floor 7", "Terminals GUI", "Custom terminal interface",
                    FeatureSettings::terminalsGuiEnabled,
                    () -> FeatureSettings.setTerminalsGuiEnabled(!FeatureSettings.terminalsGuiEnabled())),
            new Module("Floor 7", "3x3 Highlights", "Highlight the 3x3 device",
                    FeatureSettings::threeByThreeHighlightsEnabled,
                    () -> FeatureSettings.setThreeByThreeHighlightsEnabled(
                            !FeatureSettings.threeByThreeHighlightsEnabled())),

            new Module("Render", "Disable Fire", "Hide the burning overlay",
                    FeatureSettings::disableFireEnabled,
                    () -> FeatureSettings.setDisableFireEnabled(!FeatureSettings.disableFireEnabled())),

            new Module("Misc", "Cosmetics", "Custom nickname and gradient",
                    () -> PlayerDataManager.getInstance().areCosmeticsVisible(),
                    () -> PlayerDataManager.getInstance().setCosmeticsVisible(
                            !PlayerDataManager.getInstance().areCosmeticsVisible())),
            new Module("Misc", "Click GUI", "Colors of HUD elements", null, null),
            new Module("Misc", "GUI Positions", "Move HUD elements", null, null)
    );

    private static final Set<Integer> PRESSED = new HashSet<>();

    private ModuleRegistry() {}

    public static List<Module> all() {
        return MODULES;
    }

    /** Toggles a module when its toggle key is pressed (only in game, not while a screen is open). */
    public static void tick(Minecraft client) {
        if (client.player == null || client.gui.screen() != null) {
            PRESSED.clear();
            return;
        }
        long window = client.getWindow().handle();
        Set<Integer> stillPressed = new HashSet<>();
        for (Module module : MODULES) {
            if (!module.toggleable()) continue;
            int key = FeatureSettings.moduleKeybind(module.name());
            if (key < 0 || GLFW.glfwGetKey(window, key) != GLFW.GLFW_PRESS) continue;
            stillPressed.add(key);
            if (!PRESSED.contains(key)) module.toggle().run();
        }
        PRESSED.clear();
        PRESSED.addAll(stillPressed);
    }
}
