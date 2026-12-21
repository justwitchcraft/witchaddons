/*
 * Ported from Odin (https://github.com/odtheking/Odin),
 * Copyright (c) 2025, odtheking, BSD 3-Clause License.
 */
package net.livaddons.feature;

import com.google.gson.JsonObject;
import net.livaddons.feature.dungeon.DungeonScore;
import net.minecraft.client.renderer.blockentity.state.ChestRenderState;

/**
 * Announces Mimic, Prince and Bat kills in party chat and marks trapped chests on floors 6 and 7.
 * The kills themselves are detected by {@link DungeonScore}, so the score stays right with this module off.
 */
public final class Mimic {
    public static boolean enabled;
    public static boolean markTrappedChests = true;

    private Mimic() {
    }

    /** Tints trapped chests red until the Mimic, which hides in one of them, is killed. */
    public static int trappedChestTint(ChestRenderState state, int tint) {
        if (enabled && markTrappedChests && state.material == ChestRenderState.ChestMaterialType.TRAPPED
                && !DungeonScore.mimicKilled && DungeonScore.inClear() && DungeonScore.isFloor(6, 7)) return 0xFFFF5555;
        return tint;
    }

    static void load(JsonObject root) {
        if (!root.has("mimic") || !root.get("mimic").isJsonObject()) return;
        JsonObject o = root.getAsJsonObject("mimic");
        enabled = bool(o, "enabled", enabled);
        DungeonScore.announceMimic = bool(o, "mimicMessage", DungeonScore.announceMimic);
        DungeonScore.announcePrince = bool(o, "princeMessage", DungeonScore.announcePrince);
        DungeonScore.announceBat = bool(o, "batMessage", DungeonScore.announceBat);
        markTrappedChests = bool(o, "markTrappedChests", markTrappedChests);
    }

    static void save(JsonObject root) {
        JsonObject o = new JsonObject();
        o.addProperty("enabled", enabled);
        o.addProperty("mimicMessage", DungeonScore.announceMimic);
        o.addProperty("princeMessage", DungeonScore.announcePrince);
        o.addProperty("batMessage", DungeonScore.announceBat);
        o.addProperty("markTrappedChests", markTrappedChests);
        root.add("mimic", o);
    }

    private static boolean bool(JsonObject o, String key, boolean fallback) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsBoolean() : fallback;
    }
}
