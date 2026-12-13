package net.livaddons.feature;

import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

/** Automatically holds the sprint key for you. */
public final class AutoSprint {
    public static boolean enabled;
    public static boolean disableInWater;

    private AutoSprint() {
    }

    public static void tick(Minecraft client) {
        if (!enabled) return;
        LocalPlayer player = client.player;
        if (player == null || client.gui.screen() != null) return;
        if (player.isSprinting()) return;
        if (disableInWater && player.isInWater()) return;
        client.options.keySprint.setDown(true);
    }

    static void load(JsonObject root) {
        if (!root.has("autoSprint") || !root.get("autoSprint").isJsonObject()) return;
        JsonObject o = root.getAsJsonObject("autoSprint");
        enabled = o.has("enabled") && o.get("enabled").getAsBoolean();
        disableInWater = o.has("disableInWater") && o.get("disableInWater").getAsBoolean();
    }

    static void save(JsonObject root) {
        JsonObject o = new JsonObject();
        o.addProperty("enabled", enabled);
        o.addProperty("disableInWater", disableInWater);
        root.add("autoSprint", o);
    }
}
