package net.livaddons.feature;

import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.livaddons.feature.dungeon.DungeonTeam;
import net.livaddons.feature.dungeon.DungeonTeam.DungeonClass;
import net.livaddons.feature.dungeon.DungeonTeam.DungeonPlayer;
import net.livaddons.feature.overlay.ContainerOverlays;
import net.livaddons.gui.clickgui.Draw;
import net.livaddons.gui.clickgui.Resolution;
import net.livaddons.gui.clickgui.Style;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Custom Leap Menu and leap message. */
public final class LeapMenu implements ContainerOverlays.Overlay {
    public static final LeapMenu INSTANCE = new LeapMenu();

    // settings
    public static boolean enabled;
    public static boolean customLeapMenu;
    public static int renderMode; // 0 Default, 1 Wheel
    public static int sorting; // 0 A-Z Class, 1 A-Z Name, 2 Odin Sorting, 3 No Sorting
    public static boolean leftClickOnly;
    public static int scale = 50;
    public static boolean showLastDoorOpener;
    public static boolean tintDeadPlayers = true;
    public static boolean leapKeybinds;
    public static int keybindMode; // 0 Corners, 1 Class
    public static final int[] slotKeys = {GLFW.GLFW_KEY_1, GLFW.GLFW_KEY_2, GLFW.GLFW_KEY_3, GLFW.GLFW_KEY_4};
    public static final int[] classKeys = {-1, -1, -1, -1, -1};
    public static boolean announceSpiritLeaps = true;
    public static String leapMessage = "Leaping to {name}";
    public static boolean hideAfterLeap;
    public static double hideTime = 3.5;

    private static final Pattern PLAYER_NAME = Pattern.compile("(?:\\[.+?] )?(\\w+)");
    private static final Pattern DOOR_OPENER = Pattern.compile("^(?:\\[.+?] )?(\\w+) opened a WITHER door!$");

    private record Entry(int slotIndex, DungeonPlayer player) {}

    private static final Entry[] players = new Entry[4];
    private static long hideUntil;
    private static String lastDoorOpener;

    // grid
    private static final float BOX_WIDTH = 128f * 1.3f;
    private static final float BOX_HEIGHT = 80f * 0.8f;
    private static final float PADDING = 40f;
    private static final int HEAD_SIZE = 50;

    // wheel
    private static final int SLOTS = 5;
    private static final double SEGMENT_ANGLE = Math.PI * 2.0 / SLOTS;
    private static final float OUTER_RADIUS = 130f;
    private static final float INNER_RADIUS = OUTER_RADIUS * 0.45f;
    private static final int WHEEL_HEAD = 32;
    private static Integer wheelHovered;

    private LeapMenu() {}

    public static void init() {
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (overlay) return;
            String text = ChatFormatting.stripFormatting(message.getString());
            if (text == null) return;
            Matcher door = DOOR_OPENER.matcher(text);
            if (door.matches()) lastDoorOpener = door.group(1);
            if (!enabled || !text.startsWith("You have teleported to ") || !text.endsWith("!")) return;
            String name = text.substring("You have teleported to ".length(), text.length() - 1);
            if (announceSpiritLeaps) {
                String msg = leapMessage.replace("{name}", name);
                var connection = Minecraft.getInstance().getConnection();
                if (!msg.isBlank() && connection != null) connection.sendCommand("pc " + msg);
            }
            if (hideAfterLeap) hideUntil = System.currentTimeMillis() + (long) (hideTime * 1000L);
        });
    }

    public static boolean shouldHide(Entity entity) {
        if (System.currentTimeMillis() > hideUntil) return false;
        if (!(entity instanceof Player)) return false;
        Player self = Minecraft.getInstance().player;
        if (self == null || entity == self) return false;
        if (entity.distanceToSqr(self) > 4) return false;
        String name = entity.getName().getString();
        return DungeonTeam.teammatesNoSelf().stream().anyMatch(p -> p.name.equals(name));
    }

    // ------------------------------------------------------------------ overlay

    @Override
    public boolean isActive(AbstractContainerScreen<?> screen) {
        if (!enabled || !customLeapMenu || !DungeonTeam.inDungeon()) return false;
        String title = screen.getTitle().getString().toLowerCase(Locale.ROOT);
        return title.contains("spirit leap") || title.contains("teleport to player");
    }

    @Override
    public void render(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        update(screen.getMenu());
        if (Arrays.stream(players).allMatch(e -> e == null)) {
            Resolution.push(g);
            g.pose().pushMatrix();
            g.pose().translate(Resolution.width / 2f, Resolution.height / 2f);
            g.pose().scale(4f, 4f);
            Draw.centered(g, "§4§lNo players found", 0, -4, Style.WHITE);
            g.pose().popMatrix();
            Resolution.pop(g);
            return;
        }
        if (renderMode == 1) renderWheel(g, mouseX, mouseY);
        else renderGrid(g);
    }

    @Override
    public boolean mouseClicked(AbstractContainerScreen<?> screen, MouseButtonEvent event) {
        if (event.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT && leftClickOnly) return true;
        Integer index = hoveredIndex();
        if (index != null) triggerLeap(screen, index);
        return true;
    }

    @Override
    public boolean keyPressed(AbstractContainerScreen<?> screen, KeyEvent event) {
        Integer index = keybindIndex(event.key());
        if (index == null) return false;
        triggerLeap(screen, index);
        return true;
    }

    private static Integer hoveredIndex() {
        if (renderMode == 1) return wheelHovered;
        Minecraft mc = Minecraft.getInstance();
        double cx = mc.getWindow().getScreenWidth() / 2.0;
        double cy = mc.getWindow().getScreenHeight() / 2.0;
        double mx = mc.mouseHandler.xpos();
        double my = mc.mouseHandler.ypos();
        if (mx < cx && my < cy) return 0;
        if (mx > cx && my < cy) return 1;
        if (mx < cx && my > cy) return 2;
        if (mx > cx && my > cy) return 3;
        return null;
    }

    private static Integer keybindIndex(int key) {
        if (!leapKeybinds || key < 0) return null;
        int index = -1;
        if (keybindMode == 0) {
            for (int i = 0; i < slotKeys.length; i++) {
                if (slotKeys[i] == key) {
                    index = renderMode == 1 ? wheelKeybindIndex(i) : i;
                    break;
                }
            }
        } else {
            for (int c = 0; c < classKeys.length; c++) {
                if (classKeys[c] != key) continue;
                DungeonClass clazz = DungeonClass.values()[c];
                for (int i = 0; i < players.length; i++) {
                    if (players[i] != null && players[i].player.clazz == clazz) index = i;
                }
            }
        }
        return index >= 0 && index < players.length ? index : null;
    }

    private static void triggerLeap(AbstractContainerScreen<?> screen, int index) {
        Entry entry = players[index];
        if (entry == null) return;
        Minecraft mc = Minecraft.getInstance();
        if (entry.player.dead) {
            if (mc.player != null) mc.player.sendSystemMessage(
                    net.minecraft.network.chat.Component.literal("§3LeapMenu >> §c" + entry.player.name + " is dead!"));
            return;
        }
        Style.click(1f);
        if (mc.gameMode != null && mc.player != null) {
            mc.gameMode.handleContainerInput(screen.getMenu().containerId, entry.slotIndex, 0, ContainerInput.PICKUP, mc.player);
        }
    }

    // ------------------------------------------------------------------ data

    private static void update(AbstractContainerMenu menu) {
        Arrays.fill(players, null);
        Map<String, Integer> heads = new HashMap<>();
        for (int i = 0; i < menu.slots.size() - 36; i++) {
            ItemStack stack = menu.slots.get(i).getItem();
            if (stack.isEmpty() || !stack.is(Items.PLAYER_HEAD)) continue;
            Matcher matcher = PLAYER_NAME.matcher(ChatFormatting.stripFormatting(stack.getHoverName().getString()));
            if (matcher.find()) heads.put(matcher.group(1), i);
        }
        List<DungeonPlayer> sorted = sortTeammates(DungeonTeam.teammatesNoSelf());
        for (int i = 0; i < Math.min(4, sorted.size()); i++) {
            DungeonPlayer player = sorted.get(i);
            if (player == null) continue;
            Integer slot = heads.get(player.name);
            if (slot != null) players[i] = new Entry(slot, player);
        }
    }

    private static List<DungeonPlayer> sortTeammates(List<DungeonPlayer> teammates) {
        return switch (sorting) {
            case 0 -> teammates.stream().sorted(Comparator.comparingInt((DungeonPlayer p) -> p.clazz.ordinal())
                    .thenComparing(p -> p.name)).toList();
            case 1 -> teammates.stream().sorted(Comparator.comparing(p -> p.name)).toList();
            case 2 -> odinSorting(teammates);
            default -> teammates;
        };
    }

    private static final Map<DungeonClass, List<DungeonClass>> ODIN_SORTING = Map.of(
            DungeonClass.Archer, List.of(DungeonClass.Mage, DungeonClass.Berserk, DungeonClass.Healer, DungeonClass.Tank),
            DungeonClass.Mage, List.of(DungeonClass.Archer, DungeonClass.Berserk, DungeonClass.Healer, DungeonClass.Tank),
            DungeonClass.Berserk, List.of(DungeonClass.Archer, DungeonClass.Mage, DungeonClass.Healer, DungeonClass.Tank),
            DungeonClass.Healer, List.of(DungeonClass.Archer, DungeonClass.Berserk, DungeonClass.Mage, DungeonClass.Tank),
            DungeonClass.Tank, List.of(DungeonClass.Archer, DungeonClass.Berserk, DungeonClass.Healer, DungeonClass.Mage)
    );

    private static List<DungeonPlayer> odinSorting(List<DungeonPlayer> teammates) {
        DungeonPlayer self = DungeonTeam.self();
        List<DungeonClass> needed = self == null ? null : ODIN_SORTING.get(self.clazz);
        if (needed == null) return teammates;
        DungeonPlayer[] quadrants = new DungeonPlayer[4];
        List<DungeonPlayer> secondRound = new ArrayList<>();
        for (DungeonPlayer player : teammates) {
            int preferred = needed.indexOf(player.clazz);
            if (preferred != -1 && preferred < 4 && quadrants[preferred] == null) quadrants[preferred] = player;
            else secondRound.add(player);
        }
        for (int i = 0; i < quadrants.length; i++) {
            if (quadrants[i] == null && !secondRound.isEmpty()) quadrants[i] = secondRound.removeFirst();
        }
        List<DungeonPlayer> result = new ArrayList<>(Arrays.asList(quadrants));
        result.addAll(secondRound);
        return result;
    }

    private static int boxColor(DungeonPlayer player, boolean hovered) {
        if (showLastDoorOpener && player.name.equals(lastDoorOpener)) return hovered ? 0xFFFFFFFF : 0xFF878787;
        if (tintDeadPlayers && player.dead) {
            int tinted = Style.lerp(0xFF212121, 0xFFFF0000, 0.2f);
            return hovered ? brighter(tinted) : tinted;
        }
        return hovered ? 0xFF434343 : 0xFF212121;
    }

    private static int brighter(int color) {
        java.awt.Color c = new java.awt.Color(color, true).brighter();
        return (color & 0xFF000000) | (c.getRGB() & 0xFFFFFF);
    }

    private static int darker(int color) {
        java.awt.Color c = new java.awt.Color(color, true).darker();
        return (color & 0xFF000000) | (c.getRGB() & 0xFFFFFF);
    }

    private static void floatingRect(GuiGraphicsExtractor g, float x, float y, float w, float h, int color) {
        int ix = (int) x, iy = (int) y, iw = (int) w, ih = (int) h;
        int light = brighter(color);
        int dark = darker(color);
        g.fill(ix, iy, ix + 1, iy + ih, light);
        g.fill(ix + 1, iy, ix + iw, iy + 1, light);
        g.fill(ix + iw - 1, iy + 1, ix + iw, iy + ih, dark);
        g.fill(ix + 1, iy + ih - 1, ix + iw - 1, iy + ih, dark);
        g.fill(ix + 1, iy + 1, ix + iw - 1, iy + ih - 1, color);
    }

    private static void head(GuiGraphicsExtractor g, DungeonPlayer player, int x, int y, int size) {
        PlayerFaceExtractor.extractRenderState(g, player.skin(), x, y, size);
        Draw.border(g, x, y, size, size, player.clazz.color);
    }

    // ------------------------------------------------------------------ grid

    private static void renderGrid(GuiGraphicsExtractor g) {
        Resolution.push(g);
        float userScale = scale / 100f * 2f;
        float screenWidth = Resolution.width / userScale;
        float screenHeight = Resolution.height / userScale;
        g.pose().pushMatrix();
        g.pose().scale(userScale, userScale);

        float gridW = BOX_WIDTH * 2 + PADDING;
        float gridH = BOX_HEIGHT * 2 + PADDING;
        float startX = (screenWidth - gridW) / 2f;
        float startY = (screenHeight - gridH) / 2f;
        float[][] offsets = {
                {startX, startY},
                {startX + BOX_WIDTH + PADDING, startY},
                {startX, startY + BOX_HEIGHT + PADDING},
                {startX + BOX_WIDTH + PADDING, startY + BOX_HEIGHT + PADDING}
        };
        Integer hovered = hoveredIndex();
        for (int i = 0; i < players.length; i++) {
            Entry entry = players[i];
            if (entry == null) continue;
            float x = offsets[i][0];
            float y = offsets[i][1];
            DungeonPlayer player = entry.player;
            floatingRect(g, x, y, BOX_WIDTH, BOX_HEIGHT, Style.withAlpha(boxColor(player, hovered != null && hovered == i), 190));
            int headX = (int) (x + 10);
            int headY = (int) (y + BOX_HEIGHT / 2 - HEAD_SIZE / 2f);
            head(g, player, headX, headY, HEAD_SIZE);
            int textX = (int) (x + 10 + HEAD_SIZE + 5);
            int textY = (int) (y + BOX_HEIGHT / 2 - Draw.font().lineHeight);
            Draw.text(g, player.name, textX, textY + 2, player.clazz.color);
            Draw.text(g, player.dead ? "§cDEAD" : player.clazz.name(), textX, textY + 12, player.clazz.color);
        }
        g.pose().popMatrix();
        Resolution.pop(g);
    }

    // ------------------------------------------------------------------ wheel

    private static DungeonPlayer[] wheelSlots() {
        DungeonPlayer[] slots = new DungeonPlayer[SLOTS];
        List<DungeonPlayer> team = DungeonTeam.teammates();
        if (sorting != 0 && sorting != 2) {
            List<DungeonPlayer> sorted = sortTeammates(team);
            for (int i = 0; i < Math.min(SLOTS, sorted.size()); i++) slots[i] = sorted.get(i);
            return slots;
        }
        List<DungeonPlayer> leftovers = new ArrayList<>();
        for (DungeonPlayer player : team.stream().sorted(Comparator.comparing(p -> p.name)).toList()) {
            int index = player.clazz.ordinal();
            if (index < SLOTS && slots[index] == null) slots[index] = player;
            else leftovers.add(player);
        }
        for (DungeonPlayer player : leftovers) {
            int free = -1;
            for (int i = 0; i < SLOTS; i++) if (slots[i] == null) { free = i; break; }
            if (free == -1) break;
            slots[free] = player;
        }
        return slots;
    }

    private static int wheelKeybindIndex(int slot) {
        DungeonPlayer self = DungeonTeam.self();
        List<DungeonPlayer> others = Arrays.stream(wheelSlots()).filter(p -> p != null && p != self).toList();
        if (slot < 0 || slot >= others.size()) return -1;
        DungeonPlayer target = others.get(slot);
        for (int i = 0; i < players.length; i++) if (players[i] != null && players[i].player == target) return i;
        return -1;
    }

    private static void renderWheel(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        Resolution.push(g);
        float userScale = scale / 100f * 2f;
        float centerX = Resolution.width / userScale / 2f;
        float centerY = Resolution.height / userScale / 2f;
        float mx = Resolution.mouse(mouseX) / userScale;
        float my = Resolution.mouse(mouseY) / userScale;

        Draw.rect(g, 0, 0, Resolution.width, Resolution.height, Style.argb(0, 0, 0, 150));
        g.pose().pushMatrix();
        g.pose().scale(userScale, userScale);

        wheelHovered = null;
        Integer hoveredSlot = hoveredSlot(mx - centerX, my - centerY);
        DungeonPlayer hoveredPlayer = null;
        DungeonPlayer self = DungeonTeam.self();
        DungeonPlayer[] slots = wheelSlots();
        for (int i = 0; i < slots.length; i++) {
            DungeonPlayer player = slots[i];
            if (player == null) continue;
            boolean isSelf = player == self;
            int playerIndex = -1;
            for (int p = 0; p < players.length; p++) if (players[p] != null && players[p].player == player) playerIndex = p;
            if (!isSelf && playerIndex == -1) continue;
            boolean isHovered = !isSelf && hoveredSlot != null && i == hoveredSlot;
            if (isHovered) {
                wheelHovered = playerIndex;
                hoveredPlayer = player;
            }
            double angle = -Math.PI / 2.0 + i * SEGMENT_ANGLE;
            annularSegment(g, centerX, centerY, angle - SEGMENT_ANGLE / 2.0, angle + SEGMENT_ANGLE / 2.0,
                    Style.withAlpha(boxColor(player, isHovered), 190));

            float radius = (INNER_RADIUS + OUTER_RADIUS) / 2f;
            int headX = (int) (centerX + Math.cos(angle) * radius - WHEEL_HEAD / 2f);
            int headY = (int) (centerY + Math.sin(angle) * radius - WHEEL_HEAD / 2f - 5f);
            head(g, player, headX, headY, WHEEL_HEAD);
            scaledCentered(g, isSelf ? "§7You" : player.name, headX + WHEEL_HEAD / 2f, headY + WHEEL_HEAD + 3f,
                    player.clazz.color, 0.75f);
        }
        for (int i = 0; i < SLOTS; i++) {
            double angle = -Math.PI / 2.0 - SEGMENT_ANGLE / 2.0 + i * SEGMENT_ANGLE;
            float cos = (float) Math.cos(angle);
            float sin = (float) Math.sin(angle);
            thickLine(g, centerX + cos * (INNER_RADIUS - 1f), centerY + sin * (INNER_RADIUS - 1f),
                    centerX + cos * (OUTER_RADIUS + 1f), centerY + sin * (OUTER_RADIUS + 1f),
                    Style.argb(255, 255, 255, 40), 2f);
        }
        if (hoveredPlayer != null) {
            Draw.centered(g, hoveredPlayer.name, centerX, centerY - 9f, hoveredPlayer.clazz.color);
            scaledCentered(g, hoveredPlayer.dead ? "§cDEAD" : hoveredPlayer.clazz.name(), centerX, centerY + 2f,
                    hoveredPlayer.clazz.color, 0.8f);
        }
        g.pose().popMatrix();
        Resolution.pop(g);
    }

    private static Integer hoveredSlot(float x, float y) {
        if (Math.hypot(x, y) <= 5f) return null;
        return Math.floorMod((int) Math.floor((Math.atan2(y, x) + Math.PI / 2.0 + SEGMENT_ANGLE / 2.0) / SEGMENT_ANGLE), SLOTS);
    }

    private static void annularSegment(GuiGraphicsExtractor g, float cx, float cy, double start, double end, int color) {
        int steps = 48;
        double step = (end - start) / steps;
        float thickness = (float) (OUTER_RADIUS * step) + 1.2f;
        for (int i = 0; i < steps; i++) {
            double a = start + step * (i + 0.5);
            g.pose().pushMatrix();
            g.pose().translate(cx, cy);
            g.pose().rotate((float) a);
            Draw.rect(g, INNER_RADIUS, -thickness / 2f, OUTER_RADIUS - INNER_RADIUS, thickness, color);
            g.pose().popMatrix();
        }
    }

    private static void thickLine(GuiGraphicsExtractor g, float x1, float y1, float x2, float y2, int color, float width) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float length = (float) Math.sqrt(dx * dx + dy * dy);
        g.pose().pushMatrix();
        g.pose().translate(x1, y1);
        g.pose().rotate((float) Math.atan2(dy, dx));
        Draw.rect(g, 0, -width / 2f, length, width, color);
        g.pose().popMatrix();
    }

    private static void scaledCentered(GuiGraphicsExtractor g, String text, float x, float y, int color, float s) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(s, s);
        Draw.centered(g, text, 0, 0, color);
        g.pose().popMatrix();
    }

    // ------------------------------------------------------------------ settings

    static void load(JsonObject root) {
        if (!root.has("leapMenu") || !root.get("leapMenu").isJsonObject()) return;
        JsonObject o = root.getAsJsonObject("leapMenu");
        enabled = b(o, "enabled", false);
        customLeapMenu = b(o, "customLeapMenu", false);
        renderMode = i(o, "renderMode", 0);
        sorting = i(o, "sorting", 0);
        leftClickOnly = b(o, "leftClickOnly", false);
        scale = i(o, "scale", 50);
        showLastDoorOpener = b(o, "showLastDoorOpener", false);
        tintDeadPlayers = b(o, "tintDeadPlayers", true);
        leapKeybinds = b(o, "leapKeybinds", false);
        keybindMode = i(o, "keybindMode", 0);
        for (int k = 0; k < slotKeys.length; k++) slotKeys[k] = i(o, "slotKey" + k, GLFW.GLFW_KEY_1 + k);
        for (int k = 0; k < classKeys.length; k++) classKeys[k] = i(o, "classKey" + k, -1);
        announceSpiritLeaps = b(o, "announceSpiritLeaps", true);
        if (o.has("leapMessage")) leapMessage = o.get("leapMessage").getAsString();
        hideAfterLeap = b(o, "hideAfterLeap", false);
        if (o.has("hideTime")) hideTime = o.get("hideTime").getAsDouble();
    }

    static void save(JsonObject root) {
        JsonObject o = new JsonObject();
        o.addProperty("enabled", enabled);
        o.addProperty("customLeapMenu", customLeapMenu);
        o.addProperty("renderMode", renderMode);
        o.addProperty("sorting", sorting);
        o.addProperty("leftClickOnly", leftClickOnly);
        o.addProperty("scale", scale);
        o.addProperty("showLastDoorOpener", showLastDoorOpener);
        o.addProperty("tintDeadPlayers", tintDeadPlayers);
        o.addProperty("leapKeybinds", leapKeybinds);
        o.addProperty("keybindMode", keybindMode);
        for (int k = 0; k < slotKeys.length; k++) o.addProperty("slotKey" + k, slotKeys[k]);
        for (int k = 0; k < classKeys.length; k++) o.addProperty("classKey" + k, classKeys[k]);
        o.addProperty("announceSpiritLeaps", announceSpiritLeaps);
        o.addProperty("leapMessage", leapMessage);
        o.addProperty("hideAfterLeap", hideAfterLeap);
        o.addProperty("hideTime", hideTime);
        root.add("leapMenu", o);
    }

    private static boolean b(JsonObject o, String key, boolean fallback) {
        return o.has(key) ? o.get(key).getAsBoolean() : fallback;
    }

    private static int i(JsonObject o, String key, int fallback) {
        return o.has(key) ? o.get(key).getAsInt() : fallback;
    }
}
