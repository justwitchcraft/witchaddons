package net.livaddons.gui;

import net.livaddons.data.PlayerCosmeticData;
import net.livaddons.data.PlayerDataManager;
import net.livaddons.feature.FeatureSettings;
import net.livaddons.net.ApiClient;
import net.livaddons.util.TextGradientUtil;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/**
 * Single-panel settings menu: header, category sidebar on the left, searchable module list on the
 * right. Left click toggles a module, right click (or the arrow) opens its settings in the same panel.
 */
public class LivAddonsScreen extends Screen {
    private static final int TEXT = 0xFFDADADA;
    private static final int MUTED = 0xFF92929C;
    private static final int DIM = 0xFF686A75;
    private static final int LINE = 0xFF292A33;
    private static final int ROW = 0xFF17181F;
    private static final int ROW_HOVER = 0xFF1D1E27;
    private static final int BUTTON = 0xFF22232B;
    private static final int BUTTON_HOVER = 0xFF2A2C36;
    private static final int OFF = 0xFF3A3B46;
    private static final int HEADER_H = 28;
    private static final int ROW_H = 24;
    private static final int MODULE_H = 30;
    private static final int ROW_GAP = 4;
    private static final int TAB_H = 20;
    private static final int TAB_STEP = 22;
    private static final String[] CATEGORIES = {"General", "Dungeons", "Floor 7", "Render", "Misc"};

    private static String lastCategory = "General";
    private static String lastQuery = "";

    private String category = lastCategory;
    private String selectedModule;
    private String query = lastQuery;
    private int scroll;
    private int contentHeight;
    private int left, top, panelWidth, panelHeight, sidebarWidth, contentX, contentWidth, viewTop, viewBottom;

    private final List<Row> rows = new ArrayList<>();
    private final List<String> activeCosmetics = new ArrayList<>();
    private final List<EditBox> commandFields = new ArrayList<>();
    private EditBox nickField;
    private EditBox startColorField;
    private EditBox endColorField;
    private EditBox melodyMessageField;
    private EditBox searchField;
    private Row draggedRow;
    private int capturingCommandKey = -1;
    private boolean cosmeticsEnabled;
    private int colorTarget;
    private boolean bold;
    private boolean italic;
    private float visualHeight = 1.0f;
    private Component status = Component.empty();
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

        startColorField = field("Gradient start", 7);
        startColorField.setValue(data != null && data.colorStart != null ? data.colorStart : "#FF5555");

        endColorField = field("Gradient end", 7);
        endColorField.setValue(data != null && data.colorEnd != null ? data.colorEnd : "#55FFFF");

        melodyMessageField = field("Alert message", 100);
        melodyMessageField.setValue(FeatureSettings.melodyAlertMessage());
        melodyMessageField.setResponder(FeatureSettings::setMelodyAlertMessage);

        searchField = new EditBox(font, contentX, top + HEADER_H + 8, contentWidth, 16,
                Component.literal("Search modules"));
        searchField.setMaxLength(32);
        searchField.setHint(Component.literal("Search modules..."));
        searchField.setValue(query);
        searchField.setResponder(value -> {
            query = value;
            lastQuery = value;
            scroll = 0;
        });
        addRenderableWidget(searchField);

        rebuildCommandFields();
    }

    private EditBox field(String name, int maxLength) {
        EditBox box = new EditBox(font, 0, 0, 120, 16, Component.literal(name));
        box.setMaxLength(maxLength);
        box.visible = false;
        addRenderableWidget(box);
        return box;
    }

    private void layout() {
        panelWidth = Math.min(600, width - 24);
        panelHeight = Math.min(360, height - 24);
        left = (width - panelWidth) / 2;
        top = (height - panelHeight) / 2;
        sidebarWidth = Math.max(96, Math.min(130, panelWidth / 4));
        contentX = left + sidebarWidth + 10;
        contentWidth = panelWidth - sidebarWidth - 20;
        viewTop = top + HEADER_H + 34;
        viewBottom = top + panelHeight - 10;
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
        for (EditBox box : commandFields) removeWidget(box);
        commandFields.clear();
        for (int i = 0; i < FeatureSettings.commandKeybinds().size(); i++) {
            final int index = i;
            EditBox box = new EditBox(font, 0, 0, 120, 16, Component.literal("Command"));
            box.setMaxLength(256);
            box.setHint(Component.literal("/command"));
            box.setValue(FeatureSettings.commandKeybinds().get(i).command());
            box.setResponder(value -> FeatureSettings.setCommandKeybind(index,
                    FeatureSettings.commandKeybinds().get(index).keyCode(), value));
            box.visible = false;
            commandFields.add(box);
            addRenderableWidget(box);
        }
    }

    // ---------------------------------------------------------------- rows

    private enum Kind { MODULE, TOGGLE, CYCLE, SLIDER, FIELD, BUTTON, KEYBIND, INFO }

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
        EditBox field;
        int index = -1;
        Supplier<Component> info;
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

    private Row fieldRow(String label, EditBox field) {
        Row row = new Row(Kind.FIELD, label);
        row.field = field;
        return row;
    }

    private Row button(String label, Runnable action) {
        Row row = new Row(Kind.BUTTON, label);
        row.action = action;
        return row;
    }

    private Row info(Supplier<Component> info) {
        Row row = new Row(Kind.INFO, "");
        row.info = info;
        row.height = 16;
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
        list.add(module("Misc", "Click GUI", "Colors of this menu", null, null));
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
                list.add(info(() -> Component.literal("Click a key, then press one. Esc clears it.")
                        .withStyle(ChatFormatting.GRAY)));
                for (int i = 0; i < commandFields.size(); i++) list.add(keybind(i));
                list.add(button("+ Add keybind", () -> {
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
                list.add(info(() -> TextGradientUtil.buildGradientText(
                        nickField.getValue().isEmpty() ? "Preview" : nickField.getValue(),
                        startColorField.getValue(), endColorField.getValue(), bold, italic)));
                list.add(button("Save & sync", this::save));
                if (!status.getString().isEmpty()) list.add(info(() -> status));
            }
            case "Click GUI" -> {
                list.add(cycle("Color", () -> switch (colorTarget) {
                    case 1 -> "Header";
                    case 2 -> "Background";
                    default -> "Accent";
                }, () -> colorTarget = (colorTarget + 1) % 3));
                addColorSliders(list, this::selectedGuiColor, this::setSelectedColorChannel);
                list.add(button("Reset colors",
                        () -> FeatureSettings.setGuiColors("#9B5CFF", "#1A1B22", "#101116")));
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

    /** Rebuilds the visible rows for the current view and lays them out (also positions text fields). */
    private void refreshRows() {
        rows.clear();
        String filter = query.trim().toLowerCase(Locale.ROOT);
        if (selectedModule != null) {
            rows.addAll(settingsRows(selectedModule));
        } else if (!filter.isEmpty()) {
            for (Row row : allModules()) {
                if (row.label.toLowerCase(Locale.ROOT).contains(filter)) {
                    row.note = row.category + " - " + row.note;
                    rows.add(row);
                }
            }
        } else {
            for (Row row : allModules()) if (row.category.equals(category)) rows.add(row);
        }

        contentHeight = 0;
        for (Row row : rows) contentHeight += row.height + ROW_GAP;
        contentHeight = Math.max(0, contentHeight - ROW_GAP);
        int viewHeight = viewBottom - viewTop;
        scroll = Math.max(0, Math.min(scroll, Math.max(0, contentHeight - viewHeight)));

        nickField.visible = false;
        startColorField.visible = false;
        endColorField.visible = false;
        melodyMessageField.visible = false;
        for (EditBox box : commandFields) box.visible = false;
        searchField.visible = selectedModule == null;
        searchField.setX(contentX);
        searchField.setY(top + HEADER_H + 8);
        searchField.setWidth(contentWidth);

        int y = viewTop - scroll;
        for (Row row : rows) {
            row.x = contentX;
            row.y = y;
            row.w = contentWidth;
            y += row.height + ROW_GAP;
            if (row.field == null) continue;
            boolean inView = row.y >= viewTop && row.y + row.height <= viewBottom;
            int fieldY = row.y + (row.height - 16) / 2;
            if (row.kind == Kind.FIELD) {
                int fieldWidth = Math.min(180, row.w - 120);
                row.field.setX(row.x + row.w - fieldWidth - 4);
                row.field.setWidth(fieldWidth);
            } else {
                row.field.setX(row.x + 76);
                row.field.setWidth(row.w - 76 - 30);
            }
            row.field.setY(fieldY);
            row.field.visible = inView;
        }
    }

    // ---------------------------------------------------------------- rendering

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
        refreshRows();
        int accent = 0xFF000000 | FeatureSettings.guiAccent();
        int header = 0xFF000000 | FeatureSettings.guiHeader();
        int body = 0xFF000000 | FeatureSettings.guiBody();

        graphics.fill(0, 0, width, height, 0x80000000);
        graphics.fill(left + 3, top + 3, left + panelWidth + 3, top + panelHeight + 3, 0x60000000);
        roundRect(graphics, left, top, panelWidth, panelHeight, body);

        // header
        roundRect(graphics, left, top, panelWidth, HEADER_H, header);
        graphics.fill(left, top + HEADER_H - 2, left + panelWidth, top + HEADER_H, header);
        graphics.fill(left, top + HEADER_H, left + panelWidth, top + HEADER_H + 1, LINE);
        graphics.fill(left + 10, top + 9, left + 12, top + 19, accent);
        graphics.text(font, Component.literal("LivAddons").withStyle(ChatFormatting.BOLD),
                left + 17, top + 10, TEXT);
        boolean closeHover = inside(mouseX, mouseY, left + panelWidth - 24, top + 5, 18, 18);
        if (closeHover) roundRect(graphics, left + panelWidth - 24, top + 5, 18, 18, ROW_HOVER);
        graphics.centeredText(font, Component.literal("×"), left + panelWidth - 15, top + 10,
                closeHover ? TEXT : MUTED);

        // sidebar
        graphics.fill(left + sidebarWidth, top + HEADER_H + 1, left + sidebarWidth + 1,
                top + panelHeight - 1, LINE);
        text(graphics, "Categories", left + 12, top + HEADER_H + 11, DIM);
        List<Row> modules = allModules();
        for (int i = 0; i < CATEGORIES.length; i++) {
            String name = CATEGORIES[i];
            int tx = left + 6;
            int ty = tabY(i);
            int tw = sidebarWidth - 12;
            boolean selected = name.equals(category) && selectedModule == null && query.isBlank()
                    || selectedModule != null && name.equals(category);
            boolean hover = inside(mouseX, mouseY, tx, ty, tw, TAB_H);
            if (selected || hover) roundRect(graphics, tx, ty, tw, TAB_H, ROW_HOVER);
            if (selected) graphics.fill(tx, ty + 4, tx + 2, ty + TAB_H - 4, accent);
            text(graphics, name, tx + 9, ty + 6, selected || hover ? TEXT : MUTED);
            int count = (int) modules.stream().filter(row -> row.category.equals(name)).count();
            String countText = Integer.toString(count);
            text(graphics, countText, tx + tw - 6 - font.width(countText), ty + 6, DIM);
        }

        // content top bar
        int barY = top + HEADER_H + 8;
        if (selectedModule != null) {
            String back = "< " + category;
            int backWidth = font.width(back) + 14;
            boolean backHover = inside(mouseX, mouseY, contentX, barY, backWidth, 18);
            roundRect(graphics, contentX, barY, backWidth, 18, backHover ? BUTTON_HOVER : BUTTON);
            text(graphics, back, contentX + 7, barY + 5, backHover ? TEXT : MUTED);
            graphics.text(font, Component.literal(selectedModule).withStyle(ChatFormatting.BOLD),
                    contentX + backWidth + 10, barY + 5, TEXT);
        }

        // rows
        graphics.enableScissor(contentX - 1, viewTop, contentX + contentWidth + 1, viewBottom);
        for (Row row : rows) {
            if (row.y + row.height <= viewTop || row.y >= viewBottom) continue;
            renderRow(graphics, row, mouseX, mouseY, accent);
        }
        graphics.disableScissor();

        if (rows.isEmpty()) {
            graphics.centeredText(font, Component.literal(query.isBlank() ? "No modules" : "No matching modules"),
                    contentX + contentWidth / 2, viewTop + 30, DIM);
        }

        int viewHeight = viewBottom - viewTop;
        if (contentHeight > viewHeight) {
            int barHeight = Math.max(20, viewHeight * viewHeight / contentHeight);
            int barTop = viewTop + (viewHeight - barHeight) * scroll / (contentHeight - viewHeight);
            int barX = left + panelWidth - 6;
            graphics.fill(barX, barTop, barX + 2, barTop + barHeight, OFF);
        }

        super.extractRenderState(graphics, mouseX, mouseY, delta);
    }

    private void renderRow(GuiGraphicsExtractor graphics, Row row, int mouseX, int mouseY, int accent) {
        boolean hover = mouseY >= viewTop && mouseY < viewBottom
                && inside(mouseX, mouseY, row.x, row.y, row.w, row.height);
        int textY = row.y + (row.height - 8) / 2;

        if (row.kind == Kind.INFO) {
            graphics.centeredText(font, row.info.get(), row.x + row.w / 2, textY, TEXT);
            return;
        }
        if (row.kind == Kind.BUTTON) {
            roundRect(graphics, row.x, row.y, row.w, row.height, hover ? BUTTON_HOVER : BUTTON);
            String label = syncing && row.label.equals("Save & sync") ? "Syncing..." : row.label;
            graphics.centeredText(font, Component.literal(label), row.x + row.w / 2, textY,
                    hover ? TEXT : MUTED);
            return;
        }

        roundRect(graphics, row.x, row.y, row.w, row.height, hover ? ROW_HOVER : ROW);
        switch (row.kind) {
            case MODULE -> {
                boolean on = row.on != null && row.on.getAsBoolean();
                graphics.fill(row.x, row.y + 3, row.x + 2, row.y + row.height - 3,
                        row.on == null ? LINE : on ? accent : OFF);
                int rightSpace = (row.hasSettings ? 18 : 0) + (row.on != null ? 30 : 0) + 10;
                text(graphics, fit(row.label, row.w - rightSpace - 12), row.x + 10, row.y + 6,
                        row.on == null || on ? TEXT : MUTED);
                text(graphics, fit(row.note, row.w - rightSpace - 12), row.x + 10, row.y + 17, DIM);
                int switchX = row.x + row.w - (row.hasSettings ? 44 : 28);
                if (row.on != null) drawSwitch(graphics, switchX, row.y + (row.height - 10) / 2, on, accent);
                if (row.hasSettings) {
                    boolean arrowHover = hover && mouseX >= row.x + row.w - 20;
                    text(graphics, ">", row.x + row.w - 13, textY, arrowHover ? TEXT : DIM);
                }
            }
            case TOGGLE -> {
                boolean on = row.on.getAsBoolean();
                text(graphics, row.label, row.x + 10, textY, on ? TEXT : MUTED);
                drawSwitch(graphics, row.x + row.w - 28, row.y + (row.height - 10) / 2, on, accent);
            }
            case CYCLE -> {
                text(graphics, row.label, row.x + 10, textY, TEXT);
                String value = row.value.get() + "  >";
                text(graphics, value, row.x + row.w - 10 - font.width(value), textY, accent);
            }
            case SLIDER -> {
                text(graphics, row.label, row.x + 10, textY, TEXT);
                int trackWidth = sliderTrackWidth(row);
                int trackX = sliderTrackX(row);
                int trackY = row.y + row.height / 2 - 1;
                int value = Math.max(row.min, Math.min(row.max, row.current.getAsInt()));
                int filled = Math.round(trackWidth * (value - row.min) / (float) (row.max - row.min));
                graphics.fill(trackX, trackY, trackX + trackWidth, trackY + 3, OFF);
                graphics.fill(trackX, trackY, trackX + filled, trackY + 3, accent);
                int knob = trackX + Math.max(0, Math.min(trackWidth - 6, filled - 3));
                roundRect(graphics, knob, trackY - 3, 6, 9, 0xFFF2F2F4);
                text(graphics, value + row.suffix, trackX + trackWidth + 8, textY, TEXT);
            }
            case FIELD -> text(graphics, row.label, row.x + 10, textY, TEXT);
            case KEYBIND -> {
                boolean capturing = capturingCommandKey == row.index;
                int keyCode = FeatureSettings.commandKeybinds().get(row.index).keyCode();
                boolean keyHover = inside(mouseX, mouseY, row.x + 6, row.y + 3, 64, row.height - 6);
                roundRect(graphics, row.x + 6, row.y + 3, 64, row.height - 6, keyHover ? BUTTON_HOVER : BUTTON);
                graphics.centeredText(font, Component.literal(capturing ? "..." : keyName(keyCode)),
                        row.x + 38, textY, capturing || keyCode >= 0 ? accent : MUTED);
                int removeX = row.x + row.w - 24;
                boolean removeHover = inside(mouseX, mouseY, removeX, row.y + 3, 18, row.height - 6);
                roundRect(graphics, removeX, row.y + 3, 18, row.height - 6,
                        removeHover ? 0xFF5A2932 : 0xFF302027);
                graphics.centeredText(font, Component.literal("×"), removeX + 9, textY,
                        removeHover ? TEXT : 0xFFE29AA8);
            }
            default -> {
            }
        }
    }

    private int sliderTrackWidth(Row row) {
        return Math.max(60, Math.min(130, row.w / 3));
    }

    private int sliderTrackX(Row row) {
        return row.x + row.w - sliderTrackWidth(row) - 46;
    }

    private int tabY(int index) {
        return top + HEADER_H + 26 + index * TAB_STEP;
    }

    private void drawSwitch(GuiGraphicsExtractor graphics, int x, int y, boolean on, int accent) {
        roundRect(graphics, x, y, 18, 10, on ? accent : OFF);
        int knobX = on ? x + 10 : x + 2;
        graphics.fill(knobX, y + 2, knobX + 6, y + 8, 0xFFF2F2F4);
    }

    private static void roundRect(GuiGraphicsExtractor graphics, int x, int y, int w, int h, int color) {
        graphics.fill(x + 1, y, x + w - 1, y + h, color);
        graphics.fill(x, y + 1, x + 1, y + h - 1, color);
        graphics.fill(x + w - 1, y + 1, x + w, y + h - 1, color);
    }

    private void text(GuiGraphicsExtractor graphics, String value, int x, int y, int color) {
        graphics.text(font, Component.literal(value), x, y, color);
    }

    private String fit(String value, int maxWidth) {
        if (font.width(value) <= maxWidth) return value;
        String cut = value;
        while (!cut.isEmpty() && font.width(cut + "...") > maxWidth) cut = cut.substring(0, cut.length() - 1);
        return cut + "...";
    }

    // ---------------------------------------------------------------- input

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean consumed) {
        double mouseX = event.x();
        double mouseY = event.y();
        int button = event.button();
        refreshRows();
        capturingCommandKey = -1;

        if (fieldUnderMouse(mouseX, mouseY)) return super.mouseClicked(event, consumed);
        setFocused(null);

        if (inside(mouseX, mouseY, left + panelWidth - 24, top + 5, 18, 18)) {
            onClose();
            return true;
        }

        for (int i = 0; i < CATEGORIES.length; i++) {
            if (inside(mouseX, mouseY, left + 6, tabY(i), sidebarWidth - 12, TAB_H)) {
                category = CATEGORIES[i];
                lastCategory = category;
                selectedModule = null;
                scroll = 0;
                searchField.setValue("");
                return true;
            }
        }

        if (selectedModule != null) {
            int backWidth = font.width("< " + category) + 14;
            if (inside(mouseX, mouseY, contentX, top + HEADER_H + 8, backWidth, 18)) {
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
                    boolean arrow = row.hasSettings && mouseX >= row.x + row.w - 20;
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
                if (mouseX >= row.x + 6 && mouseX <= row.x + 70) {
                    capturingCommandKey = row.index;
                } else if (mouseX >= row.x + row.w - 24) {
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
        scroll = 0;
        capturingCommandKey = -1;
    }

    private void closeSettings() {
        setFocused(null);
        selectedModule = null;
        scroll = 0;
        capturingCommandKey = -1;
    }

    private boolean fieldUnderMouse(double mouseX, double mouseY) {
        List<EditBox> boxes = new ArrayList<>(commandFields);
        boxes.add(nickField);
        boxes.add(startColorField);
        boxes.add(endColorField);
        boxes.add(melodyMessageField);
        boxes.add(searchField);
        for (EditBox box : boxes) {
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
        if (inside(mouseX, mouseY, contentX, viewTop, contentWidth + 10, viewBottom - viewTop)) {
            scroll -= (int) Math.round(scrollY * 20);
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

        status = Component.literal("Syncing...").withStyle(ChatFormatting.YELLOW);
        syncing = true;
        ApiClient.syncProfile(data).thenAccept(result -> client.execute(() -> {
            syncing = false;
            if (result.success()) {
                PlayerDataManager.getInstance().updateCache(data);
                status = Component.literal(result.message()).withStyle(ChatFormatting.GREEN);
            } else {
                status = Component.literal(result.message()).withStyle(ChatFormatting.RED);
            }
        })).exceptionally(error -> {
            client.execute(() -> {
                syncing = false;
                status = Component.literal("Sync exception: " + error.getMessage())
                        .withStyle(ChatFormatting.RED);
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
