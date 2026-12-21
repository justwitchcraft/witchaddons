/*
 * Ported from Odin (https://github.com/odtheking/Odin),
 * Copyright (c) 2025, odtheking, BSD 3-Clause License.
 */
package net.livaddons.feature;

import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

/** Displays timers for Necron, Goldor, Storm, fire freeze and time lost to server lag, counted in server ticks. */
public final class TickTimers {
    private static final String GOLDOR = "[BOSS] Goldor: Who dares trespass into my domain?";
    private static final String CORE_OPENING = "The Core entrance is opening!";
    private static final String STORM_END = "[BOSS] Storm: I should have known that I stood no chance.";
    private static final String STORM_START = "[BOSS] Storm: Pathetic Maxor, just like expected.";
    private static final String STORM_PY_ENERGY = "[BOSS] Storm: ENERGY HEED MY CALL!";
    private static final String STORM_PY_THUNDER = "[BOSS] Storm: THUNDER LET ME BE YOUR CATALYST!";
    private static final String PROFESSOR = "[BOSS] The Professor: Oh? You found my Guardians' one weakness?";

    private static final int GOLDOR_START_DELAY = 64;

    public static boolean enabled;
    public static boolean displayInTicks;
    public static boolean symbolDisplay = true;
    public static boolean showPrefix = true;
    public static boolean startTimer;

    /** One movable line of text. Positions are fractions of the free screen space, so they survive resizing. */
    public static final class Hud {
        public static final float MIN_SCALE = 0.5f;
        public static final float MAX_SCALE = 5f;

        public final String name;
        public final String description;
        private final String key;
        private final Supplier<String> example;
        private final Supplier<String> line;
        public boolean enabled;
        private float relX = 0.01f;
        private float relY;
        private float scale = 1f;

        /** Draws a HUD that is more than one line of text, at (0, 0) and unscaled. */
        public interface Painter {
            void paint(GuiGraphicsExtractor graphics, boolean preview);
        }

        private final Painter painter;
        private final java.util.function.IntSupplier baseWidth;
        private final java.util.function.IntSupplier baseHeight;

        Hud(String key, String name, String description, boolean enabled, float relY,
                    Supplier<String> example, Supplier<String> line) {
            this(key, name, description, enabled, relY, example, line, null, null, null);
        }

        /** A HUD drawn by a painter, whose unscaled size is baseWidth x baseHeight. */
        Hud(String key, String name, String description, boolean enabled, float relY, Painter painter,
            java.util.function.IntSupplier baseWidth, java.util.function.IntSupplier baseHeight) {
            this(key, name, description, enabled, relY, null, null, painter, baseWidth, baseHeight);
        }

        private Hud(String key, String name, String description, boolean enabled, float relY,
                    Supplier<String> example, Supplier<String> line, Painter painter,
                    java.util.function.IntSupplier baseWidth, java.util.function.IntSupplier baseHeight) {
            this.key = key;
            this.name = name;
            this.description = description;
            this.enabled = enabled;
            this.relY = relY;
            this.example = example;
            this.line = line;
            this.painter = painter;
            this.baseWidth = baseWidth;
            this.baseHeight = baseHeight;
        }

        public int width() {
            if (painter != null) return Math.round(baseWidth.getAsInt() * scale);
            return Math.round(Minecraft.getInstance().font.width(example.get()) * scale);
        }

        public int height() {
            if (painter != null) return Math.round(baseHeight.getAsInt() * scale);
            return Math.round(Minecraft.getInstance().font.lineHeight * scale);
        }

        private int freeWidth() {
            return Math.max(1, Minecraft.getInstance().getWindow().getGuiScaledWidth() - width());
        }

        private int freeHeight() {
            return Math.max(1, Minecraft.getInstance().getWindow().getGuiScaledHeight() - height());
        }

        public int x() {
            return Math.round(relX * freeWidth());
        }

        public int y() {
            return Math.round(relY * freeHeight());
        }

        public void moveTo(int x, int y) {
            relX = Math.clamp(x / (float) freeWidth(), 0f, 1f);
            relY = Math.clamp(y / (float) freeHeight(), 0f, 1f);
        }

        public void resize(float amount) {
            scale = Math.clamp(scale + amount, MIN_SCALE, MAX_SCALE);
        }

        public boolean contains(double mouseX, double mouseY) {
            return mouseX >= x() && mouseX <= x() + width() && mouseY >= y() && mouseY <= y() + height();
        }

        void load(JsonObject o) {
            if (!o.has(key) || !o.get(key).isJsonObject()) return;
            JsonObject h = o.getAsJsonObject(key);
            enabled = bool(h, "enabled", enabled);
            if (h.has("relX")) relX = Math.clamp(h.get("relX").getAsFloat(), 0f, 1f);
            if (h.has("relY")) relY = Math.clamp(h.get("relY").getAsFloat(), 0f, 1f);
            if (h.has("scale")) scale = Math.clamp(h.get("scale").getAsFloat(), MIN_SCALE, MAX_SCALE);
        }

        void save(JsonObject o) {
            JsonObject h = new JsonObject();
            h.addProperty("enabled", enabled);
            h.addProperty("relX", relX);
            h.addProperty("relY", relY);
            h.addProperty("scale", scale);
            o.add(key, h);
        }

        public void render(GuiGraphicsExtractor graphics, boolean preview) {
            if (painter != null) {
                graphics.pose().pushMatrix();
                graphics.pose().translate(x(), y());
                graphics.pose().scale(scale);
                painter.paint(graphics, preview);
                graphics.pose().popMatrix();
                return;
            }
            String text = preview ? example.get() : line.get();
            if (text == null) return;
            graphics.pose().pushMatrix();
            graphics.pose().translate(x(), y());
            graphics.pose().scale(scale);
            graphics.text(Minecraft.getInstance().font, Component.literal(text), 0, 0, 0xFFFFFFFF);
            graphics.pose().popMatrix();
        }
    }

    public static final Hud GOLDOR_HUD = new Hud("goldor", "Goldor Hud",
            "Displays a timer for Goldor's Core entrance opening.", true, 0.30f,
            () -> formatTimer(35, 60, "§7Tick:"), TickTimers::goldorLine);

    public static final List<Hud> HUDS = List.of(
            GOLDOR_HUD,
            new Hud("stormPad", "Storm Pad Hud", "Displays a timer for Storm's Pad.", true, 0.34f,
                    () -> formatTimer(15, 20, "§bPad:"),
                    () -> line(cycle(TickTimers.padStart, 20), 20, "§bPad:")),
            new Hud("stormLightning", "Storm Lightning Hud", "Displays a timer for Storm's Lightning.", true, 0.38f,
                    () -> formatTimer(520, 520, "§bLightning:"),
                    () -> line(left(TickTimers.lightningEnd), 520, "§bLightning:")),
            new Hud("stormPy", "Storm PY Hud", "Displays a timer for when to crush Storm under the purple pillar.", true, 0.42f,
                    () -> formatTimer(55, 55, "§bPY:"),
                    () -> line(left(TickTimers.pyEnd), 55, "§bPY:")),
            new Hud("stormTick", "Storm Tick Hud", "Displays how long Storm's phase has been going.", true, 0.46f,
                    () -> formatTimer(200, 540, "§bStorm:", "§a"),
                    () -> line(TickTimers.stormStart < 0 ? -1 : (int) (TickTimers.serverTick - TickTimers.stormStart), 540, "§bStorm:")),
            new Hud("fireFreeze", "Fire Freeze Hud", "Displays a timer for when to use fire freeze in M3.", true, 0.50f,
                    () -> formatTimer(50, 60, "Fire Freeze:"), TickTimers::fireFreezeLine),
            new Hud("serverLag", "Server Lag Hud",
                    "Displays how much time has been lost to server lag since joining the world.", false, 0.54f,
                    () -> formatLag(1250), () -> TickTimers.lagStartTick >= 0 ? formatLag(TickTimers.lagMs) : null));

    /** Server ticks seen so far. Only the network thread writes it. */
    private static volatile long serverTick;

    private static long goldorTickStart = -1;
    private static long goldorStartEnd = -1;
    private static long padStart = -1;
    private static long lightningEnd = -1;
    private static long pyEnd = -1;
    private static boolean pyTriggered;
    private static long stormStart = -1;
    private static long fireFreezeEnd = -1;
    private static volatile long lagStartTick = -1;
    private static volatile long lagStartMs;
    private static volatile long lagMs;

    private TickTimers() {
    }

    public static void init() {
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> reset());
        // ALLOW runs before other mods can hide the message.
        ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
            if (!overlay) {
                String text = ChatFormatting.stripFormatting(message.getString());
                if (text != null) onMessage(text);
            }
            return true;
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("livaddons", "tick_timers"), (graphics, delta) -> {
            if (!enabled) return;
            for (Hud hud : HUDS) if (hud.enabled) hud.render(graphics, false);
        });
    }

    /** Server ticks counted since the game started. */
    public static long serverTick() {
        return serverTick;
    }

    /** Every HUD line that is switched on and can be moved in GUI Positions. */
    public static List<Hud> editableHuds() {
        List<Hud> huds = new java.util.ArrayList<>();
        if (enabled) for (Hud hud : HUDS) if (hud.enabled) huds.add(hud);
        if (BloodCamp.enabled && BloodCamp.MOVE_HUD.enabled) huds.add(BloodCamp.MOVE_HUD);
        if (InvincibilityTimer.enabled && InvincibilityTimer.HUD.enabled) huds.add(InvincibilityTimer.HUD);
        if (MapInfo.enabled && MapInfo.ROOM_SECRETS_HUD.enabled) huds.add(MapInfo.ROOM_SECRETS_HUD);
        if (MapInfo.enabled && MapInfo.FULL_HUD.enabled) huds.add(MapInfo.FULL_HUD);
        return huds;
    }

    /** Hypixel sends one ping packet per server tick. Called on the network thread. */
    public static void onServerTick() {
        long now = serverTick + 1;
        serverTick = now;
        long nowMs = System.currentTimeMillis();
        if (lagStartTick < 0) {
            lagStartMs = nowMs;
            lagStartTick = now;
        }
        lagMs = Math.max(0, nowMs - lagStartMs - (now - lagStartTick) * 50);
    }

    private static void onMessage(String message) {
        long now = serverTick;
        switch (message) {
            case GOLDOR -> goldorTickStart = now;
            case CORE_OPENING -> {
                goldorStartEnd = -1;
                goldorTickStart = -1;
            }
            case STORM_END -> {
                goldorStartEnd = now + GOLDOR_START_DELAY;
                padStart = -1;
                stormStart = -1;
            }
            case STORM_START -> {
                padStart = now;
                lightningEnd = now + 520;
                stormStart = now;
            }
            case STORM_PY_ENERGY, STORM_PY_THUNDER -> {
                if (pyTriggered) return;
                pyTriggered = true;
                pyEnd = now + 55;
            }
            case PROFESSOR -> fireFreezeEnd = now + 160;
            default -> {
            }
        }
    }

    private static void reset() {
        goldorStartEnd = -1;
        goldorTickStart = -1;
        padStart = -1;
        lightningEnd = -1;
        pyEnd = -1;
        pyTriggered = false;
        stormStart = -1;
        fireFreezeEnd = -1;
        lagStartTick = -1;
        lagMs = 0;
    }

    // ---------------------------------------------------------------- lines

    private static int left(long endTick) {
        return endTick < 0 ? -1 : (int) (endTick - serverTick);
    }

    /** Counts down from period - 1 to 0, over and over. */
    private static int cycle(long startTick, int period) {
        return startTick < 0 ? -1 : (int) Math.floorMod(startTick - serverTick, (long) period);
    }

    private static String line(int time, int max, String prefix) {
        return time >= 0 ? formatTimer(time, max, prefix) : null;
    }

    private static String goldorLine() {
        int start = left(goldorStartEnd);
        if (start >= 0 && startTimer) return formatTimer(start, GOLDOR_START_DELAY, "§aStart:");
        return line(cycle(goldorTickStart, 60), 60, "§7Tick:");
    }

    private static String fireFreezeLine() {
        int time = left(fireFreezeEnd);
        int untilFreeze = time - 100;
        if (untilFreeze > 0) return formatTimer(untilFreeze, 60, "Fire Freeze:");
        return time >= 0 ? "Use Fire Freeze" : null;
    }

    private static String formatLag(long ms) {
        String color = ms < 1000 ? "§a" : ms < 3000 ? "§6" : "§c";
        return (showPrefix ? "§7Lag: " : "") + color + formatTime(ms / 50, ms / 1000f);
    }

    private static String formatTimer(int time, int max, String prefix) {
        return formatTimer(time, max, prefix, time >= max * 0.66 ? "§a" : time >= max * 0.33 ? "§6" : "§c");
    }

    private static String formatTimer(int time, int max, String prefix, String color) {
        return (showPrefix ? prefix + " " : "") + color + formatTime(time, time / 20f);
    }

    private static String formatTime(long ticks, float seconds) {
        if (displayInTicks) return ticks + (symbolDisplay ? "t" : "");
        return String.format(Locale.US, "%.2f", seconds) + (symbolDisplay ? "s" : "");
    }

    // ---------------------------------------------------------------- config

    static void load(JsonObject root) {
        if (!root.has("tickTimers") || !root.get("tickTimers").isJsonObject()) return;
        JsonObject o = root.getAsJsonObject("tickTimers");
        enabled = bool(o, "enabled", enabled);
        displayInTicks = bool(o, "displayInTicks", displayInTicks);
        symbolDisplay = bool(o, "symbolDisplay", symbolDisplay);
        showPrefix = bool(o, "showPrefix", showPrefix);
        startTimer = bool(o, "startTimer", startTimer);
        for (Hud hud : HUDS) hud.load(o);
    }

    static void save(JsonObject root) {
        JsonObject o = new JsonObject();
        o.addProperty("enabled", enabled);
        o.addProperty("displayInTicks", displayInTicks);
        o.addProperty("symbolDisplay", symbolDisplay);
        o.addProperty("showPrefix", showPrefix);
        o.addProperty("startTimer", startTimer);
        for (Hud hud : HUDS) hud.save(o);
        root.add("tickTimers", o);
    }

    private static boolean bool(JsonObject o, String key, boolean fallback) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsBoolean() : fallback;
    }
}
