package net.livaddons.feature;

import com.google.gson.JsonObject;
import net.livaddons.feature.dungeon.DungeonTeam;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LightningBolt;

/** Hides lightning bolts and their sky flash while in a dungeon. */
public final class HideLightnings {
    public static boolean enabled;

    private HideLightnings() {
    }

    public static boolean active() {
        return enabled && DungeonTeam.inDungeon();
    }

    public static boolean shouldHide(Entity entity) {
        return entity instanceof LightningBolt && active();
    }

    static void load(JsonObject root) {
        enabled = root.has("hideLightnings") && root.get("hideLightnings").getAsBoolean();
    }

    static void save(JsonObject root) {
        root.addProperty("hideLightnings", enabled);
    }
}
