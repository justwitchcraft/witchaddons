package net.livaddons.feature;

import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.livaddons.feature.dungeon.DungeonTeam;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Highlights wither and blood doors and keys in dungeons.
 * Ported from Odin (https://github.com/odtheking/Odin), Copyright (c) 2025, odtheking, BSD 3-Clause License.
 */
public final class DoorHighlight {
    public static boolean enabled;
    public static boolean announceKeySpawn = true;
    public static int doorColor = 0xCCFF5555;
    public static int openableColor = 0xCC55FF55;
    public static int witherColor = 0xCC000000;
    public static int bloodColor = 0xCCFF5555;

    private enum DoorType { WITHER, BLOOD }

    private static final Pattern WITHER_KEY_OBTAIN = Pattern.compile("^(\\[[^]]*?])? ?(\\w{1,16}) has obtained Wither Key!?$");
    private static final Pattern WITHER_KEY_PICKED_UP = Pattern.compile("^A Wither Key was picked up!$");
    private static final Pattern WITHER_DOOR_OPEN = Pattern.compile("^(\\[[^]]*?])? ?(\\w{1,16}) opened a WITHER door!$");
    private static final Pattern BLOOD_KEY_OBTAIN = Pattern.compile("^(\\[[^]]*?])? ?(\\w{1,16}) has obtained Blood Key!$");
    private static final Pattern BLOOD_KEY_PICKED_UP = Pattern.compile("^A Blood Key was picked up!$");
    private static final Pattern BLOOD_DOOR_OPEN = Pattern.compile("^The BLOOD DOOR has been opened!$");

    /** Door center (x, z) packed into a long, mapped to its type. */
    private static final Map<Long, DoorType> DOORS = new HashMap<>();
    private static final Set<Integer> ANNOUNCED_KEYS = new HashSet<>();
    private static ClientLevel lastLevel;
    private static int witherKeys;
    private static boolean bloodKey;
    private static boolean bloodOpened;
    private static int tickCounter;

    private DoorHighlight() {
    }

    public static void init() {
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (overlay || !enabled || !DungeonTeam.inDungeon()) return;
            String text = ChatFormatting.stripFormatting(message.getString());
            if (text == null) return;
            text = text.trim();
            if (WITHER_KEY_OBTAIN.matcher(text).matches() || WITHER_KEY_PICKED_UP.matcher(text).matches()) {
                witherKeys++;
            } else if (WITHER_DOOR_OPEN.matcher(text).matches()) {
                witherKeys = Math.max(0, witherKeys - 1);
            } else if (BLOOD_KEY_OBTAIN.matcher(text).matches() || BLOOD_KEY_PICKED_UP.matcher(text).matches()) {
                bloodKey = true;
            } else if (BLOOD_DOOR_OPEN.matcher(text).matches()) {
                bloodKey = false;
                bloodOpened = true;
            }
        });
    }

    public static void tick(Minecraft client) {
        if (client.level != lastLevel) {
            lastLevel = client.level;
            DOORS.clear();
            ANNOUNCED_KEYS.clear();
            witherKeys = 0;
            bloodKey = false;
            bloodOpened = false;
        }
        if (!enabled || client.level == null || !DungeonTeam.inDungeon()) return;
        if (++tickCounter % 10 != 0) return;
        scanDoors(client.level);
    }

    /** Doors sit between the 6x6 grid of 31-block rooms that starts at -200, -200. */
    private static void scanDoors(ClientLevel level) {
        for (int i = 0; i < 6; i++) {
            for (int j = 0; j < 6; j++) {
                int roomX = -185 + i * 32;
                int roomZ = -185 + j * 32;
                if (i < 5) checkDoor(level, roomX + 16, roomZ);
                if (j < 5) checkDoor(level, roomX, roomZ + 16);
            }
        }
    }

    private static void checkDoor(ClientLevel level, int x, int z) {
        LevelChunk chunk = level.getChunkSource().getChunk(x >> 4, z >> 4, ChunkStatus.FULL, false);
        if (chunk == null) return;
        BlockState state = chunk.getBlockState(new BlockPos(x, 69, z));
        long key = ((long) x << 32) | (z & 0xFFFFFFFFL);
        if (state.is(Blocks.COAL_BLOCK)) DOORS.put(key, DoorType.WITHER);
        else if (state.is(Blocks.DYED_TERRACOTTA.red())) DOORS.put(key, DoorType.BLOOD);
        else DOORS.remove(key);
    }

    public static List<RenderBox> collectBoxes(Minecraft client) {
        if (!enabled || client.level == null || !DungeonTeam.inDungeon()) return List.of();
        List<RenderBox> boxes = new ArrayList<>();

        for (Map.Entry<Long, DoorType> entry : DOORS.entrySet()) {
            DoorType type = entry.getValue();
            if (type == DoorType.BLOOD && bloodOpened) continue;
            int x = (int) (entry.getKey() >> 32);
            int z = (int) (long) entry.getKey();
            AABB box = new AABB(x - 1.0, 69.0, z - 1.0, x + 2.0, 73.0, z + 2.0);
            boolean openable = type == DoorType.WITHER ? witherKeys > 0 : bloodKey;
            boxes.add(new RenderBox(box, openable ? openableColor : doorColor, RenderBox.Style.FILLED_OUTLINE, true));
        }

        for (Entity entity : client.level.entitiesForRendering()) {
            if (!(entity instanceof ArmorStand) || !entity.isAlive()) continue;
            String name = ChatFormatting.stripFormatting(entity.getName().getString());
            boolean wither = "Wither Key".equals(name);
            if (!wither && !"Blood Key".equals(name)) continue;
            if (announceKeySpawn && ANNOUNCED_KEYS.add(entity.getId())) announce(client, wither);
            AABB box = AABB.unitCubeFromLowerCorner(entity.position().add(-0.5, 1.0, -0.5));
            boxes.add(new RenderBox(box, wither ? witherColor : bloodColor, RenderBox.Style.FILLED_OUTLINE, false));
        }
        return boxes;
    }

    private static void announce(Minecraft client, boolean wither) {
        if (client.player == null) return;
        String text = wither ? "§8Wither Key§7 spawned!" : "§cBlood Key§7 spawned!";
        client.player.sendSystemMessage(Component.literal(text));
        client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), 1.0f));
    }

    static void load(JsonObject root) {
        if (!root.has("doorHighlight") || !root.get("doorHighlight").isJsonObject()) return;
        JsonObject o = root.getAsJsonObject("doorHighlight");
        enabled = o.has("enabled") && o.get("enabled").getAsBoolean();
        if (o.has("announceKeySpawn")) announceKeySpawn = o.get("announceKeySpawn").getAsBoolean();
        if (o.has("doorColor")) doorColor = o.get("doorColor").getAsInt();
        if (o.has("openableColor")) openableColor = o.get("openableColor").getAsInt();
        if (o.has("witherColor")) witherColor = o.get("witherColor").getAsInt();
        if (o.has("bloodColor")) bloodColor = o.get("bloodColor").getAsInt();
    }

    static void save(JsonObject root) {
        JsonObject o = new JsonObject();
        o.addProperty("enabled", enabled);
        o.addProperty("announceKeySpawn", announceKeySpawn);
        o.addProperty("doorColor", doorColor);
        o.addProperty("openableColor", openableColor);
        o.addProperty("witherColor", witherColor);
        o.addProperty("bloodColor", bloodColor);
        root.add("doorHighlight", o);
    }
}
