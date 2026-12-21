/*
 * Ported from Odin (https://github.com/odtheking/Odin),
 * Copyright (c) 2025, odtheking, BSD 3-Clause License.
 */
package net.livaddons.feature;

import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.livaddons.feature.dungeon.DungeonScore;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Dungeon stats HUDs: score, secrets, crypts, deaths, Mimic/Prince/Bat, and secrets in the current room. */
public final class MapInfo {
    private static final String PREFIX = "§3WitchAddons §8»§r ";
    private static final Pattern ROOM_SECRETS = Pattern.compile("(\\d+)/(\\d+) Secrets");
    private static final int FULL_HEIGHT = 19;

    public static boolean enabled;
    public static boolean scoreAlert = true;
    public static boolean highlightPortal = true;
    public static boolean disableInBoss = true;
    public static boolean includeRemaining;
    /** 0 = Minimum, 1 = Remaining. */
    public static int remainingSecrets;
    public static int fullWidth = 150;
    /** 0 = Deaths, 1 = Unfound. */
    public static int deathDisplay;
    public static boolean background;
    public static int backgroundColor = 0x80555555;

    public static final String[] SECRET_COUNT = {"Minimum", "Remaining"};
    public static final String[] DEATH_DISPLAY = {"Deaths", "Unfound"};

    public static final TickTimers.Hud ROOM_SECRETS_HUD = new TickTimers.Hud("roomSecrets", "Room Secrets",
            "Displays the number of secrets in the current room.", true, 0.70f,
            () -> roomSecretsText(0, 2), MapInfo::roomSecretsLine);

    public static final TickTimers.Hud FULL_HUD = new TickTimers.Hud("fullHud", "Full Hud",
            "Displays a full hud with score, secrets, crypts, and mimic info.", true, 0.74f,
            MapInfo::paintFull, () -> fullWidth, () -> FULL_HEIGHT);

    private static int roomFound = -1;
    private static int roomMax;
    private static long roomSeen;
    private static boolean shownTitle;
    private static AABB portal;
    private static int portalSearchTick;
    private static Object lastLevel;

    private MapInfo() {
    }

    public static void init() {
        ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
            if (overlay) onActionBar(ChatFormatting.stripFormatting(message.getString()));
            return true;
        });
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("livaddons", "map_info"), (graphics, delta) -> {
            if (!enabled) return;
            if (ROOM_SECRETS_HUD.enabled) ROOM_SECRETS_HUD.render(graphics, false);
            if (FULL_HUD.enabled) FULL_HUD.render(graphics, false);
        });
        DungeonScore.onScoreUpdate(MapInfo::onScoreUpdate);
    }

    public static void tick(Minecraft client) {
        if (client.level != lastLevel) {
            lastLevel = client.level;
            shownTitle = false;
            portal = null;
            roomFound = -1;
        }
        if (enabled && highlightPortal && portal == null && DungeonScore.inClear() && ++portalSearchTick % 20 == 0) {
            portal = findPortal(client);
        }
    }

    private static void onScoreUpdate(int score) {
        if (!enabled || shownTitle || !DungeonScore.inDungeon() || !scoreAlert || score < 300) return;
        shownTitle = true;
        Minecraft client = Minecraft.getInstance();
        client.gui.hud.setTitle(Component.literal("§c300 Score!"));
        client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), 1.0f));
        String floor = DungeonScore.floor == null ? "?" : DungeonScore.floor.name();
        if (client.player != null) client.player.sendSystemMessage(Component.literal(PREFIX + "§b" + score
                + " §ascore reached in §6" + DungeonScore.elapsedTime + " §8|| §e" + floor + "§8."));
    }

    // ---------------------------------------------------------------- room secrets

    private static void onActionBar(String text) {
        if (text == null) return;
        Matcher matcher = ROOM_SECRETS.matcher(text);
        if (!matcher.find()) return;
        roomFound = Integer.parseInt(matcher.group(1));
        roomMax = Integer.parseInt(matcher.group(2));
        roomSeen = System.currentTimeMillis();
    }

    private static String roomSecretsLine() {
        if (!DungeonScore.inClear() || roomFound < 0 || roomMax == 0) return null;
        // Hypixel stops showing the counter in rooms without secrets.
        if (System.currentTimeMillis() - roomSeen > 3000) return null;
        return roomSecretsText(roomFound, roomMax);
    }

    private static String roomSecretsText(int found, int max) {
        String color = found * 2 < max ? "§c" : found * 4 < max * 3 ? "§e" : "§a";
        return color + found + "§7/" + color + max;
    }

    // ---------------------------------------------------------------- full hud

    private static void paintFull(GuiGraphicsExtractor graphics, boolean preview) {
        if (!preview && (!DungeonScore.inDungeon() || (disableInBoss && DungeonScore.inBoss))) return;
        Font font = Minecraft.getInstance().font;
        int secrets = DungeonScore.secretsFound;
        int needed = DungeonScore.neededSecrets();

        StringBuilder secretText = new StringBuilder("§7Secrets: §b").append(secrets);
        if (includeRemaining) secretText.append("§7-§d").append(Math.max(0, needed - secrets));
        secretText.append("§7-§e").append(remainingSecrets != 0 || includeRemaining ? needed : Math.max(0, needed - secrets));
        secretText.append("§7-§c").append(DungeonScore.totalSecrets());

        String unknownText = deathDisplay == 0
                ? "§7Deaths: §c" + colorizeDeaths(DungeonScore.deaths)
                : "§7Unfound: §e" + Math.max(0, DungeonScore.totalSecrets() - DungeonScore.secretsFound);

        StringBuilder mimicText = new StringBuilder();
        if (DungeonScore.isFloor(6, 7)) mimicText.append(DungeonScore.mimicKilled ? "§a" : "§c").append("M §8| ");
        mimicText.append(DungeonScore.princeKilled ? "§a" : "§c").append("P §8| ");
        mimicText.append(DungeonScore.batKilled ? "§a" : "§c").append("B");

        String cryptText = "§7Crypts: " + colorizeCrypts(Math.min(DungeonScore.crypts, 5));
        String scoreText = "§7Score: " + colorizeScore(DungeonScore.score);

        if (background) graphics.fill(0, 0, fullWidth, FULL_HEIGHT, backgroundColor);
        int scoreWidth = font.width(scoreText);
        int cryptWidth = font.width(cryptText);
        int mimicWidth = font.width(mimicText.toString());
        graphics.text(font, Component.literal(secretText.toString()), 1, 0, 0xFFFFFFFF);
        graphics.text(font, Component.literal(scoreText), fullWidth - 1 - scoreWidth, 0, 0xFFFFFFFF);
        graphics.text(font, Component.literal(unknownText), 1, 10, 0xFFFFFFFF);
        int gapStart = 1 + font.width(unknownText);
        int gapEnd = fullWidth - 1 - cryptWidth;
        graphics.text(font, Component.literal(mimicText.toString()), gapStart + (gapEnd - gapStart - mimicWidth) / 2, 10, 0xFFFFFFFF);
        graphics.text(font, Component.literal(cryptText), gapEnd, 10, 0xFFFFFFFF);
    }

    private static String colorizeCrypts(int count) {
        return (count < 3 ? "§c" : count < 5 ? "§e" : "§a") + count;
    }

    private static String colorizeScore(int score) {
        return (score < 270 ? "§c" : score < 300 ? "§e" : "§a") + score;
    }

    private static String colorizeDeaths(int count) {
        int floor = DungeonScore.floor == null ? 0 : DungeonScore.floor.number;
        if (count == 0) return "§a0";
        if (count <= (floor < 6 ? 2 : 3)) return "§e" + count;
        if (count == (floor < 6 ? 3 : 4)) return "§c" + count;
        return "§4" + count;
    }

    // ---------------------------------------------------------------- blood portal

    /** The Watcher stands in the blood room; its rotation comes from the blue terracotta in one corner. */
    private static AABB findPortal(Minecraft client) {
        if (client.level == null) return null;
        Zombie watcher = null;
        for (Entity entity : client.level.entitiesForRendering()) {
            if (entity instanceof Zombie zombie && BloodCamp.isWatcher(zombie.getItemBySlot(EquipmentSlot.HEAD))) {
                watcher = zombie;
                break;
            }
        }
        if (watcher == null) return null;

        int tileX = (watcher.getBlockX() + 201) >> 5;
        int tileZ = (watcher.getBlockZ() + 201) >> 5;
        if (tileX < 0 || tileX > 5 || tileZ < 0 || tileZ > 5) return null;
        int centerX = tileX * 32 - 185;
        int centerZ = tileZ * 32 - 185;

        int highest = -1;
        for (int y = 140; y >= 12; y--) {
            var state = client.level.getBlockState(new BlockPos(centerX, y, centerZ));
            if (!state.isAir() && !state.is(Blocks.GOLD_BLOCK)) {
                highest = y;
                break;
            }
        }
        if (highest < 0) return null;

        // Rotation: NORTH (15, 15), SOUTH (-15, -15), WEST (15, -15), EAST (-15, 15).
        int[][] probes = {{15, 15}, {-15, -15}, {15, -15}, {-15, 15}};
        for (int rotation = 0; rotation < 4; rotation++) {
            BlockPos clay = new BlockPos(centerX + probes[rotation][0], highest, centerZ + probes[rotation][1]);
            if (client.level.getBlockState(clay).is(Blocks.DYED_TERRACOTTA.pick(net.minecraft.world.item.DyeColor.BLUE))) {
                BlockPos a = realCoords(new BlockPos(16, 69, 29), rotation, clay);
                BlockPos b = realCoords(new BlockPos(14, 69, 29), rotation, clay);
                return AABB.encapsulatingFullBlocks(a, b).inflate(0.0, 4.0, 0.0);
            }
        }
        return null;
    }

    private static BlockPos realCoords(BlockPos pos, int rotation, BlockPos clay) {
        BlockPos rotated = switch (rotation) {
            case 0 -> new BlockPos(-pos.getX(), pos.getY(), -pos.getZ());
            case 2 -> new BlockPos(-pos.getZ(), pos.getY(), pos.getX());
            case 3 -> new BlockPos(pos.getZ(), pos.getY(), -pos.getX());
            default -> pos;
        };
        return rotated.offset(clay.getX(), 0, clay.getZ());
    }

    public static void render() {
        if (!enabled || !highlightPortal || portal == null || !DungeonScore.inClear() || DungeonScore.score < 300) return;
        Gizmos.cuboid(portal, GizmoStyle.fill(0x8055FF55));
    }

    // ---------------------------------------------------------------- config

    static void load(JsonObject root) {
        if (!root.has("mapInfo") || !root.get("mapInfo").isJsonObject()) return;
        JsonObject o = root.getAsJsonObject("mapInfo");
        enabled = bool(o, "enabled", enabled);
        scoreAlert = bool(o, "scoreAlert", scoreAlert);
        highlightPortal = bool(o, "highlightPortal", highlightPortal);
        disableInBoss = bool(o, "disableInBoss", disableInBoss);
        includeRemaining = bool(o, "includeRemaining", includeRemaining);
        remainingSecrets = Math.clamp(integer(o, "remainingSecrets", remainingSecrets), 0, 1);
        fullWidth = Math.clamp(integer(o, "fullWidth", fullWidth), 140, 200);
        deathDisplay = Math.clamp(integer(o, "deathDisplay", deathDisplay), 0, 1);
        background = bool(o, "background", background);
        backgroundColor = integer(o, "backgroundColor", backgroundColor);
        DungeonScore.announceMimic = bool(o, "announceMimic", DungeonScore.announceMimic);
        DungeonScore.announcePrince = bool(o, "announcePrince", DungeonScore.announcePrince);
        DungeonScore.announceBat = bool(o, "announceBat", DungeonScore.announceBat);
        ROOM_SECRETS_HUD.load(o);
        FULL_HUD.load(o);
    }

    static void save(JsonObject root) {
        JsonObject o = new JsonObject();
        o.addProperty("enabled", enabled);
        o.addProperty("scoreAlert", scoreAlert);
        o.addProperty("highlightPortal", highlightPortal);
        o.addProperty("disableInBoss", disableInBoss);
        o.addProperty("includeRemaining", includeRemaining);
        o.addProperty("remainingSecrets", remainingSecrets);
        o.addProperty("fullWidth", fullWidth);
        o.addProperty("deathDisplay", deathDisplay);
        o.addProperty("background", background);
        o.addProperty("backgroundColor", backgroundColor);
        o.addProperty("announceMimic", DungeonScore.announceMimic);
        o.addProperty("announcePrince", DungeonScore.announcePrince);
        o.addProperty("announceBat", DungeonScore.announceBat);
        ROOM_SECRETS_HUD.save(o);
        FULL_HUD.save(o);
        root.add("mapInfo", o);
    }

    private static boolean bool(JsonObject o, String key, boolean fallback) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsBoolean() : fallback;
    }

    private static int integer(JsonObject o, String key, int fallback) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsInt() : fallback;
    }
}
