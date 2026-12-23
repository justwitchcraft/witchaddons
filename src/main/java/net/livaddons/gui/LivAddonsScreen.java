package net.livaddons.gui;

import net.livaddons.data.PlayerCosmeticData;
import net.livaddons.data.PlayerDataManager;
import net.livaddons.feature.Animations;
import net.livaddons.feature.Tweaks;
import net.livaddons.feature.FeatureSettings;
import net.livaddons.feature.LeapMenu;
import net.livaddons.feature.TickTimers;
import net.livaddons.feature.MageBeam;
import net.livaddons.feature.BloodCamp;
import net.livaddons.feature.InvincibilityTimer;
import net.livaddons.feature.MapInfo;
import net.livaddons.feature.storage.StorageOverlay;
import net.livaddons.feature.terminal.TerminalGui;
import net.livaddons.feature.ModuleRegistry;
import net.livaddons.gui.clickgui.CategoryPanel;
import net.livaddons.gui.clickgui.ConfigWindow;
import net.livaddons.gui.clickgui.Draw;
import net.livaddons.gui.clickgui.Resolution;
import net.livaddons.gui.clickgui.Style;
import net.livaddons.gui.clickgui.TextInput;
import net.livaddons.gui.clickgui.Tooltip;
import net.livaddons.gui.clickgui.Widgets;
import net.livaddons.net.ApiClient;
import net.livaddons.util.TextGradientUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * WitchAddons ClickGUI, a Java port of the NoammAddons ClickGUI (CC0): one draggable panel per
 * category, a search bar at the bottom, left click toggles a module and right click opens its
 * settings window.
 */
public class LivAddonsScreen extends Screen {
    private static final String[] CATEGORIES = {"General", "Dungeons", "Floor 7", "Render", "Misc", "Cosmetics"};
    private static final float WINDOW_CASCADE = 18f;
    private static final float SEARCH_BUTTON = 22f;

    private final List<CategoryPanel> panels = new ArrayList<>();
    private final List<ConfigWindow> windows = new ArrayList<>();
    private String searchQuery = "";
    private final TextInput search = new TextInput(() -> searchQuery, value -> searchQuery = value);

    // cosmetics editor state
    private String nickname = "";
    private int startColor = 0xFF5555;
    private int endColor = 0x55FFFF;
    private boolean bold;
    private boolean italic;
    private float visualHeight = 1.0f;
    private final List<String> activeCosmetics = new ArrayList<>();
    private String status = "";
    private boolean syncing;

    public LivAddonsScreen() {
        super(Component.literal("WitchAddons"));
        for (int i = 0; i < CATEGORIES.length; i++) {
            panels.add(new CategoryPanel(CATEGORIES[i], 20 + i * (CategoryPanel.WIDTH + 10), 20, this));
        }
        loadCosmetics();
    }

    public String searchQuery() {
        return searchQuery;
    }

    // ---------------------------------------------------------------- rendering

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        int mx = Resolution.mouse(mouseX);
        int my = Resolution.mouse(mouseY);
        Resolution.push(g);

        Draw.verticalGradient(g, 0, 0, Resolution.width, Resolution.height,
                Style.argb(0, 0, 0, 100), Style.argb(0, 0, 0, 150));
        drawSearchBar(g);
        drawHudButton(g, mx, my);
        drawDiscordButton(g, mx, my);

        CategoryPanel draggingPanel = panels.stream().filter(panel -> panel.dragging).findFirst().orElse(null);
        for (CategoryPanel panel : panels) if (panel != draggingPanel) panel.render(g, mx, my);
        if (draggingPanel != null) draggingPanel.render(g, mx, my);

        ConfigWindow hoveredWindow = null;
        for (int i = windows.size() - 1; i >= 0; i--) {
            if (windows.get(i).contains(mx, my)) {
                hoveredWindow = windows.get(i);
                break;
            }
        }
        for (int i = 0; i < windows.size(); i++) {
            ConfigWindow window = windows.get(i);
            window.render(g, mx, my, i == windows.size() - 1, window == hoveredWindow);
        }

        Tooltip.draw(g, Resolution.width, Resolution.height);
        Resolution.pop(g);
    }

    private void drawSearchBar(GuiGraphicsExtractor g) {
        float bw = 150f;
        float bh = 22f;
        float bx = Resolution.width / 2f - bw / 2f;
        float by = Resolution.height - 40;
        Draw.rect(g, bx, by, bw, bh, Style.argb(15, 15, 15, 200));
        Draw.rect(g, bx, by + bh - 2, bw, 2f, search.listening ? Style.accent() : Style.argb(255, 255, 255, 30));
        search.x = bx;
        search.y = by;
        search.width = bw;
        search.height = bh;
        if (searchQuery.isEmpty() && !search.listening) {
            Draw.centered(g, "§8Search...", Resolution.width / 2f, by + 7, Style.GRAY, false);
        } else {
            search.draw(g);
        }
    }

    private float hudButtonX() {
        return search.x + search.width + 6f;
    }

    private float hudButtonY() {
        return search.y + (search.height - SEARCH_BUTTON) / 2f;
    }

    private boolean isOverHudButton(float mx, float my) {
        return mx >= hudButtonX() && mx <= hudButtonX() + SEARCH_BUTTON
                && my >= hudButtonY() && my <= hudButtonY() + SEARCH_BUTTON;
    }

    /** Button next to the search bar that opens the HUD position editor (four-way move arrows). */
    private void drawHudButton(GuiGraphicsExtractor g, int mx, int my) {
        float x = hudButtonX();
        float y = hudButtonY();
        boolean hovered = isOverHudButton(mx, my);
        Draw.rect(g, x, y, SEARCH_BUTTON, SEARCH_BUTTON, Style.argb(15, 15, 15, 200));
        Draw.rect(g, x, y + SEARCH_BUTTON - 2f, SEARCH_BUTTON, 2f,
                hovered ? Style.accent() : Style.argb(255, 255, 255, 30));

        float cx = x + SEARCH_BUTTON / 2f;
        float cy = y + SEARCH_BUTTON / 2f;
        int diamond = hovered ? Style.withAlpha(Style.accent(), 40) : Style.argb(255, 255, 255, 12);
        int icon = hovered ? Style.accent() : Style.WHITE;
        g.pose().pushMatrix();
        g.pose().translate(cx, cy);
        g.pose().rotate((float) Math.toRadians(45));
        g.pose().scale(8.485281f, 8.485281f);
        g.pose().translate(-0.5f, -0.5f);
        g.fill(0, 0, 1, 1, diamond);
        g.pose().popMatrix();

        Draw.line(g, cx, cy - 3f, cx, cy + 3f, icon);
        Draw.line(g, cx - 3f, cy, cx + 3f, cy, icon);
        Draw.line(g, cx - 2f, cy - 3f, cx, cy - 5f, icon);
        Draw.line(g, cx + 2f, cy - 3f, cx, cy - 5f, icon);
        Draw.line(g, cx - 2f, cy + 3f, cx, cy + 5f, icon);
        Draw.line(g, cx + 2f, cy + 3f, cx, cy + 5f, icon);
        Draw.line(g, cx - 3f, cy - 2f, cx - 5f, cy, icon);
        Draw.line(g, cx - 3f, cy + 2f, cx - 5f, cy, icon);
        Draw.line(g, cx + 3f, cy - 2f, cx + 5f, cy, icon);
        Draw.line(g, cx + 3f, cy + 2f, cx + 5f, cy, icon);
    }

    private static final String DISCORD_URL = "https://discord.gg/WrXRUYzAEV";
    private static final int DISCORD_COLOR = 0xFF5865F2;

    private float discordButtonX() {
        return search.x - 6f - SEARCH_BUTTON;
    }

    private boolean isOverDiscordButton(float mx, float my) {
        return mx >= discordButtonX() && mx <= discordButtonX() + SEARCH_BUTTON
                && my >= hudButtonY() && my <= hudButtonY() + SEARCH_BUTTON;
    }

    /** Button on the other side of the search bar that opens the WitchAddons Discord (a Discord controller face). */
    private void drawDiscordButton(GuiGraphicsExtractor g, int mx, int my) {
        float x = discordButtonX();
        float y = hudButtonY();
        boolean hovered = isOverDiscordButton(mx, my);
        Draw.rect(g, x, y, SEARCH_BUTTON, SEARCH_BUTTON, Style.argb(15, 15, 15, 200));
        Draw.rect(g, x, y + SEARCH_BUTTON - 2f, SEARCH_BUTTON, 2f,
                hovered ? DISCORD_COLOR : Style.argb(255, 255, 255, 30));

        int icon = hovered ? DISCORD_COLOR : Style.WHITE;
        float cx = x + SEARCH_BUTTON / 2f;
        float cy = y + SEARCH_BUTTON / 2f;
        // Body: a wide rounded shape with two "ears" on top and a lower lip on each side.
        Draw.rect(g, cx - 5f, cy - 3f, 10f, 6f, icon);
        Draw.rect(g, cx - 6f, cy - 2f, 1f, 5f, icon);
        Draw.rect(g, cx + 5f, cy - 2f, 1f, 5f, icon);
        Draw.rect(g, cx - 4f, cy - 4f, 2f, 1f, icon);
        Draw.rect(g, cx + 2f, cy - 4f, 2f, 1f, icon);
        Draw.rect(g, cx - 5f, cy + 3f, 2f, 1f, icon);
        Draw.rect(g, cx + 3f, cy + 3f, 2f, 1f, icon);
        // Eyes.
        int eye = Style.argb(15, 15, 15, 255);
        Draw.rect(g, cx - 3f, cy - 1f, 2f, 2f, eye);
        Draw.rect(g, cx + 1f, cy - 1f, 2f, 2f, eye);

        if (hovered) Tooltip.hover("Join the WitchAddons Discord", mx, my);
    }

    private void openDiscord() {
        net.minecraft.client.gui.screens.ConfirmLinkScreen.confirmLinkNow(this, DISCORD_URL);
    }

    // ---------------------------------------------------------------- input

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        int mx = Resolution.mouse(event.x());
        int my = Resolution.mouse(event.y());
        int button = event.button();

        for (int i = windows.size() - 1; i >= 0; i--) {
            ConfigWindow window = windows.get(i);
            if (!window.contains(mx, my)) continue;
            focusWindow(window);
            search.reset();
            if (window.mouseClicked(mx, my, button)) {
                window.clearFocus();
                windows.remove(window);
            }
            return true;
        }
        windows.forEach(ConfigWindow::clearFocus);

        for (CategoryPanel panel : panels) {
            if (panel.isMouseOverHeader(mx, my)) {
                panel.mouseClicked(mx, my, button);
                search.reset();
                return true;
            }
        }

        if (isOverHudButton(mx, my)) {
            if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) openHudEditor();
            return true;
        }
        if (isOverDiscordButton(mx, my)) {
            if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) openDiscord();
            return true;
        }

        if (search.mouseClicked(mx, my, button)) return true;

        for (int i = panels.size() - 1; i >= 0; i--) {
            CategoryPanel panel = panels.get(i);
            if (panel.isMouseOver(mx, my)) {
                panel.mouseClicked(mx, my, button);
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        int button = event.button();
        windows.forEach(window -> window.mouseReleased(button));
        panels.forEach(panel -> panel.mouseReleased(button));
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        int mx = Resolution.mouse(mouseX);
        int my = Resolution.mouse(mouseY);
        for (int i = windows.size() - 1; i >= 0; i--) {
            ConfigWindow window = windows.get(i);
            if (window.contains(mx, my)) {
                focusWindow(window);
                window.mouseScrolled(mx, my, vertical);
                return true;
            }
        }
        for (int i = panels.size() - 1; i >= 0; i--) {
            if (panels.get(i).isMouseOver(mx, my)) {
                panels.get(i).handleScroll(vertical);
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        char c = (char) event.codepoint();
        if (!windows.isEmpty() && windows.getLast().charTyped(c)) return true;
        if (search.charTyped(c)) return true;
        return super.charTyped(event);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        int modifiers = event.modifiers();
        if (!windows.isEmpty()) {
            ConfigWindow window = windows.getLast();
            if (window.keyPressed(key, modifiers)) return true;
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                window.clearFocus();
                windows.remove(window);
                return true;
            }
        }
        if (search.keyPressed(key, modifiers)) return true;
        if ((modifiers & GLFW.GLFW_MOD_CONTROL) != 0 && key == GLFW.GLFW_KEY_F) {
            search.listening = !search.listening;
            return true;
        }
        return super.keyPressed(event);
    }

    public boolean isMouseOverConfigWindow(int mouseX, int mouseY) {
        for (ConfigWindow window : windows) if (window.contains(mouseX, mouseY)) return true;
        return false;
    }

    private void focusWindow(ConfigWindow window) {
        windows.stream().filter(other -> other != window).forEach(ConfigWindow::clearFocus);
        windows.remove(window);
        windows.add(window);
    }

    @Override
    public void onClose() {
        windows.forEach(ConfigWindow::clearFocus);
        windows.clear();
        search.reset();
        super.onClose();
    }

    // ---------------------------------------------------------------- modules

    /** Left click on a module that cannot be toggled. */
    public void activate(ModuleRegistry.Module module) {
        if (module.name().equals("GUI Positions")) openHudEditor();
        else openModule(module);
    }

    /** Opens the settings window for a module, if it has any settings. */
    public void openModule(ModuleRegistry.Module module) {
        if (buildWidgets(module.name()).isEmpty()) return;
        search.reset();
        for (ConfigWindow window : windows) {
            if (window.title.equals(module.name())) {
                focusWindow(window);
                return;
            }
        }
        ConfigWindow window = new ConfigWindow(module.name(), () -> buildWidgets(module.name()));
        float offset = windows.size() * WINDOW_CASCADE;
        window.place((Resolution.width - window.defaultWidth()) / 2f + offset,
                (Resolution.height - window.defaultHeight()) / 2f + offset);
        windows.add(window);
    }

    private void rebuildWindow(String title) {
        for (ConfigWindow window : windows) if (window.title.equals(title)) window.rebuild();
    }

    private void openHudEditor() {
        onClose();
        Minecraft.getInstance().gui.setScreen(new GuiPositionsScreen());
    }

    private List<Widgets.Widget> buildWidgets(String module) {
        List<Widgets.Widget> list = new ArrayList<>();
        switch (module) {
            case "Copy Chat" -> list.add(new Widgets.Dropdown("Mode",
                    new String[]{"Left Click", "Shift + Left Click", "Right Click"},
                    FeatureSettings::copyChatMode, FeatureSettings::setCopyChatMode)
                    .describe("Which click copies a chat message."));
            case "Command Keybinds" -> {
                for (int i = 0; i < FeatureSettings.commandKeybinds().size(); i++) {
                    final int index = i;
                    list.add(new Widgets.CommandBind(index, () -> {
                        FeatureSettings.removeCommandKeybind(index);
                        rebuildWindow(module);
                    }).describe("Click the key to change it (Backspace clears). Type the command below."));
                }
                list.add(new Widgets.Button("Add Keybind", () -> {
                    FeatureSettings.addCommandKeybind();
                    rebuildWindow(module);
                }).describe("Adds a new command keybind."));
            }
            case "Party Commands" -> {
                list.add(new Widgets.Toggle("Enable Emotes", FeatureSettings::partyCommandEmotesEnabled,
                        FeatureSettings::setPartyCommandEmotesEnabled));
                list.add(new Widgets.Section("Commands"));
                String[] keys = {"help", "coords", "cf", "8ball", "dice", "fps", "time", "holding", "warp",
                        "allinvite", "pt", "promote", "demote", "kick", "kickoffline", "boop"};
                String[] labels = {"Help", "Coords", "Coinflip", "8ball", "Dice", "FPS", "Time", "Holding", "Warp",
                        "Allinvite", "Transfer", "Promote", "Demote", "Kick", "Kick Offline", "Boop"};
                for (int i = 0; i < keys.length; i++) {
                    String key = keys[i];
                    list.add(new Widgets.Toggle(labels[i], () -> FeatureSettings.partyCommandEnabled(key),
                            value -> FeatureSettings.setPartyCommandEnabled(key, value)));
                }
            }
            case "Mob Highlights" -> {
                list.add(new Widgets.Dropdown("Style", new String[]{"Filled", "Outline", "Filled Outline"},
                        FeatureSettings::highlightsStyle, FeatureSettings::setHighlightsStyle));
                list.add(new Widgets.ColorPicker("Color", FeatureSettings::highlightsColor,
                        FeatureSettings::setHighlightsColor));
            }
            case "Dungeon Map" -> {
                list.add(new Widgets.Slider("Scale", FeatureSettings::dungeonMapScale,
                        FeatureSettings::setDungeonMapScale, 50, 200, "%"));
                list.add(new Widgets.Toggle("Spinny", FeatureSettings::dungeonMapSpinny,
                        FeatureSettings::setDungeonMapSpinny));
                list.add(new Widgets.Toggle("Clear Background", FeatureSettings::dungeonMapClearBackground,
                        FeatureSettings::setDungeonMapClearBackground));
            }
            case "Room Clear" -> list.add(new Widgets.Dropdown("Mode", new String[]{"Both", "Green", "White"},
                    FeatureSettings::roomClearMode, FeatureSettings::setRoomClearMode));
            case "Melody Alert" -> list.add(new Widgets.TextField("Message", FeatureSettings::melodyAlertMessage,
                    FeatureSettings::setMelodyAlertMessage, 100).describe("Sent to party chat when you get melody."));
            case "Animations" -> addAnimationWidgets(list);
            case "Tweaks" -> addTweaksWidgets(list);
            case "Leap Menu" -> addLeapMenuWidgets(list);
            case "Auto Sprint" -> list.add(new Widgets.Toggle("Disable In Water",
                    () -> net.livaddons.feature.AutoSprint.disableInWater,
                    v -> { net.livaddons.feature.AutoSprint.disableInWater = v; save(); })
                    .describe("Stops sprinting while you are in water."));
            case "Etherwarp" -> addEtherwarpWidgets(list);
            case "Time Changer" -> {
                list.add(new Widgets.Dropdown("Time", net.livaddons.feature.TimeChanger.MODES,
                        () -> net.livaddons.feature.TimeChanger.mode,
                        v -> { net.livaddons.feature.TimeChanger.mode = v; save(); }));
                list.add(showIf(new Widgets.Slider("Custom Time", () -> net.livaddons.feature.TimeChanger.customTime,
                        v -> { net.livaddons.feature.TimeChanger.customTime = v; save(); }, 0, 23999, "")
                        .describe("The world time in ticks."), () -> net.livaddons.feature.TimeChanger.mode == 7));
            }
            case "Particles" -> addParticleWidgets(list);
            case "Device Solver" -> {
                list.add(new Widgets.Toggle("Solve Simon Says", () -> net.livaddons.feature.device.Devices.solveSimonSays,
                        v -> { net.livaddons.feature.device.Devices.solveSimonSays = v; save(); })
                        .describe("Highlights the next button to click green and the one after it yellow. Only counts buttons you press yourself."));
                list.add(new Widgets.Toggle("Solve Lights On", () -> net.livaddons.feature.device.Devices.solveLightsOn,
                        v -> { net.livaddons.feature.device.Devices.solveLightsOn = v; save(); })
                        .describe("Highlights the levers that still need to be flipped."));
                list.add(new Widgets.Toggle("Solve Arrow Align", () -> net.livaddons.feature.device.Devices.solveArrowAlign,
                        v -> { net.livaddons.feature.device.Devices.solveArrowAlign = v; save(); })
                        .describe("Shows how many times to click each item frame. Command: /wa dungeons device arrow-align solve"));
                list.add(new Widgets.Toggle("Solve Target Practice", () -> net.livaddons.feature.device.Devices.solveTargetPractice,
                        v -> { net.livaddons.feature.device.Devices.solveTargetPractice = v; save(); })
                        .describe("Highlights the targets that were already hit."));
            }
            case "Tick Timers" -> addTickTimerWidgets(list);
            case "Mage Beam" -> addMageBeamWidgets(list);
            case "Blood Camp" -> addBloodCampWidgets(list);
            case "Invincibility Timer" -> addInvincibilityWidgets(list);
            case "Map Info" -> addMapInfoWidgets(list);
            case "Mimic" -> addMimicWidgets(list);
            case "Ragnarock" -> addRagnarockWidgets(list);
            case "Fullbright" -> list.add(new Widgets.Toggle("Remove Darkness", () -> net.livaddons.feature.Fullbright.removeDarkness,
                    v -> { net.livaddons.feature.Fullbright.removeDarkness = v; save(); })
                    .describe("Also removes the Darkness effect and the darker sky during some boss fights."));
            case "Auto Meow" -> {
                list.add(new Widgets.TextField("Trigger Words", () -> net.livaddons.feature.AutoMeow.triggers,
                        v -> { net.livaddons.feature.AutoMeow.triggers = v; save(); }, 200)
                        .describe("Words or phrases to reply to, separated by commas, for example: meow, mrrp, good cat. Leave empty for meow."));
                list.add(new Widgets.TextField("Message", () -> net.livaddons.feature.AutoMeow.message,
                        v -> { net.livaddons.feature.AutoMeow.message = v; save(); }, 100)
                        .describe("What to reply with. Leave empty for meow."));
                list.add(new Widgets.Toggle("Party Chat", () -> net.livaddons.feature.AutoMeow.partyChat,
                        v -> { net.livaddons.feature.AutoMeow.partyChat = v; save(); }).describe("Reply in party chat."));
                list.add(new Widgets.Toggle("Guild Chat", () -> net.livaddons.feature.AutoMeow.guildChat,
                        v -> { net.livaddons.feature.AutoMeow.guildChat = v; save(); }).describe("Reply in guild chat."));
                list.add(new Widgets.Toggle("Co-op Chat", () -> net.livaddons.feature.AutoMeow.coopChat,
                        v -> { net.livaddons.feature.AutoMeow.coopChat = v; save(); }).describe("Reply in SkyBlock co-op chat."));
                list.add(new Widgets.Toggle("All Chat", () -> net.livaddons.feature.AutoMeow.allChat,
                        v -> { net.livaddons.feature.AutoMeow.allChat = v; save(); }).describe("Reply in the normal chat."));
                list.add(new Widgets.Slider("Cooldown", () -> net.livaddons.feature.AutoMeow.cooldown,
                        v -> { net.livaddons.feature.AutoMeow.cooldown = v; save(); }, 1, 60, "s")
                        .describe("Minimum time between replies, so you don't spam or get stuck in a meow loop."));
            }
            case "Discord RPC" -> {
                list.add(new Widgets.Label(() -> net.livaddons.feature.DiscordRpc.enabled
                        ? net.livaddons.feature.DiscordRpc.status : ""));
                list.add(new Widgets.Toggle("Show Location", () -> net.livaddons.feature.DiscordRpc.showLocation,
                        v -> { net.livaddons.feature.DiscordRpc.showLocation = v; save(); })
                        .describe("Shows the SkyBlock island and the spot you are in, for example Hub - Village."));
                list.add(new Widgets.Toggle("Show Held Item", () -> net.livaddons.feature.DiscordRpc.showHeldItem,
                        v -> { net.livaddons.feature.DiscordRpc.showHeldItem = v; save(); })
                        .describe("Shows the name of the item in your hand."));
                list.add(new Widgets.Toggle("Show Elapsed Time", () -> net.livaddons.feature.DiscordRpc.showElapsedTime,
                        v -> { net.livaddons.feature.DiscordRpc.showElapsedTime = v; save(); })
                        .describe("Shows how long you have been playing."));
                list.add(new Widgets.Toggle("GitHub Button", () -> net.livaddons.feature.DiscordRpc.showGithubButton,
                        v -> { net.livaddons.feature.DiscordRpc.showGithubButton = v; save(); })
                        .describe("Adds a button that opens the WitchAddons GitHub page. Discord does not show buttons on your own profile, only to others."));
                list.add(new Widgets.TextField("Application ID", () -> net.livaddons.feature.DiscordRpc.applicationId,
                        v -> { net.livaddons.feature.DiscordRpc.applicationId = v == null ? "" : v.trim(); save(); }, 24)
                        .describe("Discord application ID to use. Leave empty for the built-in one."));
            }
            case "Leap Alert" -> list.add(new Widgets.TextField("Message", () -> net.livaddons.feature.LeapAlert.message,
                    v -> { net.livaddons.feature.LeapAlert.message = v; save(); }, 100)
                    .describe("Party chat message sent when you leap. {name} = player, {class} = their class."));
            case "Item Finder" -> list.add(new Widgets.Keybind("Keybind", () -> net.livaddons.feature.ItemFinder.key,
                    v -> { net.livaddons.feature.ItemFinder.key = v; save(); })
                    .describe("The key that opens the Item Finder."));
            case "Door Highlight" -> addDoorHighlightWidgets(list);
            case "Better Party Finder" -> addPartyFinderWidgets(list);
            case "Salvage Overlay" -> {
                list.add(argbPicker("Highlight Color", () -> net.livaddons.feature.SalvageOverlay.highlightColor,
                        v -> net.livaddons.feature.SalvageOverlay.highlightColor = v));
                list.add(argbPicker("50% stats Color", () -> net.livaddons.feature.SalvageOverlay.base50Color,
                        v -> net.livaddons.feature.SalvageOverlay.base50Color = v));
            }
            case "Terminal Solver" -> addTerminalWidgets(list);
            case "Storage Overlay" -> addStorageWidgets(list);
            case "Terminals GUI" -> list.add(new Widgets.Toggle("Clear Background",
                    FeatureSettings::terminalsGuiClearBackground, FeatureSettings::setTerminalsGuiClearBackground));
            case "Cosmetics" -> {
                list.add(new Widgets.TextField("Nickname", () -> nickname, value -> nickname = value, 20));
                list.add(new Widgets.ColorPicker("Gradient Start", () -> startColor, value -> startColor = value));
                list.add(new Widgets.ColorPicker("Gradient End", () -> endColor, value -> endColor = value));
                list.add(new Widgets.Toggle("Bold", () -> bold, value -> bold = value));
                list.add(new Widgets.Toggle("Italic", () -> italic, value -> italic = value));
                list.add(new Widgets.Slider("Name Scale", () -> Math.round(visualHeight * 100),
                        value -> visualHeight = value / 100f, 50, 200, "%"));
                list.add(new Widgets.Preview(() -> TextGradientUtil.buildGradientText(
                        nickname.isEmpty() ? "Preview" : nickname, hex(startColor), hex(endColor), bold, italic)));
                list.add(new Widgets.Button("Save & Sync", () -> syncing ? "Syncing..." : "Save & Sync",
                        this::saveCosmetics).describe("Uploads your nickname and gradient so other players see it."));
                list.add(new Widgets.Label(() -> status));
            }
            case "Click GUI" -> {
                list.add(new Widgets.ColorPicker("Accent Color", FeatureSettings::guiAccent,
                        value -> FeatureSettings.setGuiColors(hex(value),
                                FeatureSettings.colorHex(FeatureSettings.guiHeader()),
                                FeatureSettings.colorHex(FeatureSettings.guiBody())))
                        .describe("The accent color used by the whole ClickGui."));
                list.add(new Widgets.Button("Open HUD Editor", this::openHudEditor)
                        .describe("Change the position of your HUD elements."));
                list.add(new Widgets.Button("Reset Settings", () -> FeatureSettings.setGuiColors("#63B0D9",
                        FeatureSettings.colorHex(FeatureSettings.guiHeader()),
                        FeatureSettings.colorHex(FeatureSettings.guiBody())))
                        .describe("Reverts settings back to their original values."));
            }
            default -> {
            }
        }
        return list;
    }

    private static Widgets.Widget showIf(Widgets.Widget widget, java.util.function.BooleanSupplier condition) {
        widget.visible = condition;
        return widget;
    }

    private static void save() {
        FeatureSettings.save();
    }

    private void addLeapMenuWidgets(List<Widgets.Widget> list) {
        java.util.function.BooleanSupplier custom = () -> LeapMenu.customLeapMenu;
        list.add(new Widgets.Section("Custom Menu"));
        list.add(new Widgets.Toggle("Leap Menu", () -> LeapMenu.customLeapMenu,
                v -> { LeapMenu.customLeapMenu = v; save(); }));
        list.add(showIf(new Widgets.Dropdown("Render Mode", new String[]{"Default", "Wheel"},
                () -> LeapMenu.renderMode, v -> { LeapMenu.renderMode = v; save(); })
                .describe("Default is the standard 2x2 grid leap menu. Wheel shows all 5 players including yourself, so the order stays the same when you change class."),
                custom));
        list.add(new Widgets.Dropdown("Leap Order", new String[]{"A-Z Class", "A-Z Name", "Odin Sorting", "No Sorting"},
                () -> LeapMenu.sorting, v -> { LeapMenu.sorting = v; save(); }).describe("How to sort the leap menu."));
        list.add(new Widgets.Toggle("Left Click Only", () -> LeapMenu.leftClickOnly,
                v -> { LeapMenu.leftClickOnly = v; save(); }).describe("Prevents leaping unless clicked with left mouse button"));
        list.add(showIf(new Widgets.Section("Default"), custom));
        list.add(showIf(new Widgets.Slider("Menu Scale", () -> LeapMenu.scale,
                v -> { LeapMenu.scale = v; save(); }, 30, 100, ""), custom));
        list.add(showIf(new Widgets.Toggle("Show Last Door Opener", () -> LeapMenu.showLastDoorOpener,
                v -> { LeapMenu.showLastDoorOpener = v; save(); }), custom));
        list.add(showIf(new Widgets.Toggle("Tint Dead Players", () -> LeapMenu.tintDeadPlayers,
                v -> { LeapMenu.tintDeadPlayers = v; save(); }), custom));
        list.add(showIf(new Widgets.Section("Leap Keybinds"), custom));
        list.add(showIf(new Widgets.Toggle("Leap Keybinds", () -> LeapMenu.leapKeybinds,
                v -> { LeapMenu.leapKeybinds = v; save(); }), custom));
        java.util.function.BooleanSupplier keys = () -> LeapMenu.customLeapMenu && LeapMenu.leapKeybinds;
        list.add(showIf(new Widgets.Dropdown("Mode", new String[]{"Corners", "Class"},
                () -> LeapMenu.keybindMode, v -> { LeapMenu.keybindMode = v; save(); }), keys));
        for (int i = 0; i < LeapMenu.slotKeys.length; i++) {
            final int index = i;
            list.add(showIf(new Widgets.Keybind("Slot " + (i + 1), () -> LeapMenu.slotKeys[index],
                    v -> { LeapMenu.slotKeys[index] = v; save(); }), () -> keys.getAsBoolean() && LeapMenu.keybindMode == 0));
        }
        String[] classes = {"Archer", "Berserk", "Healer", "Mage", "Tank"};
        for (int i = 0; i < classes.length; i++) {
            final int index = i;
            list.add(showIf(new Widgets.Keybind(classes[i], () -> LeapMenu.classKeys[index],
                    v -> { LeapMenu.classKeys[index] = v; save(); }), () -> keys.getAsBoolean() && LeapMenu.keybindMode == 1));
        }
        list.add(new Widgets.Section("Extras"));
        list.add(new Widgets.Toggle("Announce Leap", () -> LeapMenu.announceSpiritLeaps,
                v -> { LeapMenu.announceSpiritLeaps = v; save(); }));
        list.add(showIf(new Widgets.TextField("Leap Message", () -> LeapMenu.leapMessage,
                v -> { LeapMenu.leapMessage = v; save(); }, 100).describe("replaces {name} with the player name"),
                () -> LeapMenu.announceSpiritLeaps));
        list.add(new Widgets.Toggle("Hide Players", () -> LeapMenu.hideAfterLeap,
                v -> { LeapMenu.hideAfterLeap = v; save(); }).describe("Hides players for a certain amount of time after you leap"));
        list.add(showIf(new Widgets.DecimalSlider("Hide Time", () -> LeapMenu.hideTime,
                v -> { LeapMenu.hideTime = v; save(); }, 0.5, 5.0, 0.1), () -> LeapMenu.hideAfterLeap));
    }

    private void addEtherwarpWidgets(List<Widgets.Widget> list) {
        java.util.function.BooleanSupplier show = () -> net.livaddons.feature.Etherwarp.showGuess;
        list.add(new Widgets.Toggle("Show Guess", () -> net.livaddons.feature.Etherwarp.showGuess,
                v -> { net.livaddons.feature.Etherwarp.showGuess = v; save(); })
                .describe("Shows where Etherwarp will take you."));
        list.add(showIf(argbPicker("Success Color", () -> net.livaddons.feature.Etherwarp.successColor,
                v -> net.livaddons.feature.Etherwarp.successColor = v), show));
        list.add(showIf(new Widgets.Toggle("Show when failed", () -> net.livaddons.feature.Etherwarp.showFail,
                v -> { net.livaddons.feature.Etherwarp.showFail = v; save(); })
                .describe("Shows the box even when the guess failed."), show));
        list.add(showIf(argbPicker("Fail Color", () -> net.livaddons.feature.Etherwarp.failColor,
                v -> net.livaddons.feature.Etherwarp.failColor = v),
                () -> net.livaddons.feature.Etherwarp.showGuess && net.livaddons.feature.Etherwarp.showFail));
        list.add(showIf(new Widgets.Dropdown("Box Style", new String[]{"Filled", "Outline", "Filled Outline"},
                () -> net.livaddons.feature.Etherwarp.boxStyle,
                v -> { net.livaddons.feature.Etherwarp.boxStyle = v; save(); }), show));
        list.add(showIf(new Widgets.Toggle("Use Server Position", () -> net.livaddons.feature.Etherwarp.useServerPosition,
                v -> { net.livaddons.feature.Etherwarp.useServerPosition = v; save(); })
                .describe("Uses the server position for etherwarp instead of the client position."), show));
        list.add(showIf(new Widgets.Toggle("Full Block", () -> net.livaddons.feature.Etherwarp.fullBlock,
                v -> { net.livaddons.feature.Etherwarp.fullBlock = v; save(); })
                .describe("Renders the 1x1x1 block instead of its actual size."), show));
        list.add(showIf(new Widgets.Toggle("Through Walls", () -> net.livaddons.feature.Etherwarp.throughWalls,
                v -> { net.livaddons.feature.Etherwarp.throughWalls = v; save(); })
                .describe("Renders the box through walls."), show));
    }

    private void addParticleWidgets(List<Widgets.Widget> list) {
        list.add(new Widgets.Toggle("Hide All", () -> net.livaddons.feature.Particles.hideAll,
                v -> { net.livaddons.feature.Particles.hideAll = v; save(); })
                .describe("Hides every particle, ignoring the list below."));
        java.util.function.BooleanSupplier listShown = () -> !net.livaddons.feature.Particles.hideAll;
        List<String> ids = net.livaddons.feature.Particles.allIds();
        String[] query = {""};
        list.add(showIf(new Widgets.TextField("Search", () -> query[0], v -> query[0] = v, 64)
                .describe("Type part of a particle name to shorten the list below."), listShown));
        list.add(new Widgets.Section("Shown Particles"));
        list.add(new Widgets.Label(() -> listShown.getAsBoolean()
                && ids.stream().noneMatch(id -> particleMatches(id, query[0])) ? "§7No particles found." : ""));
        for (String id : ids) {
            list.add(showIf(new Widgets.Toggle(net.livaddons.feature.Particles.displayName(id),
                    () -> !net.livaddons.feature.Particles.HIDDEN.contains(id),
                    v -> {
                        if (v) net.livaddons.feature.Particles.HIDDEN.remove(id);
                        else net.livaddons.feature.Particles.HIDDEN.add(id);
                        save();
                    }).describe(id), () -> listShown.getAsBoolean() && particleMatches(id, query[0])));
        }
    }

    /** Matches the shown name as well as the id, so both "angry villager" and "angry_villager" work. */
    private static boolean particleMatches(String id, String query) {
        String text = (net.livaddons.feature.Particles.displayName(id) + " " + id).toLowerCase(java.util.Locale.ROOT);
        return net.livaddons.feature.ItemFinder.matches(text, query);
    }

    private void addDoorHighlightWidgets(List<Widgets.Widget> list) {
        list.add(new Widgets.Toggle("Announce Key Spawn", () -> net.livaddons.feature.DoorHighlight.announceKeySpawn,
                v -> { net.livaddons.feature.DoorHighlight.announceKeySpawn = v; save(); })
                .describe("Announces when a key is spawned."));
        list.add(argbPicker("Door Highlight Color", () -> net.livaddons.feature.DoorHighlight.doorColor,
                v -> net.livaddons.feature.DoorHighlight.doorColor = v));
        list.add(argbPicker("Openable Door Color", () -> net.livaddons.feature.DoorHighlight.openableColor,
                v -> net.livaddons.feature.DoorHighlight.openableColor = v));
        list.add(argbPicker("Wither Color", () -> net.livaddons.feature.DoorHighlight.witherColor,
                v -> net.livaddons.feature.DoorHighlight.witherColor = v));
        list.add(argbPicker("Blood Color", () -> net.livaddons.feature.DoorHighlight.bloodColor,
                v -> net.livaddons.feature.DoorHighlight.bloodColor = v));
    }

    private void addPartyFinderWidgets(List<Widgets.Widget> list) {
        java.util.function.BooleanSupplier autoKick = () -> net.livaddons.feature.BetterPartyFinder.autoKickToggle;
        list.add(new Widgets.Toggle("Stats display", () -> net.livaddons.feature.BetterPartyFinder.statsDisplay,
                v -> { net.livaddons.feature.BetterPartyFinder.statsDisplay = v; save(); })
                .describe("Displays stats of players who join your party"));
        list.add(showIf(new Widgets.Toggle("Send Kick Line", () -> net.livaddons.feature.BetterPartyFinder.sendKickLine,
                v -> { net.livaddons.feature.BetterPartyFinder.sendKickLine = v; save(); })
                .describe("Sends a line in party chat to kick a player."), () -> net.livaddons.feature.BetterPartyFinder.statsDisplay));
        list.add(new Widgets.Toggle("Auto Kick", autoKick,
                v -> { net.livaddons.feature.BetterPartyFinder.autoKickToggle = v; save(); })
                .describe("Automatically kicks players who don't meet requirements."));
        list.add(showIf(new Widgets.Dropdown("Floor", net.livaddons.feature.BetterPartyFinder.FLOORS,
                () -> net.livaddons.feature.BetterPartyFinder.floor,
                v -> { net.livaddons.feature.BetterPartyFinder.floor = v; save(); })
                .describe("Determines which floor to check pb."), autoKick));
        list.add(showIf(new Widgets.Toggle("Master Mode", () -> net.livaddons.feature.BetterPartyFinder.mmToggle,
                v -> { net.livaddons.feature.BetterPartyFinder.mmToggle = v; save(); })
                .describe("Use master mode times"), autoKick));
        list.add(showIf(new Widgets.Toggle("Inform Kicked", () -> net.livaddons.feature.BetterPartyFinder.informKicked,
                v -> { net.livaddons.feature.BetterPartyFinder.informKicked = v; save(); })
                .describe("Informs the player why they were kicked."), autoKick));
        list.add(showIf(new Widgets.Slider("Minimum PB", () -> net.livaddons.feature.BetterPartyFinder.maximumSeconds,
                v -> { net.livaddons.feature.BetterPartyFinder.maximumSeconds = Math.round(v / 5f) * 5; save(); }, 60, 480, "s")
                .describe("Minimum amount of seconds before kicking."), autoKick));
        list.add(showIf(new Widgets.Slider("Minimum Secrets", () -> net.livaddons.feature.BetterPartyFinder.secretsMin,
                v -> { net.livaddons.feature.BetterPartyFinder.secretsMin = v; save(); }, 0, 200, "k")
                .describe("Secret minimum in thousands for kicking."), autoKick));
        list.add(showIf(new Widgets.Slider("Magical Power", () -> net.livaddons.feature.BetterPartyFinder.magicalPowerReq,
                v -> { net.livaddons.feature.BetterPartyFinder.magicalPowerReq = Math.round(v / 20f) * 20; save(); }, 0, 2000, "")
                .describe("Magical power minimum for kicking."), autoKick));
        list.add(showIf(new Widgets.Toggle("Api Off Kick", () -> net.livaddons.feature.BetterPartyFinder.apiOffKick,
                v -> { net.livaddons.feature.BetterPartyFinder.apiOffKick = v; save(); })
                .describe("Kicks if the player's api is off. If this setting is disabled, it will ignore the item check when players have api disabled."), autoKick));
        list.add(showIf(new Widgets.Toggle("Kick Cache", () -> net.livaddons.feature.BetterPartyFinder.kickCache,
                v -> { net.livaddons.feature.BetterPartyFinder.kickCache = v; save(); })
                .describe("Caches kicked players to automatically kick when they attempt to rejoin."), autoKick));
        list.add(showIf(new Widgets.Button("Clear Cache", net.livaddons.feature.BetterPartyFinder::clearCache)
                .describe("Clears the kick list cache."),
                () -> net.livaddons.feature.BetterPartyFinder.autoKickToggle && net.livaddons.feature.BetterPartyFinder.kickCache));
    }

    /** Color picker for an ARGB setting that keeps the existing alpha. */
    private static Widgets.Widget argbPicker(String name, java.util.function.IntSupplier getter, java.util.function.IntConsumer setter) {
        return new Widgets.ColorPicker(name, () -> getter.getAsInt() & 0xFFFFFF,
                rgb -> { setter.accept((getter.getAsInt() & 0xFF000000) | (rgb & 0xFFFFFF)); save(); });
    }

    private void addTerminalWidgets(List<Widgets.Widget> list) {
        list.add(new Widgets.Section("Toggles"));
        list.add(new Widgets.Toggle("Red-Green", () -> TerminalGui.redGreenTerm, v -> { TerminalGui.redGreenTerm = v; save(); }));
        list.add(new Widgets.Toggle("Colors", () -> TerminalGui.colorsTerm, v -> { TerminalGui.colorsTerm = v; save(); }));
        list.add(new Widgets.Toggle("Start-With", () -> TerminalGui.startsWithTerm, v -> { TerminalGui.startsWithTerm = v; save(); }));
        list.add(new Widgets.Toggle("Rubix", () -> TerminalGui.rubixTerm, v -> { TerminalGui.rubixTerm = v; save(); }));
        list.add(new Widgets.Toggle("Numbers", () -> TerminalGui.numbersTerm, v -> { TerminalGui.numbersTerm = v; save(); }));
        list.add(new Widgets.Toggle("Melody", () -> TerminalGui.melodyTerm, v -> { TerminalGui.melodyTerm = v; save(); }));
        list.add(new Widgets.Section("Sounds"));
        list.add(new Widgets.Toggle("Terminal Sounds", () -> TerminalGui.soundsEnabled, v -> { TerminalGui.soundsEnabled = v; save(); }));
        list.add(new Widgets.Section("Settings"));
        list.add(new Widgets.DecimalSlider("Custom Menu's Scale", () -> TerminalGui.scale,
                v -> { TerminalGui.scale = v; save(); }, 0.1, 2.0, 0.01));
        list.add(new Widgets.DecimalSlider("Slot Gap", () -> TerminalGui.slotGap,
                v -> { TerminalGui.slotGap = v; save(); }, 0.0, 8.0, 0.5));
        list.add(new Widgets.DecimalSlider("Padding", () -> TerminalGui.padding,
                v -> { TerminalGui.padding = v; save(); }, 0.0, 12.0, 0.5));
        list.add(new Widgets.Dropdown("Slot Style", new String[]{"Rect", "Bordered-Rect", "Button"},
                () -> TerminalGui.slotStyle, v -> { TerminalGui.slotStyle = v; save(); }));
        list.add(new Widgets.Slider("First Click delay", () -> TerminalGui.fcDelay,
                v -> { TerminalGui.fcDelay = v; save(); }, 0, 400, "ms")
                .describe("The delay for how long a terminal will block clicks when you open it"));
        list.add(new Widgets.Slider("Break Timeout", () -> TerminalGui.breakTimeout,
                v -> { TerminalGui.breakTimeout = v; save(); }, 300, 800, "ms")
                .describe("How long should the solver wait for a click to be confirmed by hypixel"));
        list.add(new Widgets.Slider("Max CPS", () -> TerminalGui.maxCps,
                v -> { TerminalGui.maxCps = v; save(); }, 1, 20, " CPS")
                .describe("How many drop button presses should register in a second"));
        list.add(argbPicker("Background Color", () -> TerminalGui.backgroundColor, v -> TerminalGui.backgroundColor = v));
        list.add(argbPicker("Border Color", () -> TerminalGui.borderColor, v -> TerminalGui.borderColor = v));
        list.add(new Widgets.Toggle("Rainbow Border", () -> TerminalGui.rainbowBorder, v -> { TerminalGui.rainbowBorder = v; save(); })
                .describe("Animate a rainbow gradient around the terminal menu. Opacity follows Border Color."));
        list.add(showIf(new Widgets.DecimalSlider("Rainbow Border Speed", () -> TerminalGui.rainbowBorderSpeed,
                v -> { TerminalGui.rainbowBorderSpeed = v; save(); }, 0.1, 3.0, 0.1), () -> TerminalGui.rainbowBorder));
        list.add(argbPicker("Title Text Color", () -> TerminalGui.titleColor, v -> TerminalGui.titleColor = v));
        list.add(argbPicker("Overlay Text Color", () -> TerminalGui.overlayTextColor, v -> TerminalGui.overlayTextColor = v));
        list.add(argbPicker("Solution Color", () -> TerminalGui.solutionColor, v -> TerminalGui.solutionColor = v));
        list.add(showIf(new Widgets.Section("Rubix"), () -> TerminalGui.rubixTerm));
        list.add(showIf(argbPicker("Rubix: Positive (+)", () -> TerminalGui.positiveColor, v -> TerminalGui.positiveColor = v),
                () -> TerminalGui.rubixTerm));
        list.add(showIf(argbPicker("Rubix: Negative (-)", () -> TerminalGui.negativeColor, v -> TerminalGui.negativeColor = v),
                () -> TerminalGui.rubixTerm));
        list.add(showIf(new Widgets.Section("Numbers"), () -> TerminalGui.numbersTerm));
        list.add(showIf(new Widgets.Toggle("Show Numbers", () -> TerminalGui.showNumbers,
                v -> { TerminalGui.showNumbers = v; save(); }), () -> TerminalGui.numbersTerm));
        list.add(showIf(argbPicker("1st Click Color", () -> TerminalGui.firstColor, v -> TerminalGui.firstColor = v),
                () -> TerminalGui.numbersTerm));
        list.add(showIf(argbPicker("2nd Click Color", () -> TerminalGui.secondColor, v -> TerminalGui.secondColor = v),
                () -> TerminalGui.numbersTerm));
        list.add(showIf(argbPicker("3rd Click Color", () -> TerminalGui.thirdColor, v -> TerminalGui.thirdColor = v),
                () -> TerminalGui.numbersTerm));
        list.add(showIf(new Widgets.Section("Melody"), () -> TerminalGui.melodyTerm));
        list.add(showIf(argbPicker("Melody: Column", () -> TerminalGui.columnColor, v -> TerminalGui.columnColor = v),
                () -> TerminalGui.melodyTerm));
        list.add(showIf(argbPicker("Melody: Indicator", () -> TerminalGui.indicatorColor, v -> TerminalGui.indicatorColor = v),
                () -> TerminalGui.melodyTerm));
        list.add(showIf(argbPicker("Melody: Wrong", () -> TerminalGui.wrongColor, v -> TerminalGui.wrongColor = v),
                () -> TerminalGui.melodyTerm));
    }

    private void addMimicWidgets(List<Widgets.Widget> list) {
        list.add(new Widgets.Toggle("Send Mimic Message", () -> net.livaddons.feature.dungeon.DungeonScore.announceMimic,
                v -> { net.livaddons.feature.dungeon.DungeonScore.announceMimic = v; save(); })
                .describe("Toggles the mimic killed message."));
        list.add(new Widgets.Toggle("Send Prince Message", () -> net.livaddons.feature.dungeon.DungeonScore.announcePrince,
                v -> { net.livaddons.feature.dungeon.DungeonScore.announcePrince = v; save(); })
                .describe("Toggles the prince killed message."));
        list.add(new Widgets.Toggle("Send Bat Message", () -> net.livaddons.feature.dungeon.DungeonScore.announceBat,
                v -> { net.livaddons.feature.dungeon.DungeonScore.announceBat = v; save(); })
                .describe("Toggles the bat killed message."));
        list.add(new Widgets.Toggle("Mark Trapped Chests", () -> net.livaddons.feature.Mimic.markTrappedChests,
                v -> { net.livaddons.feature.Mimic.markTrappedChests = v; save(); })
                .describe("Tints trapped chests red on floors 6 and 7 until the mimic is killed."));
    }

    private void addRagnarockWidgets(List<Widgets.Widget> list) {
        list.add(new Widgets.Toggle("Cast alert", () -> net.livaddons.feature.Ragnarock.castAlert,
                v -> { net.livaddons.feature.Ragnarock.castAlert = v; save(); }).describe("Alerts when you cast Ragnarock."));
        list.add(new Widgets.Toggle("Cancel alert", () -> net.livaddons.feature.Ragnarock.cancelAlert,
                v -> { net.livaddons.feature.Ragnarock.cancelAlert = v; save(); }).describe("Alerts when Ragnarock is cancelled."));
        list.add(new Widgets.Toggle("Strength gained", () -> net.livaddons.feature.Ragnarock.strengthGained,
                v -> { net.livaddons.feature.Ragnarock.strengthGained = v; save(); }).describe("Shows Ragnarock strength gained."));
        list.add(showIf(new Widgets.Toggle("Announce strength", () -> net.livaddons.feature.Ragnarock.announceStrength,
                v -> { net.livaddons.feature.Ragnarock.announceStrength = v; save(); })
                .describe("Announce gained strength in party chat"), () -> net.livaddons.feature.Ragnarock.strengthGained));
    }

    private void addMapInfoWidgets(List<Widgets.Widget> list) {
        list.add(new Widgets.Toggle("300 Score Alert", () -> MapInfo.scoreAlert,
                v -> { MapInfo.scoreAlert = v; save(); }).describe("Sends elapsed time in chat when 300 score is reached and a title."));
        list.add(new Widgets.Toggle("Highlight Portal", () -> MapInfo.highlightPortal,
                v -> { MapInfo.highlightPortal = v; save(); }).describe("Highlights the blood room portal when 300 score is reached."));
        list.add(new Widgets.Toggle("Disable in boss", () -> MapInfo.disableInBoss,
                v -> { MapInfo.disableInBoss = v; save(); }).describe("Disables the information display when you're in boss."));

        list.add(new Widgets.Section("Room Secrets"));
        list.add(new Widgets.Toggle("Room Secrets", () -> MapInfo.ROOM_SECRETS_HUD.enabled,
                v -> { MapInfo.ROOM_SECRETS_HUD.enabled = v; save(); }).describe("Displays the number of secrets in the current room."));

        java.util.function.BooleanSupplier full = () -> MapInfo.FULL_HUD.enabled;
        list.add(new Widgets.Section("Full Hud"));
        list.add(new Widgets.Toggle("Full Hud", () -> MapInfo.FULL_HUD.enabled,
                v -> { MapInfo.FULL_HUD.enabled = v; save(); }).describe("Displays a full hud with score, secrets, crypts, and mimic info."));
        list.add(showIf(new Widgets.Toggle("Include Remaining", () -> MapInfo.includeRemaining,
                v -> { MapInfo.includeRemaining = v; save(); }).describe("Adds remaining to the secrets display."), full));
        list.add(showIf(new Widgets.Dropdown("Remaining Secrets", MapInfo.SECRET_COUNT, () -> MapInfo.remainingSecrets,
                v -> { MapInfo.remainingSecrets = v; save(); }).describe("Display minimum secrets or secrets until s+."),
                () -> MapInfo.FULL_HUD.enabled && !MapInfo.includeRemaining));
        list.add(showIf(new Widgets.Slider("Width", () -> MapInfo.fullWidth,
                v -> { MapInfo.fullWidth = v; save(); }, 140, 200, "").describe("The width of the hud."), full));
        list.add(showIf(new Widgets.Dropdown("Deaths", MapInfo.DEATH_DISPLAY, () -> MapInfo.deathDisplay,
                v -> { MapInfo.deathDisplay = v; save(); })
                .describe("Display deaths or unfound secrets. (Unfound secrets are secrets the team has not found yet.)"), full));
        list.add(showIf(new Widgets.Toggle("Background", () -> MapInfo.background,
                v -> { MapInfo.background = v; save(); }).describe("Draws a background behind the hud."), full));
        list.add(showIf(argbPicker("Background Color", () -> MapInfo.backgroundColor, v -> MapInfo.backgroundColor = v)
                .describe("The color of the background."), () -> MapInfo.FULL_HUD.enabled && MapInfo.background));

        list.add(new Widgets.Button("Open HUD Editor", this::openHudEditor)
                .describe("Drag the HUDs to move them and scroll over them to resize."));
    }

    private void addInvincibilityWidgets(List<Widgets.Widget> list) {
        list.add(new Widgets.Toggle("Invincibility Alert", () -> InvincibilityTimer.alert,
                v -> { InvincibilityTimer.alert = v; save(); }).describe("Plays a sound and shows a title when you get invincibility."));
        list.add(new Widgets.Toggle("Announce Invincibility", () -> InvincibilityTimer.announce,
                v -> { InvincibilityTimer.announce = v; save(); }).describe("Says in party chat when you get invincibility."));
        list.add(new Widgets.Toggle("Only In Dungeons", () -> InvincibilityTimer.onlyInDungeons,
                v -> { InvincibilityTimer.onlyInDungeons = v; save(); }).describe("Only tracks invincibility while you are in a dungeon."));

        list.add(new Widgets.Section("HUD"));
        list.add(new Widgets.Toggle("Show HUD", () -> InvincibilityTimer.HUD.enabled,
                v -> { InvincibilityTimer.HUD.enabled = v; save(); }).describe("Shows the timers on screen. Move it with GUI Positions."));
        list.add(new Widgets.Toggle("Show Spirit Mask", () -> InvincibilityTimer.showSpirit,
                v -> { InvincibilityTimer.showSpirit = v; save(); }).describe("Shows the Spirit Mask in the HUD."));
        list.add(new Widgets.Toggle("Show Bonzo Mask", () -> InvincibilityTimer.showBonzo,
                v -> { InvincibilityTimer.showBonzo = v; save(); }).describe("Shows the Bonzo Mask in the HUD."));
        list.add(new Widgets.Toggle("Show Phoenix Pet", () -> InvincibilityTimer.showPhoenix,
                v -> { InvincibilityTimer.showPhoenix = v; save(); }).describe("Shows the Phoenix Pet in the HUD."));
        list.add(new Widgets.Toggle("Show In Boss", () -> InvincibilityTimer.onlyInBoss,
                v -> { InvincibilityTimer.onlyInBoss = v; save(); }).describe("Only shows the timers during dungeon boss fights."));
        list.add(new Widgets.Dropdown("Show", InvincibilityTimer.SHOW_WHEN, () -> InvincibilityTimer.showWhen,
                v -> { InvincibilityTimer.showWhen = v; save(); }).describe("Controls when each item is shown."));
        list.add(argbPicker("Equipped Mask", () -> InvincibilityTimer.equippedMaskColor,
                v -> InvincibilityTimer.equippedMaskColor = v).describe("Color of the mark next to the mask you are wearing."));

        list.add(new Widgets.Section("Cooldown On Item"));
        list.add(new Widgets.Toggle("Show on Item", () -> InvincibilityTimer.showOnItem,
                v -> { InvincibilityTimer.showOnItem = v; save(); }).describe("Shows the cooldown on Spirit and Bonzo masks in your inventory."));
        list.add(showIf(new Widgets.Toggle("Display As Durability", () -> InvincibilityTimer.durability,
                v -> { InvincibilityTimer.durability = v; save(); }).describe("On: a durability bar. Off: a colored overlay that shrinks."),
                () -> InvincibilityTimer.showOnItem));
        list.add(showIf(argbPicker("Cooldown Color", () -> InvincibilityTimer.cooldownColor,
                v -> InvincibilityTimer.cooldownColor = v).describe("Color of the cooldown."), () -> InvincibilityTimer.showOnItem));
    }

    private void addMageBeamWidgets(List<Widgets.Widget> list) {
        list.add(new Widgets.Slider("Duration", () -> MageBeam.duration,
                v -> { MageBeam.duration = v; save(); }, 1, 100, " ticks").describe("The duration of the beam in ticks."));
        list.add(argbPicker("Color", () -> MageBeam.color, v -> MageBeam.color = v).describe("The color of the beam."));
        list.add(new Widgets.Slider("Opacity", () -> MageBeam.opacity,
                v -> { MageBeam.opacity = v; save(); }, 0, 100, "%").describe("How see-through the beam is. 100% is solid."));
        list.add(new Widgets.Toggle("Depth Check", () -> MageBeam.depthCheck,
                v -> { MageBeam.depthCheck = v; save(); }).describe("Hides the beam behind blocks. Turn off to see it through walls."));
        list.add(new Widgets.Toggle("Hide Particles", () -> MageBeam.hideParticles,
                v -> { MageBeam.hideParticles = v; save(); }).describe("Hides the firework particles the beam is made of."));
        list.add(new Widgets.Slider("Min Points", () -> MageBeam.minPoints,
                v -> { MageBeam.minPoints = v; save(); }, 2, 10, "").describe("Minimum number of particles needed to draw a beam."));
    }

    private void addBloodCampWidgets(List<Widgets.Widget> list) {
        list.add(new Widgets.Toggle("Move Alert", () -> BloodCamp.moveAlert,
                v -> { BloodCamp.moveAlert = v; save(); }).describe("Sends a message and shows a title when the Watcher will move."));
        list.add(new Widgets.Toggle("Move HUD", () -> BloodCamp.MOVE_HUD.enabled,
                v -> { BloodCamp.MOVE_HUD.enabled = v; save(); }).describe("Displays the time until the Watcher moves. Move it with GUI Positions."));
        list.add(new Widgets.Toggle("Watcher Bar", () -> BloodCamp.watcherBar,
                v -> { BloodCamp.watcherBar = v; save(); }).describe("Shows how many mobs the Watcher has left on its boss bar."));

        java.util.function.BooleanSupplier assist = () -> BloodCamp.bloodAssist;
        list.add(new Widgets.Section("Blood Assist"));
        list.add(new Widgets.Toggle("Blood Camp Assist", () -> BloodCamp.bloodAssist,
                v -> { BloodCamp.bloodAssist = v; save(); }).describe("Draws boxes where the mobs spawning in the blood room will stop."));
        list.add(showIf(argbPicker("Spawn Color", () -> BloodCamp.spawnColor, v -> BloodCamp.spawnColor = v)
                .describe("Color of the box where the mob will spawn."), assist));
        list.add(showIf(argbPicker("Final Color", () -> BloodCamp.finalColor, v -> BloodCamp.finalColor = v)
                .describe("Color of the box once the mob and spawn boxes have merged."), assist));
        list.add(showIf(argbPicker("Position Color", () -> BloodCamp.positionColor, v -> BloodCamp.positionColor = v)
                .describe("Color of the box at the mob's current position."), assist));
        list.add(showIf(new Widgets.DecimalSlider("Box Size", () -> BloodCamp.boxSize,
                v -> { BloodCamp.boxSize = v; save(); }, 0.1, 1.0, 0.1)
                .describe("The size of the boxes. Lower values may seem less accurate."), assist));
        list.add(showIf(new Widgets.Toggle("Line", () -> BloodCamp.drawLine,
                v -> { BloodCamp.drawLine = v; save(); }).describe("Draws a line from the mob to its spawn box."), assist));
        list.add(showIf(new Widgets.Toggle("Time Left", () -> BloodCamp.drawTime,
                v -> { BloodCamp.drawTime = v; save(); })
                .describe("Time before the blood mob spawns. May be up to ~100ms off; adjust the offset if needed."), assist));

        list.add(showIf(new Widgets.Section("Advanced"), assist));
        list.add(showIf(new Widgets.Slider("Offset", () -> BloodCamp.offset,
                v -> { BloodCamp.offset = v; save(); }, -100, 100, "ms").describe("Offset to adjust the timing."), assist));
        list.add(showIf(new Widgets.Slider("Tick", () -> BloodCamp.tick,
                v -> { BloodCamp.tick = v; save(); }, 35, 41, "").describe("Tick to assume the mob spawns on."), assist));
        list.add(showIf(new Widgets.Toggle("Ping Offset", () -> BloodCamp.pingOffset,
                v -> { BloodCamp.pingOffset = v; save(); }).describe("Moves the position box ahead by your ping."), assist));
        list.add(showIf(new Widgets.Slider("Mob Box Offset", () -> BloodCamp.manualOffset,
                v -> { BloodCamp.manualOffset = v; save(); }, 0, 300, "ms").describe("Moves the position box ahead by this many milliseconds."),
                () -> BloodCamp.bloodAssist && !BloodCamp.pingOffset));
    }

    private void addTickTimerWidgets(List<Widgets.Widget> list) {
        list.add(new Widgets.Toggle("Display in Ticks", () -> TickTimers.displayInTicks,
                v -> { TickTimers.displayInTicks = v; save(); }).describe("Display the timers in ticks instead of seconds."));
        list.add(new Widgets.Toggle("Display Symbol", () -> TickTimers.symbolDisplay,
                v -> { TickTimers.symbolDisplay = v; save(); }).describe("Displays s or t after the timers."));
        list.add(new Widgets.Toggle("Show Prefix", () -> TickTimers.showPrefix,
                v -> { TickTimers.showPrefix = v; save(); }).describe("Shows the prefix of the timers."));
        for (TickTimers.Hud hud : TickTimers.HUDS) {
            list.add(new Widgets.Toggle(hud.name, () -> hud.enabled, v -> { hud.enabled = v; save(); })
                    .describe(hud.description));
            if (hud == TickTimers.GOLDOR_HUD) {
                list.add(showIf(new Widgets.Toggle("Start Timer", () -> TickTimers.startTimer,
                        v -> { TickTimers.startTimer = v; save(); })
                        .describe("Displays a timer counting down until devices and terminals can be activated."), () -> hud.enabled));
            }
        }
        list.add(new Widgets.Button("Open HUD Editor", this::openHudEditor)
                .describe("Drag the timers to move them and scroll over them to resize."));
    }

    private void addStorageWidgets(List<Widgets.Widget> list) {
        list.add(new Widgets.DecimalSlider("Scale", () -> StorageOverlay.scale,
                v -> { StorageOverlay.scale = v; save(); }, 0.5, 2.0, 0.05).describe("The scale of the menu"));
        list.add(new Widgets.Slider("Columns", () -> StorageOverlay.columns,
                v -> { StorageOverlay.columns = v; save(); }, 1, 10, "").describe("The number of max pages to show on each row"));
        list.add(new Widgets.Slider("Max Height", () -> StorageOverlay.maxHeight,
                v -> { StorageOverlay.maxHeight = v; save(); }, 80, 600, "").describe("The maximum height of the entire menu"));
        list.add(new Widgets.Slider("Scroll Speed", () -> StorageOverlay.scrollSpeed,
                v -> { StorageOverlay.scrollSpeed = v; save(); }, 1, 50, "").describe("How fast you scroll"));
        list.add(new Widgets.Toggle("Retain Scroll", () -> StorageOverlay.retainScroll,
                v -> { StorageOverlay.retainScroll = v; save(); }).describe("Keeps the scroll offset after closing the menu"));
    }

    private void addTweaksWidgets(List<Widgets.Widget> list) {
        list.add(new Widgets.Toggle("Hide Recipe Book", () -> Tweaks.hideRecipeBook,
                v -> { Tweaks.hideRecipeBook = v; save(); })
                .describe("Hides the recipe book button in inventory GUIs."));
        Widgets.Widget closeRecipeBook = new Widgets.Toggle("Close Recipe Book", () -> Tweaks.closeRecipeBook,
                v -> { Tweaks.closeRecipeBook = v; save(); })
                .describe("Also closes the recipe book screen.");
        closeRecipeBook.visible = () -> Tweaks.hideRecipeBook;
        list.add(closeRecipeBook);
        list.add(new Widgets.Toggle("Hide Item Cooldowns", () -> Tweaks.hideItemCooldowns,
                v -> { Tweaks.hideItemCooldowns = v; save(); })
                .describe("Hides the hotbar cooldown overlay for items."));
        list.add(new Widgets.Toggle("Hide Hotbar Tooltips", () -> Tweaks.hideHotbarTooltips,
                v -> { Tweaks.hideHotbarTooltips = v; save(); })
                .describe("Hides the item tooltip when switching items in hotbar."));
        list.add(new Widgets.Toggle("1.8 Held Skull", () -> Tweaks.legacyHeldSkull,
                v -> { Tweaks.legacyHeldSkull = v; save(); })
                .describe("Renders player heads held in first person with their 1.8 size, position and rotation."));
        list.add(new Widgets.Toggle("No AOTV Paths", () -> Tweaks.noAotvPaths,
                v -> { Tweaks.noAotvPaths = v; save(); })
                .describe("Prevents the Aspect of the Void from creating ghost paths and playing shovel sounds."));
    }

    private void addAnimationWidgets(List<Widgets.Widget> list) {
        list.add(new Widgets.DecimalSlider("Item Scale", () -> Animations.itemScale,
                v -> { Animations.itemScale = v; Animations.changed(); }, -1.5, 1.5, 0.05)
                .describe("0 is normal size. -0.5 is half size. 1 is double size."));
        list.add(new Widgets.DecimalSlider("X", () -> Animations.x,
                v -> { Animations.x = v; Animations.changed(); }, -2.0, 2.0, 0.01));
        list.add(new Widgets.DecimalSlider("Y", () -> Animations.y,
                v -> { Animations.y = v; Animations.changed(); }, -2.0, 2.0, 0.01));
        list.add(new Widgets.DecimalSlider("Z", () -> Animations.z,
                v -> { Animations.z = v; Animations.changed(); }, -2.0, 2.0, 0.01));
        list.add(new Widgets.DecimalSlider("Rotation X", () -> Animations.rotationX,
                v -> { Animations.rotationX = v; Animations.changed(); }, -50, 50, 1));
        list.add(new Widgets.DecimalSlider("Rotation Y", () -> Animations.rotationY,
                v -> { Animations.rotationY = v; Animations.changed(); }, -50, 50, 1));
        list.add(new Widgets.DecimalSlider("Rotation Z", () -> Animations.rotationZ,
                v -> { Animations.rotationZ = v; Animations.changed(); }, -50, 50, 1));
        list.add(new Widgets.DecimalSlider("swingX", () -> Animations.swingX,
                v -> { Animations.swingX = v; Animations.changed(); }, 0.0, 2.0, 0.01));
        list.add(new Widgets.DecimalSlider("swingY", () -> Animations.swingY,
                v -> { Animations.swingY = v; Animations.changed(); }, 0.0, 2.0, 0.01));
        list.add(new Widgets.DecimalSlider("swingZ", () -> Animations.swingZ,
                v -> { Animations.swingZ = v; Animations.changed(); }, 0.0, 2.0, 0.01));
        list.add(new Widgets.Toggle("Disable hand movement", () -> Animations.disableHandMove,
                v -> { Animations.disableHandMove = v; Animations.changed(); })
                .describe("Stops the held item from moving when you look around."));
        list.add(new Widgets.Toggle("Disable equip animation", () -> Animations.disableEquip,
                v -> { Animations.disableEquip = v; Animations.changed(); })
                .describe("Disables the equip animation when your held item changes."));
        list.add(new Widgets.Toggle("Disable swing animation", () -> Animations.disableSwingAnimation,
                v -> { Animations.disableSwingAnimation = v; Animations.changed(); })
                .describe("Disables the held item swing animation."));
        Widgets.Widget terminatorOnly = new Widgets.Toggle("Terminator Only", () -> Animations.terminatorOnly,
                v -> { Animations.terminatorOnly = v; Animations.changed(); })
                .describe("Disables the swing animation only for terminator.");
        terminatorOnly.visible = () -> Animations.disableSwingAnimation;
        list.add(terminatorOnly);
        java.util.function.BooleanSupplier swingVisible =
                () -> !(Animations.disableSwingAnimation && !Animations.terminatorOnly);
        Widgets.Widget swingSpeed = new Widgets.DecimalSlider("Swing Speed", () -> Animations.swingSpeed,
                v -> { Animations.swingSpeed = v; Animations.changed(); }, -2.0, 1.0, 0.05);
        swingSpeed.visible = swingVisible;
        list.add(swingSpeed);
        Widgets.Widget ignoreHaste = new Widgets.Toggle("Ignore Haste", () -> Animations.ignoreHaste,
                v -> { Animations.ignoreHaste = v; Animations.changed(); })
                .describe("Ignores the haste speed boost.");
        ignoreHaste.visible = swingVisible;
        list.add(ignoreHaste);
        list.add(new Widgets.Button("Reset", Animations::reset));
    }

    private static String hex(int rgb) {
        return FeatureSettings.colorHex(rgb);
    }

    // ---------------------------------------------------------------- cosmetics

    private void loadCosmetics() {
        Minecraft client = Minecraft.getInstance();
        PlayerCosmeticData data = client.player == null ? null
                : PlayerDataManager.getInstance().getCachedCosmeticData(client.player.getUUID());
        String nick = data != null && data.customNick != null ? data.customNick
                : client.player != null ? client.player.getName().getString() : "";
        nickname = nick.substring(0, Math.min(20, nick.length()));
        if (data == null) return;
        startColor = parseHex(data.colorStart, startColor);
        endColor = parseHex(data.colorEnd, endColor);
        bold = data.isBold;
        italic = data.isItalic;
        visualHeight = data.visualHeight;
        if (data.cosmetics != null) activeCosmetics.addAll(data.cosmetics);
    }

    private static int parseHex(String hex, int fallback) {
        try {
            return Integer.parseInt(hex.trim().replace("#", ""), 16) & 0xFFFFFF;
        } catch (Exception e) {
            return fallback;
        }
    }

    private void saveCosmetics() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || syncing) return;
        PlayerCosmeticData data = new PlayerCosmeticData(
                client.player.getUUID().toString(), client.player.getName().getString(), nickname,
                hex(startColor), hex(endColor), bold, italic, visualHeight, activeCosmetics);
        status = "§eSyncing...";
        syncing = true;
        ApiClient.syncProfile(data).thenAccept(result -> client.execute(() -> {
            syncing = false;
            status = (result.success() ? "§a" : "§c") + result.message();
            if (result.success()) PlayerDataManager.getInstance().updateCache(data);
        })).exceptionally(error -> {
            client.execute(() -> {
                syncing = false;
                status = "§cSync exception: " + error.getMessage();
            });
            return null;
        });
    }
}
