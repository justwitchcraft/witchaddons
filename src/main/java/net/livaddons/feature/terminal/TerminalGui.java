package net.livaddons.feature.terminal;

import com.google.gson.JsonObject;
import net.livaddons.feature.FeatureSettings;
import net.livaddons.feature.overlay.ContainerOverlays;
import net.livaddons.gui.clickgui.Draw;
import net.livaddons.gui.clickgui.Resolution;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Renders solutions for Floor 7 terminals in a custom menu that replaces the terminal window. */
public final class TerminalGui implements ContainerOverlays.Overlay {
    public static final TerminalGui INSTANCE = new TerminalGui();

    // toggles
    public static boolean redGreenTerm = true;
    public static boolean colorsTerm = true;
    public static boolean startsWithTerm = true;
    public static boolean rubixTerm = true;
    public static boolean numbersTerm = true;
    public static boolean melodyTerm = true;
    // sounds
    public static boolean soundsEnabled = true;
    // settings
    public static double scale = 1.0;
    public static double slotGap = 0.0;
    public static double padding = 2.0;
    public static int slotStyle; // 0 Rect, 1 Bordered-Rect, 2 Button
    public static int fcDelay = 350;
    public static int breakTimeout = 500;
    public static int maxCps = 15;
    public static int backgroundColor = 0x64000000;
    public static int borderColor = 0xFFFFFFFF;
    public static boolean rainbowBorder;
    public static double rainbowBorderSpeed = 1.0;
    public static int titleColor = 0xFFFFFFFF;
    public static int overlayTextColor = 0xFFFFFFFF;
    public static int solutionColor = 0x8200FF00;
    public static int positiveColor = 0x820072FF;
    public static int negativeColor = 0x82CD0000;
    public static boolean showNumbers;
    public static int firstColor = 0x8200FF00;
    public static int secondColor = 0x82FFFF78;
    public static int thirdColor = 0x82C80000;
    public static int columnColor = 0x82FF00FF;
    public static int indicatorColor = 0x82FF7400;
    public static int wrongColor = 0x82FF0000;

    // listener state
    private static Terminal currentHandler;
    private static int windowId = -1;
    private static String currentTitle = "";
    private static final Map<Integer, ItemStack> currentItems = new HashMap<>();
    private static final List<Terminal.Click> clickedSlots = new ArrayList<>();
    private static long initialOpenTime;
    private static Long lastClick;
    private static long lastDropTime;
    private static Integer cachedMinCol;
    private static Integer cachedMinRow;
    private static Integer hoveredSlot;

    private TerminalGui() {}

    private static boolean enabledFor(Terminal terminal) {
        if (terminal instanceof Terminal.NumberTerminal) return numbersTerm;
        if (terminal instanceof Terminal.ColorsTerminal) return colorsTerm;
        if (terminal instanceof Terminal.MelodyTerminal) return melodyTerm;
        if (terminal instanceof Terminal.RubixTerminal) return rubixTerm;
        if (terminal instanceof Terminal.RedGreenTerminal) return redGreenTerm;
        if (terminal instanceof Terminal.StartWithTerminal) return startsWithTerm;
        return false;
    }

    // ------------------------------------------------------------------ listener

    /** Resets the state when no terminal window is open any more. */
    public static void tick(Minecraft client) {
        if (currentHandler == null) return;
        if (!(client.gui.screen() instanceof AbstractContainerScreen<?> screen)
                || screen.getMenu().containerId != windowId) {
            reset();
        }
    }

    private static void open(AbstractContainerScreen<?> screen, Terminal handler) {
        reset();
        currentHandler = handler;
        windowId = screen.getMenu().containerId;
        currentTitle = screen.getTitle().getString();
        initialOpenTime = System.currentTimeMillis();
        readItems(screen.getMenu(), currentItems);
        if (handler instanceof Terminal.MelodyTerminal) {
            currentItems.forEach((slot, stack) -> handler.solve(currentItems, currentTitle, slot, stack));
        } else {
            handler.solve(currentItems, currentTitle, 0, ItemStack.EMPTY);
        }
        cachedMinCol = null;
        cachedMinRow = null;
        hoveredSlot = null;
    }

    private static void readItems(AbstractContainerMenu menu, Map<Integer, ItemStack> into) {
        into.clear();
        int count = Math.min(menu.slots.size(), currentHandler == null ? 0 : currentHandler.slotCount());
        for (int i = 0; i < count; i++) into.put(i, menu.slots.get(i).getItem().copy());
    }

    /** Detects slot changes since the last frame (what the slot update packets did in the original). */
    private static void sync(AbstractContainerMenu menu) {
        Terminal handler = currentHandler;
        if (handler == null) return;
        int count = Math.min(menu.slots.size(), handler.slotCount());
        for (int i = 0; i < count; i++) {
            ItemStack now = menu.slots.get(i).getItem();
            ItemStack before = currentItems.get(i);
            if (before != null && ItemStack.matches(before, now)) continue;
            currentItems.put(i, now.copy());
            if (Terminal.is(now, Items.STAINED_GLASS_PANE.black())) continue;
            if (handler instanceof Terminal.RubixTerminal) continue;
            handler.solve(currentItems, currentTitle, i, now);
            if (!(handler instanceof Terminal.MelodyTerminal)) {
                for (Terminal.Click click : clickedSlots) handler.predict(click);
            }
        }

        if (lastClick != null && System.currentTimeMillis() - lastClick >= breakTimeout) {
            readItems(menu, currentItems);
            handler.solve(currentItems, currentTitle, 0, ItemStack.EMPTY);
            clickedSlots.clear();
            lastClick = System.currentTimeMillis();
        }
    }

    private static void reset() {
        if (currentHandler != null) Terminal.ALL.forEach(Terminal::reset);
        currentHandler = null;
        windowId = -1;
        currentTitle = "";
        currentItems.clear();
        clickedSlots.clear();
        lastClick = null;
        initialOpenTime = 0;
    }

    private static boolean checkFcDelay() {
        return System.currentTimeMillis() - initialOpenTime < fcDelay;
    }

    // ------------------------------------------------------------------ overlay

    @Override
    public boolean isActive(AbstractContainerScreen<?> screen) {
        if (!FeatureSettings.terminalSolverEnabled()) return false;
        Terminal handler = Terminal.fromTitle(screen.getTitle().getString());
        if (handler == null || !enabledFor(handler)) return false;
        if (currentHandler != handler || windowId != screen.getMenu().containerId) open(screen, handler);
        return true;
    }

    @Override
    public void render(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        sync(screen.getMenu());
        Terminal handler = currentHandler;
        if (handler == null) return;

        Resolution.push(g);
        float uiScale = 3f * (float) scale;
        float screenWidth = Resolution.width / uiScale;
        float screenHeight = Resolution.height / uiScale;
        float gap = (float) slotGap;
        float pad = (float) padding;
        float slotSize = 16f;
        float width = handler.gridWidth() * slotSize + (handler.gridWidth() - 1) * gap;
        float height = handler.gridHeight() * slotSize + (handler.gridHeight() - 1) * gap;
        float offsetX = screenWidth / 2f - width / 2f;
        float offsetY = screenHeight / 2f - height / 2f;
        float mx = Resolution.mouse(mouseX) / uiScale - offsetX;
        float my = Resolution.mouse(mouseY) / uiScale - offsetY;

        g.pose().pushMatrix();
        g.pose().scale(uiScale, uiScale);
        g.pose().translate(offsetX, offsetY);

        if ((titleColor >>> 24) != 0) {
            g.pose().pushMatrix();
            g.pose().translate(width / 2f, -15f - pad);
            g.pose().scale(1.2f, 1.2f);
            Draw.centered(g, handler.displayName(), 0, 0, titleColor);
            g.pose().popMatrix();
        }
        if ((backgroundColor >>> 24) != 0) Draw.rect(g, -pad, -pad, width + pad * 2, height + pad * 2, backgroundColor);
        if ((borderColor >>> 24) != 0) {
            if (rainbowBorder) rainbowBorder(g, -pad, -pad, width + pad * 2, height + pad * 2);
            else Draw.border(g, -pad, -pad, width + pad * 2, height + pad * 2, borderColor);
        }

        if (cachedMinCol == null) cachedMinCol = handler.solution.stream().mapToInt(c -> c.slotId() % 9).min().orElse(0);
        if (cachedMinRow == null) cachedMinRow = handler.solution.stream().mapToInt(c -> c.slotId() / 9).min().orElse(0);
        int minCol = cachedMinCol;
        int minRow = cachedMinRow;
        Terminal.SlotPos slotPos = slot -> new float[]{(slot % 9 - minCol) * (slotSize + gap), (slot / 9 - minRow) * (slotSize + gap)};

        if (mx < 0 || my < 0 || mx > width || my > height) {
            hoveredSlot = null;
        } else {
            float cell = slotSize + gap;
            hoveredSlot = ((int) (my / cell) + minRow) * 9 + (int) (mx / cell) + minCol;
        }

        List<Terminal.Click> solution = List.copyOf(handler.solution);
        for (int index = 0; index < solution.size(); index++) {
            Terminal.Click click = solution.get(index);
            float[] pos = slotPos.of(click.slotId());
            handler.renderSlot(g, pos[0], pos[1], index, click, solutionColor);
        }
        handler.render(g, solutionColor, slotPos, mx, my, slot -> hoveredSlot = slot);

        g.pose().popMatrix();
        Resolution.pop(g);
    }

    @Override
    public boolean mouseClicked(AbstractContainerScreen<?> screen, MouseButtonEvent event) {
        click();
        return true;
    }

    @Override
    public boolean keyPressed(AbstractContainerScreen<?> screen, KeyEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.key() == GLFW.GLFW_KEY_ESCAPE || mc.options.keyInventory.matches(event)) return false;
        if (!mc.options.keyDrop.matches(event)) return true;
        if (System.currentTimeMillis() - lastDropTime < 1000L / maxCps) return true;
        lastDropTime = System.currentTimeMillis();
        click();
        return true;
    }

    private static void click() {
        Terminal handler = currentHandler;
        if (handler == null || checkFcDelay() || hoveredSlot == null) return;
        Terminal.Click click = handler.getClickForSlot(hoveredSlot);
        if (click == null) return;
        handler.predict(click);
        send(click);
    }

    private static void send(Terminal.Click click) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.gameMode == null || mc.player == null || windowId == -1) return;
        if (click.btn() == 0) {
            mc.gameMode.handleContainerInput(windowId, click.slotId(), 2, ContainerInput.CLONE, mc.player);
        } else {
            mc.gameMode.handleContainerInput(windowId, click.slotId(), click.btn(), ContainerInput.PICKUP, mc.player);
        }
        clickedSlots.add(click);
        currentHandler.onSlotClick(click.slotId());
        if (!(currentHandler instanceof Terminal.MelodyTerminal)) lastClick = System.currentTimeMillis();
        if (soundsEnabled) {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), 2f, 0.5f));
        }
    }

    // ------------------------------------------------------------------ drawing helpers

    public static float spanFor(int count) {
        return count * 16f + (count - 1) * (float) slotGap;
    }

    public static void drawSlot(GuiGraphicsExtractor g, float x, float y, int color, float w, float h) {
        switch (slotStyle) {
            case 1 -> {
                Draw.rect(g, x, y, w, h, (color & 0xFFFFFF) | 40 << 24);
                Draw.border(g, x, y, w, h, color);
            }
            case 2 -> {
                int base = darker(color);
                Draw.rect(g, x, y, 1, h, brighter(base));
                Draw.rect(g, x + 1, y, w - 1, 1, brighter(base));
                Draw.rect(g, x + w - 1, y + 1, 1, h - 1, darker(base));
                Draw.rect(g, x + 1, y + h - 1, w - 2, 1, darker(base));
                Draw.rect(g, x + 1, y + 1, w - 2, h - 2, base);
            }
            default -> Draw.rect(g, x, y, w, h, color);
        }
    }

    public static void drawCenteredText(GuiGraphicsExtractor g, String text, float slotX, float slotY) {
        Draw.centered(g, text, slotX + 8f, slotY + 8f - Draw.font().lineHeight / 2f, overlayTextColor);
    }

    private static void rainbowBorder(GuiGraphicsExtractor g, float x, float y, float w, float h) {
        int alpha = borderColor >>> 24;
        float time = (System.currentTimeMillis() % 100000L) / 1000f * (float) rainbowBorderSpeed;
        float perimeter = 2 * (w + h);
        int segments = 80;
        for (int i = 0; i < segments; i++) {
            float t0 = i / (float) segments * perimeter;
            float t1 = (i + 1) / (float) segments * perimeter;
            int color = (alpha << 24) | (java.awt.Color.HSBtoRGB((i / (float) segments + time) % 1f, 1f, 1f) & 0xFFFFFF);
            borderSegment(g, x, y, w, h, t0, t1, color);
        }
    }

    private static void borderSegment(GuiGraphicsExtractor g, float x, float y, float w, float h, float t0, float t1, int color) {
        float[][] edges = {{x, y, w, 0}, {x + w, y, 0, h}, {x + w, y + h, -w, 0}, {x, y + h, 0, -h}};
        float offset = 0;
        for (float[] edge : edges) {
            float len = Math.abs(edge[2]) + Math.abs(edge[3]);
            float a = Math.max(t0, offset);
            float b = Math.min(t1, offset + len);
            if (b > a) {
                float sx = edge[0] + Math.signum(edge[2]) * (a - offset) + Math.signum(edge[3]) * 0;
                float sy = edge[1] + Math.signum(edge[3]) * (a - offset);
                float ex = edge[0] + Math.signum(edge[2]) * (b - offset);
                float ey = edge[1] + Math.signum(edge[3]) * (b - offset);
                Draw.rect(g, Math.min(sx, ex) - (edge[2] == 0 ? 0.5f : 0), Math.min(sy, ey) - (edge[3] == 0 ? 0.5f : 0),
                        Math.max(1f, Math.abs(ex - sx)), Math.max(1f, Math.abs(ey - sy)), color);
            }
            offset += len;
        }
    }

    private static int brighter(int color) {
        java.awt.Color c = new java.awt.Color(color, true).brighter();
        return (color & 0xFF000000) | (c.getRGB() & 0xFFFFFF);
    }

    private static int darker(int color) {
        java.awt.Color c = new java.awt.Color(color, true).darker();
        return (color & 0xFF000000) | (c.getRGB() & 0xFFFFFF);
    }

    // ------------------------------------------------------------------ settings

    public static void load(JsonObject root) {
        if (!root.has("terminalGui") || !root.get("terminalGui").isJsonObject()) return;
        JsonObject o = root.getAsJsonObject("terminalGui");
        redGreenTerm = b(o, "redGreenTerm", true);
        colorsTerm = b(o, "colorsTerm", true);
        startsWithTerm = b(o, "startsWithTerm", true);
        rubixTerm = b(o, "rubixTerm", true);
        numbersTerm = b(o, "numbersTerm", true);
        melodyTerm = b(o, "melodyTerm", true);
        soundsEnabled = b(o, "soundsEnabled", true);
        scale = d(o, "scale", 1.0);
        slotGap = d(o, "slotGap", 0.0);
        padding = d(o, "padding", 2.0);
        slotStyle = i(o, "slotStyle", 0);
        fcDelay = i(o, "fcDelay", 350);
        breakTimeout = i(o, "breakTimeout", 500);
        maxCps = i(o, "maxCps", 15);
        backgroundColor = i(o, "backgroundColor", 0x64000000);
        borderColor = i(o, "borderColor", 0xFFFFFFFF);
        rainbowBorder = b(o, "rainbowBorder", false);
        rainbowBorderSpeed = d(o, "rainbowBorderSpeed", 1.0);
        titleColor = i(o, "titleColor", 0xFFFFFFFF);
        overlayTextColor = i(o, "overlayTextColor", 0xFFFFFFFF);
        solutionColor = i(o, "solutionColor", 0x8200FF00);
        positiveColor = i(o, "positiveColor", 0x820072FF);
        negativeColor = i(o, "negativeColor", 0x82CD0000);
        showNumbers = b(o, "showNumbers", false);
        firstColor = i(o, "firstColor", 0x8200FF00);
        secondColor = i(o, "secondColor", 0x82FFFF78);
        thirdColor = i(o, "thirdColor", 0x82C80000);
        columnColor = i(o, "columnColor", 0x82FF00FF);
        indicatorColor = i(o, "indicatorColor", 0x82FF7400);
        wrongColor = i(o, "wrongColor", 0x82FF0000);
    }

    public static void save(JsonObject root) {
        JsonObject o = new JsonObject();
        o.addProperty("redGreenTerm", redGreenTerm);
        o.addProperty("colorsTerm", colorsTerm);
        o.addProperty("startsWithTerm", startsWithTerm);
        o.addProperty("rubixTerm", rubixTerm);
        o.addProperty("numbersTerm", numbersTerm);
        o.addProperty("melodyTerm", melodyTerm);
        o.addProperty("soundsEnabled", soundsEnabled);
        o.addProperty("scale", scale);
        o.addProperty("slotGap", slotGap);
        o.addProperty("padding", padding);
        o.addProperty("slotStyle", slotStyle);
        o.addProperty("fcDelay", fcDelay);
        o.addProperty("breakTimeout", breakTimeout);
        o.addProperty("maxCps", maxCps);
        o.addProperty("backgroundColor", backgroundColor);
        o.addProperty("borderColor", borderColor);
        o.addProperty("rainbowBorder", rainbowBorder);
        o.addProperty("rainbowBorderSpeed", rainbowBorderSpeed);
        o.addProperty("titleColor", titleColor);
        o.addProperty("overlayTextColor", overlayTextColor);
        o.addProperty("solutionColor", solutionColor);
        o.addProperty("positiveColor", positiveColor);
        o.addProperty("negativeColor", negativeColor);
        o.addProperty("showNumbers", showNumbers);
        o.addProperty("firstColor", firstColor);
        o.addProperty("secondColor", secondColor);
        o.addProperty("thirdColor", thirdColor);
        o.addProperty("columnColor", columnColor);
        o.addProperty("indicatorColor", indicatorColor);
        o.addProperty("wrongColor", wrongColor);
        root.add("terminalGui", o);
    }

    private static boolean b(JsonObject o, String key, boolean fallback) {
        return o.has(key) ? o.get(key).getAsBoolean() : fallback;
    }

    private static int i(JsonObject o, String key, int fallback) {
        return o.has(key) ? o.get(key).getAsInt() : fallback;
    }

    private static double d(JsonObject o, String key, double fallback) {
        return o.has(key) ? o.get(key).getAsDouble() : fallback;
    }
}
