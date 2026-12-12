package net.livaddons.gui;

import net.livaddons.data.PlayerCosmeticData;
import net.livaddons.data.PlayerDataManager;
import net.livaddons.feature.FeatureSettings;
import net.livaddons.gui.render.SmoothRoundedRect;
import net.livaddons.gui.render.SmoothText;
import net.livaddons.net.ApiClient;
import net.livaddons.util.TextGradientUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/**
 * Single-panel settings menu rendered with the bundled Inter font and antialiased rounded shapes:
 * header, category sidebar on the left, searchable module list on the right. Left click toggles a
 * module, right click (or the arrow) opens its settings inside the same panel.
 */
public class LivAddonsScreen extends Screen {
    // Monochrome palette: black panel, grey surfaces, white as the only accent.
    private static final int TEXT = 0xFFEDEDED;
    private static final int MUTED = 0xFF9A9A9A;
    private static final int DIM = 0xFF5C5C5C;
    private static final int LINE = 0xFF222222;
    private static final int HEADER = 0xFF0E0E0E;
    private static final int BODY = 0xFF0A0A0A;
    private static final int FIELD = 0xFF0F0F0F;
    private static final int ROW = 0xFF141414;
    private static final int ROW_HOVER = 0xFF1B1B1B;
    private static final int CONTROL = 0xFF1E1E1E;
    private static final int CONTROL_HOVER = 0xFF2A2A2A;
    private static final int OFF = 0xFF333333;
    private static final int ACCENT = 0xFFFFFFFF;
    private static final int KNOB = 0xFFFFFFFF;

    private static final int RADIUS = 2;
    private static final float TITLE = 11f;
    private static final float LABEL = 9f;
    private static final float SMALL = 7.5f;

    private static final int HEADER_H = 36;
    private static final int ROW_H = 26;
    private static final int MODULE_H = 34;
    private static final int ROW_GAP = 5;
    private static final int TAB_H = 24;
    private static final int TAB_STEP = 27;
    private static final long OPEN_NS = 220_000_000L;
    private static final String[] CATEGORIES = {"General", "Dungeons", "Floor 7", "Render", "Misc"};

    private static String lastCategory = "General";
    private static String lastQuery = "";

    private String category = lastCategory;
    private String selectedModule;
    private String query = lastQuery;
    private float scroll;
    private float scrollTarget;
    private int contentHeight;
    private int left, top, panelWidth, panelHeight, sidebarWidth, contentX, contentWidth, viewTop, viewBottom;
    private long openedAt;

    private final List<Row> rows = new ArrayList<>();
    private final Map<String, Float> animations = new HashMap<>();
    private final List<String> activeCosmetics = new ArrayList<>();
    private final List<SmoothField> commandFields = new ArrayList<>();
    private SmoothField nickField;
    private SmoothField startColorField;
    private SmoothField endColorField;
    private SmoothField melodyMessageField;
    private SmoothField searchField;
    private Row draggedRow;
    private int capturingCommandKey = -1;
    private boolean cosmeticsEnabled;
    private int colorTarget;
    private boolean bold;
    private boolean italic;
    private float visualHeight = 1.0f;
    private String status = "";
    private int statusColor = MUTED;
    private boolean syncing;

    public LivAddonsScreen() {
        super(Component.literal("LivAddons"));
    }

    // ---------------------------------------------------------------- setup

    @Override
    protected void init() {
        super.init();
        layout();
        loadData();
        cosmeticsEnabled = PlayerDataManager.getInstance().areCosmeticsVisible();

        PlayerCosmeticData data = currentData();
        Minecraft client = Minecraft.getInstance();

        nickField = field("Nickname", 20);
        String nick = data != null && data.customNick != null ? data.customNick
                : client.player != null ? client.player.getName().getString() : "";
        nickField.setValue(nick.substring(0, Math.min(20, nick.length())));

        startColorField = field("#FF5555", 7);
        startColorField.setValue(data != null && data.colorStart != null ? data.colorStart : "#FF5555");

        endColorField = field("#55FFFF", 7);
        endColorField.setValue(data != null && data.colorEnd != null ? data.colorEnd : "#55FFFF");

        melodyMessageField = field("Message", 100);
        melodyMessageField.setValue(FeatureSettings.melodyAlertMessage());
        melodyMessageField.setResponder(FeatureSettings::setMelodyAlertMessage);

        searchField = field("Search modules...", 32);
        searchField.search = true;
        searchField.setValue(query);
        searchField.setResponder(value -> {
            query = value;
            lastQuery = value;
            scroll = scrollTarget = 0;
        });

        rebuildCommandFields();
    }

    private SmoothField field(String placeholder, int maxLength) {
        SmoothField box = new SmoothField(placeholder);
        box.setMaxLength(maxLength);
        box.visible = false;
        addRenderableWidget(box);
        return box;
    }

    private void layout() {
        panelWidth = Math.min(620, width - 24);
        panelHeight = Math.min(380, height - 24);
        left = (width - panelWidth) / 2;
        top = (height - panelHeight) / 2;
        sidebarWidth = Math.max(110, Math.min(150, panelWidth / 4));
        contentX = left + sidebarWidth + 12;
        contentWidth = panelWidth - sidebarWidth - 24;
        viewTop = top + HEADER_H + 40;
        viewBottom = top + panelHeight - 12;
    }

    private void loadData() {
        PlayerCosmeticData data = currentData();
        if (data == null) return;
        bold = data.isBold;
        italic = data.isItalic;
        visualHeight = data.visualHeight;
        activeCosmetics.clear();
        if (data.cosmetics != null) activeCosmetics.addAll(data.cosmetics);
    }

    private PlayerCosmeticData currentData() {
        Minecraft client = Minecraft.getInstance();
        return client.player == null ? null
                : PlayerDataManager.getInstance().getCachedCosmeticData(client.player.getUUID());
    }

    private void rebuildCommandFields() {
        setFocused(null);
        for (SmoothField box : commandFields) removeWidget(box);
        commandFields.clear();
        for (int i = 0; i < FeatureSettings.commandKeybinds().size(); i++) {
            final int index = i;
            SmoothField box = field("/command", 256);
            box.setValue(FeatureSettings.commandKeybinds().get(i).command());
            box.setResponder(value -> FeatureSettings.setCommandKeybind(index,
                    FeatureSettings.commandKeybinds().get(index).keyCode(), value));
            commandFields.add(box);
        }
    }

    // ---------------------------------------------------------------- rows

    private enum Kind { MODULE, TOGGLE, CYCLE, SLIDER, FIELD, BUTTON, KEYBIND, INFO, PREVIEW }

    private static final class Row {
        final Kind kind;
        final String label;
        String category = "";
        String note = "";
        BooleanSupplier on;
        Runnable action;
        boolean hasSettings;
        Supplier<String> value;
        IntSupplier current;
        IntConsumer setter;
        int min;
        int max;
        String suffix = "";
        SmoothField field;
        int index = -1;
        Supplier<Component> preview;
        int color = MUTED;
        int height = ROW_H;
        int x, y, w;

        Row(Kind kind, String label) {
            this.kind = kind;
            this.label = label;
        }
    }

    private Row module(String category, String name, String note, BooleanSupplier on, Runnable toggle) {
        Row row = new Row(Kind.MODULE, name);
        row.category = category;
        row.note = note;
        row.on = on;
        row.action = toggle;
        row.hasSettings = hasSettings(name);
        row.height = MODULE_H;
        return row;
    }

    private Row toggle(String label, BooleanSupplier on, Runnable action) {
        Row row = new Row(Kind.TOGGLE, label);
        row.on = on;
        row.action = action;
        return row;
    }

    private Row cycle(String label, Supplier<String> value, Runnable action) {
        Row row = new Row(Kind.CYCLE, label);
        row.value = value;
        row.action = action;
        return row;
    }

    private Row slider(String label, IntSupplier current, IntConsumer setter, int min, int max, String suffix) {
        Row row = new Row(Kind.SLIDER, label);
        row.current = current;
        row.setter = setter;
        row.min = min;
        row.max = max;
        row.suffix = suffix;
        return row;
    }

    private Row fieldRow(String label, SmoothField field) {
        Row row = new Row(Kind.FIELD, label);
        row.field = field;
        return row;
    }

    private Row button(String label, Runnable action) {
        Row row = new Row(Kind.BUTTON, label);
        row.action = action;
        return row;
    }

    private Row info(String text, int color) {
        Row row = new Row(Kind.INFO, text);
        row.color = color;
        row.height = 14;
        return row;
    }

    private Row preview(Supplier<Component> preview) {
        Row row = new Row(Kind.PREVIEW, "Preview");
        row.preview = preview;
        row.height = 30;
        return row;
    }

    private Row keybind(int index) {
        Row row = new Row(Kind.KEYBIND, "Keybind " + (index + 1));
        row.index = index;
        row.field = commandFields.get(index);
        return row;
    }

    private List<Row> allModules() {
        List<Row> list = new ArrayList<>();
        list.add(module("General", "Copy Chat", "Click chat messages to copy them",
                FeatureSettings::copyChatEnabled,
                () -> FeatureSettings.setCopyChatEnabled(!FeatureSettings.copyChatEnabled())));
        list.add(module("General", "Command Keybinds", "Run commands with your own keys", null, null));
        list.add(module("General", "Party Commands", "!commands in party chat",
                FeatureSettings::partyCommandsEnabled,
                () -> FeatureSettings.setPartyCommandsEnabled(!FeatureSettings.partyCommandsEnabled())));

        list.add(module("Dungeons", "Highlights", "Highlight entities in dungeons",
                FeatureSettings::highlightsEnabled,
                () -> FeatureSettings.setHighlightsEnabled(!FeatureSettings.highlightsEnabled())));
        list.add(module("Dungeons", "Lava to Water", "Render lava as water",
                FeatureSettings::lavaToWaterEnabled,
                () -> FeatureSettings.setLavaToWaterEnabled(!FeatureSettings.lavaToWaterEnabled())));
        list.add(module("Dungeons", "Diorite To Glass", "Replace diorite with glass",
                FeatureSettings::dioriteToGlassEnabled,
                () -> FeatureSettings.setDioriteToGlassEnabled(!FeatureSettings.dioriteToGlassEnabled())));
        list.add(module("Dungeons", "Dungeon Finish Song", "Play a song when the run ends",
                FeatureSettings::dungeonFinishSongEnabled,
                () -> FeatureSettings.setDungeonFinishSongEnabled(!FeatureSettings.dungeonFinishSongEnabled())));
        list.add(module("Dungeons", "Leap Alert", "Notify about leaps",
                FeatureSettings::leapAlertEnabled,
                () -> FeatureSettings.setLeapAlertEnabled(!FeatureSettings.leapAlertEnabled())));
        list.add(module("Dungeons", "Dungeon Map", "Show the dungeon map on screen",
                FeatureSettings::dungeonMapEnabled,
                () -> FeatureSettings.setDungeonMapEnabled(!FeatureSettings.dungeonMapEnabled())));
        list.add(module("Dungeons", "Room Clear", "Mark cleared rooms",
                FeatureSettings::roomClearEnabled,
                () -> FeatureSettings.setRoomClearEnabled(!FeatureSettings.roomClearEnabled())));

        list.add(module("Floor 7", "Terminal Waypoints", "Waypoints for terminals",
                FeatureSettings::terminalWaypointsEnabled,
                () -> FeatureSettings.setTerminalWaypointsEnabled(!FeatureSettings.terminalWaypointsEnabled())));
        list.add(module("Floor 7", "Terminal Solver", "Solve terminals",
                FeatureSettings::terminalSolverEnabled,
                () -> FeatureSettings.setTerminalSolverEnabled(!FeatureSettings.terminalSolverEnabled())));
        list.add(module("Floor 7", "Device Solver", "Solve devices",
                FeatureSettings::deviceSolverEnabled,
                () -> FeatureSettings.setDeviceSolverEnabled(!FeatureSettings.deviceSolverEnabled())));
        list.add(module("Floor 7", "Melody Alert", "Tell your party when you get melody",
                FeatureSettings::melodyAlertEnabled,
                () -> FeatureSettings.setMelodyAlertEnabled(!FeatureSettings.melodyAlertEnabled())));
        list.add(module("Floor 7", "Terminals GUI", "Custom terminal interface",
                FeatureSettings::terminalsGuiEnabled,
                () -> FeatureSettings.setTerminalsGuiEnabled(!FeatureSettings.terminalsGuiEnabled())));
        list.add(module("Floor 7", "3x3 Highlights", "Highlight the 3x3 device",
                FeatureSettings::threeByThreeHighlightsEnabled,
                () -> FeatureSettings.setThreeByThreeHighlightsEnabled(
                        !FeatureSettings.threeByThreeHighlightsEnabled())));

        list.add(module("Render", "Disable Fire", "Hide the burning overlay",
                FeatureSettings::disableFireEnabled,
                () -> FeatureSettings.setDisableFireEnabled(!FeatureSettings.disableFireEnabled())));

        list.add(module("Misc", "Cosmetics", "Custom nickname and gradient",
                () -> cosmeticsEnabled, () -> {
                    cosmeticsEnabled = !cosmeticsEnabled;
                    PlayerDataManager.getInstance().setCosmeticsVisible(cosmeticsEnabled);
                }));
        list.add(module("Misc", "Click GUI", "Colors of HUD elements", null, null));
        list.add(module("Misc", "GUI Positions", "Move HUD elements", null, null));
        return list;
    }

    private boolean hasSettings(String module) {
        return switch (module) {
            case "Copy Chat", "Command Keybinds", "Party Commands", "Highlights", "Dungeon Map", "Room Clear",
                    "Melody Alert", "Terminals GUI", "Cosmetics", "Click GUI" -> true;
            default -> false;
        };
    }

    private List<Row> settingsRows(String module) {
        List<Row> list = new ArrayList<>();
        for (Row row : allModules()) {
            if (row.label.equals(module) && row.on != null) {
                list.add(toggle("Enabled", row.on, row.action));
                break;
            }
        }
        switch (module) {
            case "Copy Chat" -> list.add(cycle("Mode", this::copyChatModeName,
                    () -> FeatureSettings.setCopyChatMode((FeatureSettings.copyChatMode() + 1) % 3)));
            case "Command Keybinds" -> {
                list.add(info("Click a key, then press one. Esc clears it.", MUTED));
                for (int i = 0; i < commandFields.size(); i++) list.add(keybind(i));
                list.add(button("+  Add keybind", () -> {
                    FeatureSettings.addCommandKeybind();
                    rebuildCommandFields();
                }));
            }
            case "Party Commands" -> {
                String[] keys = partySettingKeys();
                String[] labels = partySettingLabels();
                list.add(toggle(labels[0], FeatureSettings::partyCommandEmotesEnabled,
                        () -> FeatureSettings.setPartyCommandEmotesEnabled(
                                !FeatureSettings.partyCommandEmotesEnabled())));
                for (int i = 1; i < keys.length; i++) {
                    String key = keys[i];
                    list.add(toggle(labels[i], () -> FeatureSettings.partyCommandEnabled(key),
                            () -> FeatureSettings.setPartyCommandEnabled(key,
                                    !FeatureSettings.partyCommandEnabled(key))));
                }
            }
            case "Highlights" -> {
                list.add(cycle("Style", this::highlightStyleName,
                        () -> FeatureSettings.setHighlightsStyle((FeatureSettings.highlightsStyle() + 1) % 3)));
                addColorSliders(list, FeatureSettings::highlightsColor, this::setHighlightColorChannel);
            }
            case "Dungeon Map" -> {
                list.add(slider("Scale", FeatureSettings::dungeonMapScale,
                        FeatureSettings::setDungeonMapScale, 50, 200, "%"));
                list.add(toggle("Spinny", FeatureSettings::dungeonMapSpinny,
                        () -> FeatureSettings.setDungeonMapSpinny(!FeatureSettings.dungeonMapSpinny())));
                list.add(toggle("Clear Background", FeatureSettings::dungeonMapClearBackground,
                        () -> FeatureSettings.setDungeonMapClearBackground(
                                !FeatureSettings.dungeonMapClearBackground())));
            }
            case "Room Clear" -> list.add(cycle("Mode", this::roomClearModeName,
                    () -> FeatureSettings.setRoomClearMode((FeatureSettings.roomClearMode() + 1) % 3)));
            case "Melody Alert" -> list.add(fieldRow("Party message", melodyMessageField));
            case "Terminals GUI" -> list.add(toggle("Clear Background",
                    FeatureSettings::terminalsGuiClearBackground,
                    () -> FeatureSettings.setTerminalsGuiClearBackground(
                            !FeatureSettings.terminalsGuiClearBackground())));
            case "Cosmetics" -> {
                list.add(fieldRow("Nickname", nickField));
                list.add(fieldRow("Gradient start", startColorField));
                list.add(fieldRow("Gradient end", endColorField));
                list.add(toggle("Bold", () -> bold, () -> bold = !bold));
                list.add(toggle("Italic", () -> italic, () -> italic = !italic));
                list.add(slider("Name scale", () -> Math.round(visualHeight * 100),
                        value -> visualHeight = value / 100f, 50, 200, "%"));
                list.add(preview(() -> TextGradientUtil.buildGradientText(
                        nickField.getValue().isEmpty() ? "Preview" : nickField.getValue(),
                        startColorField.getValue(), endColorField.getValue(), bold, italic)));
                list.add(button(syncing ? "Syncing..." : "Save & sync", this::save));
                if (!status.isEmpty()) list.add(info(status, statusColor));
            }
            case "Click GUI" -> {
                list.add(cycle("Color", () -> switch (colorTarget) {
                    case 1 -> "Header";
                    case 2 -> "Background";
                    default -> "Accent";
                }, () -> colorTarget = (colorTarget + 1) % 3));
                addColorSliders(list, this::selectedGuiColor, this::setSelectedColorChannel);
                list.add(button("Reset colors",
                        () -> FeatureSettings.setGuiColors("#FFFFFF", "#0E0E0E", "#0A0A0A")));
            }
            default -> {
            }
        }
        return list;
    }

    private void addColorSliders(List<Row> list, IntSupplier color, ChannelSetter setter) {
        list.add(slider("Red", () -> (color.getAsInt() >> 16) & 255, v -> setter.set(0, v), 0, 255, ""));
        list.add(slider("Green", () -> (color.getAsInt() >> 8) & 255, v -> setter.set(1, v), 0, 255, ""));
        list.add(slider("Blue", () -> color.getAsInt() & 255, v -> setter.set(2, v), 0, 255, ""));
    }

    @FunctionalInterface
    private interface ChannelSetter {
        void set(int channel, int value);
    }

    /** Rebuilds the rows for the current view and lays them out (also positions the text fields). */
    private void refreshRows() {
        rows.clear();
        String filter = query.trim().toLowerCase(Locale.ROOT);
        if (selectedModule != null) {
            rows.addAll(settingsRows(selectedModule));
        } else if (!filter.isEmpty()) {
            for (Row row : allModules()) {
                if (row.label.toLowerCase(Locale.ROOT).contains(filter)) {
                    row.note = row.category + "  ·  " + row.note;
                    rows.add(row);
                }
            }
        } else {
            for (Row row : allModules()) if (row.category.equals(category)) rows.add(row);
        }

        contentHeight = 0;
        for (Row row : rows) contentHeight += row.height + ROW_GAP;
        contentHeight = Math.max(0, contentHeight - ROW_GAP);
        float maxScroll = Math.max(0, contentHeight - (viewBottom - viewTop));
        scrollTarget = Math.max(0, Math.min(scrollTarget, maxScroll));
        scroll = Math.max(0, Math.min(scroll, maxScroll));

        nickField.visible = false;
        startColorField.visible = false;
        endColorField.visible = false;
        melodyMessageField.visible = false;
        for (SmoothField box : commandFields) box.visible = false;
        searchField.visible = selectedModule == null;
        searchField.setX(contentX);
        searchField.setY(top + HEADER_H + 10);
        searchField.setWidth(contentWidth);

        int y = viewTop - Math.round(scroll);
        for (Row row : rows) {
            row.x = contentX;
            row.y = y;
            row.w = contentWidth;
            y += row.height + ROW_GAP;
            if (row.field == null) continue;
            int fieldY = row.y + (row.height - 18) / 2;
            if (row.kind == Kind.FIELD) {
                int fieldWidth = Math.min(200, row.w - 130);
                row.field.setX(row.x + row.w - fieldWidth - 4);
                row.field.setWidth(fieldWidth);
            } else {
                row.field.setX(row.x + 80);
                // Leave room for the Remove button on the right (its width plus margins).
                row.field.setWidth(row.w - 80 - removeButtonWidth() - 12);
            }
            row.field.setY(fieldY);
            row.field.visible = row.y >= viewTop && row.y + row.height <= viewBottom;
        }
    }

    // ---------------------------------------------------------------- rendering

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        super.extractBackground(graphics, mouseX, mouseY, delta);
        graphics.fill(0, 0, width, height, Math.round(0x70 * openEase()) << 24);
    }

    private float openEase() {
        if (openedAt == 0) openedAt = System.nanoTime();
        float t = Math.min(1f, (System.nanoTime() - openedAt) / (float) OPEN_NS);
        float rest = 1 - t;
        return 1 - rest * rest * rest;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        SmoothText.beginFrame();
        scroll += (scrollTarget - scroll) * 0.35f;
        if (Math.abs(scrollTarget - scroll) < 0.5f) scroll = scrollTarget;
        refreshRows();

        float ease = openEase();
        float scale = 0.94f + 0.06f * ease;
        float centerX = left + panelWidth / 2f;
        float centerY = top + panelHeight / 2f;
        boolean animating = ease < 1f;
        graphics.pose().pushMatrix();
        graphics.pose().translate(centerX, centerY + 8 * (1 - ease));
        graphics.pose().scale(scale, scale);
        graphics.pose().translate(-centerX, -centerY);
        try {
            int mx = animating ? -1 : mouseX;
            int my = animating ? -1 : mouseY;
            renderPanel(graphics, mx, my);
            super.extractRenderState(graphics, mx, my, delta);
        } finally {
            graphics.pose().popMatrix();
        }
    }

    private void renderPanel(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        int accent = ACCENT;
        int header = HEADER;
        int body = BODY;

        // shadow + panel
        graphics.fill(left - 1, top + 1, left + panelWidth + 1, top + panelHeight + 3, 0x40000000);
        SmoothRoundedRect.draw(graphics, left, top, panelWidth, panelHeight, RADIUS, LINE);
        SmoothRoundedRect.draw(graphics, left + 1, top + 1, panelWidth - 2, panelHeight - 2, RADIUS, body);

        // header
        SmoothRoundedRect.draw(graphics, left + 1, top + 1, panelWidth - 2, HEADER_H, RADIUS, header);
        graphics.fill(left + 1, top + HEADER_H - RADIUS, left + panelWidth - 1, top + HEADER_H, header);
        graphics.fill(left + 1, top + HEADER_H, left + panelWidth - 1, top + HEADER_H + 1, LINE);
        graphics.fill(left + 14, top + 12, left + 16, top + HEADER_H - 11, accent);
        SmoothText.draw(graphics, "LivAddons", left + 22, SmoothText.centerY(top + 1, HEADER_H, TITLE),
                TITLE, TEXT, true);
        int titleWidth = SmoothText.width("LivAddons", TITLE, true);
        SmoothText.draw(graphics, "v" + modVersion(), left + 28 + titleWidth,
                SmoothText.centerY(top + 1, HEADER_H, SMALL) + 1, SMALL, DIM);

        int closeWidth = closeWidth();
        int closeX = left + panelWidth - closeWidth - 10;
        int closeY = top + 9;
        boolean closeHover = inside(mouseX, mouseY, closeX, closeY, closeWidth, 18);
        float closeAnim = animate("close", closeHover);
        if (closeAnim > 0.01f) SmoothRoundedRect.draw(graphics, closeX, closeY, closeWidth, 18, RADIUS,
                withAlpha(CONTROL_HOVER, closeAnim));
        SmoothText.drawCentered(graphics, "Close", closeX + closeWidth / 2, SmoothText.centerY(closeY, 18, SMALL),
                SMALL, mix(MUTED, TEXT, closeAnim), false);

        // sidebar
        graphics.fill(left + sidebarWidth, top + HEADER_H + 1, left + sidebarWidth + 1,
                top + panelHeight - 1, LINE);
        SmoothText.draw(graphics, "CATEGORIES", left + 16, top + HEADER_H + 14, 6.5f, DIM, true);
        List<Row> modules = allModules();
        for (int i = 0; i < CATEGORIES.length; i++) {
            String name = CATEGORIES[i];
            int tx = left + 8;
            int ty = tabY(i);
            int tw = sidebarWidth - 16;
            boolean selected = name.equals(category) && (selectedModule != null || query.isBlank());
            boolean hover = inside(mouseX, mouseY, tx, ty, tw, TAB_H);
            float anim = animate("tab:" + name, selected || hover);
            if (anim > 0.01f) SmoothRoundedRect.draw(graphics, tx, ty, tw, TAB_H, RADIUS, withAlpha(ROW_HOVER, anim));
            if (selected) graphics.fill(tx, ty + 6, tx + 2, ty + TAB_H - 6, accent);
            SmoothText.draw(graphics, name, tx + 10, SmoothText.centerY(ty, TAB_H, LABEL), LABEL,
                    mix(MUTED, TEXT, anim));
            long enabled = modules.stream().filter(row -> row.category.equals(name) && row.on != null
                    && row.on.getAsBoolean()).count();
            long total = modules.stream().filter(row -> row.category.equals(name)).count();
            String count = enabled + "/" + total;
            SmoothText.draw(graphics, count, tx + tw - 8 - SmoothText.width(count, SMALL),
                    SmoothText.centerY(ty, TAB_H, SMALL), SMALL, DIM);
        }

        // content top bar
        int barY = top + HEADER_H + 10;
        if (selectedModule != null) {
            int backWidth = backWidth();
            boolean backHover = inside(mouseX, mouseY, contentX, barY, backWidth, 20);
            SmoothRoundedRect.draw(graphics, contentX, barY, backWidth, 20, RADIUS,
                    backHover ? CONTROL_HOVER : CONTROL);
            SmoothText.drawCentered(graphics, "Back", contentX + backWidth / 2,
                    SmoothText.centerY(barY, 20, LABEL), LABEL, backHover ? TEXT : MUTED, false);
            SmoothText.draw(graphics, selectedModule, contentX + backWidth + 12,
                    SmoothText.centerY(barY, 20, 10f), 10f, TEXT, true);
        }

        // rows
        graphics.enableScissor(contentX - 2, viewTop - 1, contentX + contentWidth + 2, viewBottom);
        for (Row row : rows) {
            if (row.y + row.height <= viewTop || row.y >= viewBottom) continue;
            renderRow(graphics, row, mouseX, mouseY, accent);
        }
        graphics.disableScissor();

        if (rows.isEmpty()) {
            SmoothText.drawCentered(graphics, query.isBlank() ? "No modules" : "No matching modules",
                    contentX + contentWidth / 2, viewTop + 40, LABEL, DIM, false);
        }

        int viewHeight = viewBottom - viewTop;
        if (contentHeight > viewHeight) {
            int barHeight = Math.max(24, viewHeight * viewHeight / contentHeight);
            int barTop = viewTop + Math.round((viewHeight - barHeight) * scroll / (contentHeight - viewHeight));
            graphics.fill(left + panelWidth - 7, barTop, left + panelWidth - 5, barTop + barHeight, OFF);
        }
    }

    private void renderRow(GuiGraphicsExtractor graphics, Row row, int mouseX, int mouseY, int accent) {
        boolean hover = mouseY >= viewTop && mouseY < viewBottom
                && inside(mouseX, mouseY, row.x, row.y, row.w, row.height);
        String key = (selectedModule == null ? "list:" : selectedModule + ":") + row.label + row.index;
        float hoverAnim = animate("hover:" + key, hover);
        int textY = SmoothText.centerY(row.y, row.height, LABEL);

        switch (row.kind) {
            case INFO -> {
                SmoothText.drawCentered(graphics, row.label, row.x + row.w / 2,
                        SmoothText.centerY(row.y, row.height, SMALL), SMALL, row.color, false);
                return;
            }
            case PREVIEW -> {
                SmoothRoundedRect.draw(graphics, row.x, row.y, row.w, row.height, RADIUS, FIELD);
                graphics.centeredText(font, row.preview.get(), row.x + row.w / 2,
                        row.y + (row.height - 8) / 2, 0xFFFFFFFF);
                return;
            }
            case BUTTON -> {
                SmoothRoundedRect.draw(graphics, row.x, row.y, row.w, row.height, RADIUS,
                        mix(CONTROL, CONTROL_HOVER, hoverAnim));
                SmoothText.drawCentered(graphics, row.label, row.x + row.w / 2, textY, LABEL,
                        mix(MUTED, TEXT, hoverAnim), false);
                return;
            }
            default -> SmoothRoundedRect.draw(graphics, row.x, row.y, row.w, row.height, RADIUS,
                    mix(ROW, ROW_HOVER, hoverAnim));
        }

        switch (row.kind) {
            case MODULE -> {
                boolean on = row.on != null && row.on.getAsBoolean();
                float onAnim = animate("on:" + key, on);
                if (row.on != null) graphics.fill(row.x, row.y + 8, row.x + 2, row.y + row.height - 8,
                        mix(OFF, accent, onAnim));
                int settingsWidth = settingsButtonWidth();
                int rightSpace = (row.hasSettings ? settingsWidth + 8 : 0) + (row.on != null ? 30 : 0) + 12;
                int titleY = row.y + 8;
                SmoothText.draw(graphics, SmoothText.fit(row.label, LABEL, row.w - rightSpace - 14),
                        row.x + 12, titleY, LABEL, row.on == null ? TEXT : mix(MUTED, TEXT, onAnim));
                SmoothText.draw(graphics, SmoothText.fit(row.note, SMALL, row.w - rightSpace - 14),
                        row.x + 12, titleY + 12, SMALL, DIM);
                int switchX = row.x + row.w - 30 - (row.hasSettings ? settingsWidth + 8 : 0);
                if (row.on != null) drawSwitch(graphics, switchX, row.y + (row.height - 10) / 2, onAnim, accent);
                if (row.hasSettings) {
                    int buttonX = row.x + row.w - settingsWidth - 6;
                    int buttonY = row.y + (row.height - 18) / 2;
                    boolean settingsHover = inside(mouseX, mouseY, buttonX, buttonY, settingsWidth, 18);
                    SmoothRoundedRect.draw(graphics, buttonX, buttonY, settingsWidth, 18, RADIUS,
                            settingsHover ? CONTROL_HOVER : CONTROL);
                    SmoothText.drawCentered(graphics, "Settings", buttonX + settingsWidth / 2,
                            SmoothText.centerY(buttonY, 18, SMALL), SMALL, settingsHover ? TEXT : MUTED, false);
                }
            }
            case TOGGLE -> {
                float onAnim = animate("on:" + key, row.on.getAsBoolean());
                SmoothText.draw(graphics, row.label, row.x + 12, textY, LABEL, mix(MUTED, TEXT, onAnim));
                drawSwitch(graphics, row.x + row.w - 30, row.y + (row.height - 10) / 2, onAnim, accent);
            }
            case CYCLE -> {
                SmoothText.draw(graphics, row.label, row.x + 12, textY, LABEL, TEXT);
                String value = row.value.get();
                int valueWidth = SmoothText.width(value, LABEL) + 18;
                int pillX = row.x + row.w - valueWidth - 6;
                SmoothRoundedRect.draw(graphics, pillX, row.y + 4, valueWidth, row.height - 8, RADIUS,
                        mix(CONTROL, CONTROL_HOVER, hoverAnim));
                SmoothText.draw(graphics, value, pillX + 9, textY, LABEL, accent);
            }
            case SLIDER -> {
                SmoothText.draw(graphics, row.label, row.x + 12, textY, LABEL, TEXT);
                int trackWidth = sliderTrackWidth(row);
                int trackX = sliderTrackX(row);
                int trackY = row.y + row.height / 2 - 2;
                int value = Math.max(row.min, Math.min(row.max, row.current.getAsInt()));
                float progress = (value - row.min) / (float) (row.max - row.min);
                float shown = animateTo("slider:" + key, progress);
                int filled = Math.round(trackWidth * shown);
                graphics.fill(trackX, trackY + 1, trackX + trackWidth, trackY + 3, OFF);
                graphics.fill(trackX, trackY + 1, trackX + filled, trackY + 3, accent);
                int knobX = Math.max(trackX, Math.min(trackX + trackWidth - 4, trackX + filled - 2));
                SmoothRoundedRect.draw(graphics, knobX, trackY - 3, 4, 10, 1, KNOB);
                String valueText = value + row.suffix;
                SmoothText.draw(graphics, valueText, row.x + row.w - 12 - SmoothText.width(valueText, LABEL),
                        textY, LABEL, MUTED);
            }
            case FIELD -> SmoothText.draw(graphics, row.label, row.x + 12, textY, LABEL, TEXT);
            case KEYBIND -> {
                boolean capturing = capturingCommandKey == row.index;
                int keyCode = FeatureSettings.commandKeybinds().get(row.index).keyCode();
                int keyX = row.x + 6;
                int keyY = row.y + (row.height - 18) / 2;
                boolean keyHover = inside(mouseX, mouseY, keyX, keyY, 68, 18);
                SmoothRoundedRect.draw(graphics, keyX, keyY, 68, 18, RADIUS,
                        capturing ? withAlpha(accent, 0.25f) : keyHover ? CONTROL_HOVER : CONTROL);
                String keyLabel = capturing ? "Press a key" : keyName(keyCode);
                SmoothText.drawCentered(graphics, SmoothText.fit(keyLabel, SMALL, 62), keyX + 34,
                        SmoothText.centerY(keyY, 18, SMALL), SMALL,
                        capturing || keyCode >= 0 ? accent : MUTED, false);
                int removeWidth = removeButtonWidth();
                int removeX = row.x + row.w - removeWidth - 6;
                boolean removeHover = inside(mouseX, mouseY, removeX, keyY, removeWidth, 18);
                SmoothRoundedRect.draw(graphics, removeX, keyY, removeWidth, 18, RADIUS,
                        removeHover ? CONTROL_HOVER : CONTROL);
                SmoothText.drawCentered(graphics, "Remove", removeX + removeWidth / 2,
                        SmoothText.centerY(keyY, 18, SMALL), SMALL, removeHover ? TEXT : MUTED, false);
            }
            default -> {
            }
        }
    }

    private int sliderTrackWidth(Row row) {
        return Math.max(70, Math.min(150, row.w / 3));
    }

    private int sliderTrackX(Row row) {
        return row.x + row.w - sliderTrackWidth(row) - 50;
    }

    private int tabY(int index) {
        return top + HEADER_H + 28 + index * TAB_STEP;
    }

    private void drawSwitch(GuiGraphicsExtractor graphics, int x, int y, float on, int accent) {
        SmoothRoundedRect.draw(graphics, x, y, 20, 10, RADIUS, mix(OFF, accent, on));
        int knobX = x + 2 + Math.round(10 * on);
        SmoothRoundedRect.draw(graphics, knobX, y + 2, 6, 6, 1, mix(MUTED, BODY, on));
    }

    private int settingsButtonWidth() {
        return SmoothText.width("Settings", SMALL) + 14;
    }

    private int removeButtonWidth() {
        return SmoothText.width("Remove", SMALL) + 14;
    }

    private int backWidth() {
        return SmoothText.width("Back", LABEL) + 20;
    }

    private int closeWidth() {
        return SmoothText.width("Close", SMALL) + 16;
    }

    private float animate(String key, boolean target) {
        return animateTo(key, target ? 1f : 0f);
    }

    private float animateTo(String key, float target) {
        float current = animations.getOrDefault(key, target);
        current += (target - current) * 0.3f;
        if (Math.abs(target - current) < 0.01f) current = target;
        animations.put(key, current);
        return current;
    }

    private static int mix(int from, int to, float amount) {
        amount = Math.max(0f, Math.min(1f, amount));
        int a = Math.round(((from >>> 24) & 255) + (((to >>> 24) & 255) - ((from >>> 24) & 255)) * amount);
        int r = Math.round(((from >> 16) & 255) + (((to >> 16) & 255) - ((from >> 16) & 255)) * amount);
        int g = Math.round(((from >> 8) & 255) + (((to >> 8) & 255) - ((from >> 8) & 255)) * amount);
        int b = Math.round((from & 255) + ((to & 255) - (from & 255)) * amount);
        return a << 24 | r << 16 | g << 8 | b;
    }

    private static int withAlpha(int color, float alpha) {
        return Math.round(((color >>> 24) & 255) * Math.max(0f, Math.min(1f, alpha))) << 24 | (color & 0xFFFFFF);
    }

    private static String modVersion() {
        return net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("livaddons")
                .map(container -> container.getMetadata().getVersion().getFriendlyString()).orElse("");
    }

    // ---------------------------------------------------------------- input

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean consumed) {
        if (openEase() < 1f) return true;
        double mouseX = event.x();
        double mouseY = event.y();
        int button = event.button();
        refreshRows();
        capturingCommandKey = -1;

        if (fieldUnderMouse(mouseX, mouseY)) return super.mouseClicked(event, consumed);
        setFocused(null);

        if (inside(mouseX, mouseY, left + panelWidth - closeWidth() - 10, top + 9, closeWidth(), 18)) {
            onClose();
            return true;
        }

        for (int i = 0; i < CATEGORIES.length; i++) {
            if (inside(mouseX, mouseY, left + 8, tabY(i), sidebarWidth - 16, TAB_H)) {
                category = CATEGORIES[i];
                lastCategory = category;
                selectedModule = null;
                scroll = scrollTarget = 0;
                searchField.setValue("");
                return true;
            }
        }

        if (selectedModule != null) {
            if (inside(mouseX, mouseY, contentX, top + HEADER_H + 10, backWidth(), 20)) {
                closeSettings();
                return true;
            }
        }

        if (mouseY >= viewTop && mouseY < viewBottom) {
            for (Row row : rows) {
                if (inside(mouseX, mouseY, row.x, row.y, row.w, row.height)) {
                    clickRow(row, mouseX, button);
                    return true;
                }
            }
        }
        return inside(mouseX, mouseY, left, top, panelWidth, panelHeight) || super.mouseClicked(event, consumed);
    }

    private void clickRow(Row row, double mouseX, int button) {
        switch (row.kind) {
            case MODULE -> {
                if (button == 1 && row.hasSettings) {
                    openSettings(row);
                } else if (button == 0) {
                    boolean arrow = row.hasSettings && mouseX >= row.x + row.w - settingsButtonWidth() - 6;
                    if (row.action != null && !arrow) row.action.run();
                    else if (row.hasSettings) openSettings(row);
                    else if (row.label.equals("GUI Positions"))
                        Minecraft.getInstance().gui.setScreen(new GuiPositionsScreen());
                }
            }
            case TOGGLE, CYCLE, BUTTON -> {
                if (button == 0 && row.action != null) row.action.run();
            }
            case SLIDER -> {
                if (button == 0) {
                    draggedRow = row;
                    updateSlider(row, mouseX);
                }
            }
            case KEYBIND -> {
                if (button != 0) return;
                if (mouseX >= row.x + 6 && mouseX <= row.x + 74) {
                    capturingCommandKey = row.index;
                } else if (mouseX >= row.x + row.w - removeButtonWidth() - 6) {
                    FeatureSettings.removeCommandKeybind(row.index);
                    rebuildCommandFields();
                }
            }
            default -> {
            }
        }
    }

    private void openSettings(Row row) {
        if (!row.category.isEmpty()) {
            category = row.category;
            lastCategory = category;
        }
        selectedModule = row.label;
        scroll = scrollTarget = 0;
        capturingCommandKey = -1;
    }

    private void closeSettings() {
        setFocused(null);
        selectedModule = null;
        scroll = scrollTarget = 0;
        capturingCommandKey = -1;
    }

    private boolean fieldUnderMouse(double mouseX, double mouseY) {
        List<SmoothField> boxes = new ArrayList<>(commandFields);
        boxes.add(nickField);
        boxes.add(startColorField);
        boxes.add(endColorField);
        boxes.add(melodyMessageField);
        boxes.add(searchField);
        for (SmoothField box : boxes) {
            if (box.visible && inside(mouseX, mouseY, box.getX(), box.getY(), box.getWidth(), box.getHeight()))
                return true;
        }
        return false;
    }

    private void updateSlider(Row row, double mouseX) {
        int trackX = sliderTrackX(row);
        int trackWidth = sliderTrackWidth(row);
        double progress = Math.max(0, Math.min(1, (mouseX - trackX) / trackWidth));
        row.setter.accept(row.min + (int) Math.round(progress * (row.max - row.min)));
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (draggedRow != null) {
            updateSlider(draggedRow, event.x());
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        draggedRow = null;
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (inside(mouseX, mouseY, contentX, viewTop, contentWidth + 12, viewBottom - viewTop)) {
            scrollTarget -= (float) (scrollY * 28);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (capturingCommandKey >= 0 && capturingCommandKey < FeatureSettings.commandKeybinds().size()) {
            int key = event.key();
            FeatureSettings.CommandKeybind binding = FeatureSettings.commandKeybinds().get(capturingCommandKey);
            FeatureSettings.setCommandKeybind(capturingCommandKey,
                    key == GLFW.GLFW_KEY_ESCAPE ? -1 : key, binding.command());
            capturingCommandKey = -1;
            return true;
        }
        if (event.key() == GLFW.GLFW_KEY_ESCAPE && selectedModule != null) {
            closeSettings();
            return true;
        }
        return super.keyPressed(event);
    }

    private static boolean inside(double mouseX, double mouseY, int x, int y, int w, int h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    // ---------------------------------------------------------------- text field

    /** EditBox drawn with the Inter font and a rounded background. */
    private final class SmoothField extends EditBox {
        private static final int PAD = 7;
        private final String placeholder;
        private boolean search;
        private int selection;
        private int textScroll;

        SmoothField(String placeholder) {
            super(LivAddonsScreen.this.font, 0, 0, 120, 18, Component.literal(placeholder));
            this.placeholder = placeholder;
        }

        @Override
        public void setHighlightPos(int position) {
            super.setHighlightPos(position);
            selection = Math.max(0, Math.min(position, getValue().length()));
        }

        private int clickedPosition(double mouseX) {
            String value = getValue();
            double target = mouseX - textX() + textScroll;
            for (int i = 0; i < value.length(); ) {
                int next = value.offsetByCodePoints(i, 1);
                if (target < (SmoothText.width(value.substring(0, i), LABEL)
                        + SmoothText.width(value.substring(0, next), LABEL)) / 2.0) return i;
                i = next;
            }
            return value.length();
        }

        private int textX() {
            return getX() + PAD;
        }

        @Override
        public void onClick(MouseButtonEvent event, boolean doubleClick) {
            if (doubleClick) {
                moveCursorToStart(false);
                moveCursorToEnd(true);
            } else {
                moveCursorTo(clickedPosition(event.x()), (event.modifiers() & GLFW.GLFW_MOD_SHIFT) != 0);
            }
        }

        @Override
        protected void onDrag(MouseButtonEvent event, double dx, double dy) {
            moveCursorTo(clickedPosition(event.x()), true);
        }

        @Override
        public void extractWidgetRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
            if (!isVisible()) return;
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            int accent = ACCENT;
            boolean hover = inside(mouseX, mouseY, x, y, w, h);
            int border = isFocused() ? 0xFF8A8A8A : hover ? 0xFF3A3A3A : 0xFF2A2A2A;
            SmoothRoundedRect.outlined(g, x, y, w, h, RADIUS, border, FIELD);

            String value = getValue();
            int tx = textX();
            int available = x + w - PAD - tx;
            int cursor = SmoothText.width(value.substring(0, Math.min(getCursorPosition(), value.length())), LABEL);
            int selected = SmoothText.width(value.substring(0, Math.min(selection, value.length())), LABEL);
            textScroll = Math.max(0, Math.min(textScroll, SmoothText.width(value, LABEL) - available + 2));
            if (cursor - textScroll > available - 2) textScroll = cursor - available + 2;
            if (cursor < textScroll) textScroll = cursor;

            int textY = SmoothText.centerY(y, h, LABEL);
            g.enableScissor(tx - 1, y + 1, x + w - PAD + 1, y + h - 1);
            if (isFocused() && cursor != selected) {
                g.fill(tx + Math.min(cursor, selected) - textScroll, textY - 2,
                        tx + Math.max(cursor, selected) - textScroll, textY + 9, withAlpha(accent, 0.35f));
            }
            if (value.isEmpty() && !isFocused()) SmoothText.draw(g, placeholder, tx, textY, LABEL, DIM);
            else SmoothText.draw(g, value, tx - textScroll, textY, LABEL, TEXT);
            if (isFocused() && (System.currentTimeMillis() / 500) % 2 == 0) {
                g.fill(tx + cursor - textScroll, textY - 2, tx + cursor - textScroll + 1, textY + 9, TEXT);
            }
            g.disableScissor();
        }

    }

    // ---------------------------------------------------------------- actions & helpers

    private void save() {
        Minecraft client = Minecraft.getInstance();
        if (client.player == null || syncing) return;

        String nick = nickField.getValue();
        nick = nick.substring(0, Math.min(20, nick.length()));
        PlayerCosmeticData data = new PlayerCosmeticData(
                client.player.getUUID().toString(), client.player.getName().getString(), nick,
                startColorField.getValue(), endColorField.getValue(), bold, italic,
                visualHeight, activeCosmetics
        );

        status = "Syncing...";
        statusColor = MUTED;
        syncing = true;
        ApiClient.syncProfile(data).thenAccept(result -> client.execute(() -> {
            syncing = false;
            status = result.message();
            if (result.success()) {
                PlayerDataManager.getInstance().updateCache(data);
                statusColor = TEXT;
            } else {
                statusColor = MUTED;
            }
        })).exceptionally(error -> {
            client.execute(() -> {
                syncing = false;
                status = "Sync exception: " + error.getMessage();
                statusColor = MUTED;
            });
            return null;
        });
    }

    private int selectedGuiColor() {
        return switch (colorTarget) {
            case 1 -> FeatureSettings.guiHeader();
            case 2 -> FeatureSettings.guiBody();
            default -> FeatureSettings.guiAccent();
        };
    }

    private void setSelectedColorChannel(int channel, int value) {
        int color = selectedGuiColor();
        int red = (color >> 16) & 255;
        int green = (color >> 8) & 255;
        int blue = color & 255;
        if (channel == 0) red = value;
        else if (channel == 1) green = value;
        else blue = value;

        String changed = String.format("#%02X%02X%02X", red, green, blue);
        String accent = FeatureSettings.colorHex(FeatureSettings.guiAccent());
        String header = FeatureSettings.colorHex(FeatureSettings.guiHeader());
        String body = FeatureSettings.colorHex(FeatureSettings.guiBody());
        switch (colorTarget) {
            case 1 -> FeatureSettings.setGuiColors(accent, changed, body);
            case 2 -> FeatureSettings.setGuiColors(accent, header, changed);
            default -> FeatureSettings.setGuiColors(changed, header, body);
        }
    }

    private void setHighlightColorChannel(int channel, int value) {
        int color = FeatureSettings.highlightsColor();
        int red = (color >> 16) & 255;
        int green = (color >> 8) & 255;
        int blue = color & 255;
        if (channel == 0) red = value;
        else if (channel == 1) green = value;
        else blue = value;
        FeatureSettings.setHighlightsColor((red << 16) | (green << 8) | blue);
    }

    private String copyChatModeName() {
        return switch (FeatureSettings.copyChatMode()) {
            case 1 -> "Shift + Left Click";
            case 2 -> "Right Click";
            default -> "Left Click";
        };
    }

    private String highlightStyleName() {
        return switch (FeatureSettings.highlightsStyle()) {
            case 0 -> "Filled";
            case 2 -> "Filled Outline";
            default -> "Outline";
        };
    }

    private String roomClearModeName() {
        return switch (FeatureSettings.roomClearMode()) {
            case 1 -> "Green";
            case 2 -> "White";
            default -> "Both";
        };
    }

    private String[] partySettingKeys() {
        return new String[]{"emotes", "help", "coords", "cf", "8ball", "dice", "fps", "time",
                "holding", "warp", "allinvite", "pt", "promote", "demote", "kick", "kickoffline", "boop"};
    }

    private String[] partySettingLabels() {
        return new String[]{"Enable Emotes", "Help", "Coords", "Coinflip", "8ball", "Dice", "FPS",
                "Time", "Holding", "Warp", "Allinvite", "Transfer", "Promote", "Demote", "Kick",
                "Kick Offline", "Boop"};
    }

    private String keyName(int keyCode) {
        if (keyCode < 0) return "None";
        String name = GLFW.glfwGetKeyName(keyCode, 0);
        if (name != null && !name.isBlank()) return name.toUpperCase(Locale.ROOT);
        return switch (keyCode) {
            case GLFW.GLFW_KEY_SPACE -> "SPACE";
            case GLFW.GLFW_KEY_LEFT_SHIFT -> "L-SHIFT";
            case GLFW.GLFW_KEY_RIGHT_SHIFT -> "R-SHIFT";
            case GLFW.GLFW_KEY_LEFT_CONTROL -> "L-CTRL";
            case GLFW.GLFW_KEY_RIGHT_CONTROL -> "R-CTRL";
            case GLFW.GLFW_KEY_LEFT_ALT -> "L-ALT";
            case GLFW.GLFW_KEY_RIGHT_ALT -> "R-ALT";
            default -> keyCode >= GLFW.GLFW_KEY_F1 && keyCode <= GLFW.GLFW_KEY_F25
                    ? "F" + (keyCode - GLFW.GLFW_KEY_F1 + 1) : "Key " + keyCode;
        };
    }
}
