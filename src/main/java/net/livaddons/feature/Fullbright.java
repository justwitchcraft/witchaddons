package net.livaddons.feature;

import com.google.gson.JsonObject;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.state.LightmapRenderState;

/** Lights up everything as if you had Night Vision and maximum brightness, without the potion. */
public final class Fullbright {
    public static boolean enabled;
    public static boolean removeDarkness = true;

    private Fullbright() {
    }

    /** Called before the lightmap is redrawn. */
    public static void apply(LightmapRenderState state) {
        if (!enabled) return;
        state.needsUpdate = true;
        state.nightVisionEffectIntensity = 1f;
        state.nightVisionColor = LightmapRenderStateExtractor.WHITE;
        state.brightness = 1f;
        if (removeDarkness) {
            state.darknessEffectScale = 0f;
            state.bossOverlayWorldDarkening = 0f;
        }
    }

    static void load(JsonObject root) {
        if (!root.has("fullbright") || !root.get("fullbright").isJsonObject()) return;
        JsonObject o = root.getAsJsonObject("fullbright");
        if (o.has("enabled")) enabled = o.get("enabled").getAsBoolean();
        if (o.has("removeDarkness")) removeDarkness = o.get("removeDarkness").getAsBoolean();
    }

    static void save(JsonObject root) {
        JsonObject o = new JsonObject();
        o.addProperty("enabled", enabled);
        o.addProperty("removeDarkness", removeDarkness);
        root.add("fullbright", o);
    }
}
