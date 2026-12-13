/*
 * Ported from Skyblocker (https://github.com/SkyblockerMod/Skyblocker),
 * licensed under the GNU Lesser General Public License v3.0. This file is distributed under the same license.
 */
package net.livaddons.feature.device;

import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.livaddons.feature.FeatureSettings;
import net.livaddons.feature.dungeon.DungeonTeam;
import net.minecraft.ChatFormatting;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Shared state for the Floor 7 device solvers: Maxor boss detection, block updates and render output. */
public final class Devices {
    private static final String MAXOR_MESSAGE = "[BOSS] Maxor: WELL! WELL! WELL! LOOK WHO'S HERE!";
    private static final Pattern TEAM_SCORE_PATTERN = Pattern.compile(" +Team Score: [0-9]+ \\([A-z+]+\\)");

    public static boolean solveSimonSays = true;
    public static boolean solveLightsOn = true;
    public static boolean solveArrowAlign = true;
    public static boolean solveTargetPractice = true;

    private static boolean inMaxorBoss;

    /** A box to draw. Alpha values are 0-1, like Skyblocker's render calls. */
    public record Box(AABB box, int rgb, float alpha, boolean filled, boolean outlined, float lineWidth, boolean throughWalls) {}

    public record Text(Vec3 position, String text, int color) {}

    private Devices() {
    }

    public static void init() {
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> inMaxorBoss = false);
        ClientReceiveMessageEvents.GAME.register((component, overlay) -> {
            if (overlay) return;
            String message = ChatFormatting.stripFormatting(component.getString());
            if (message == null) return;
            if (TEAM_SCORE_PATTERN.matcher(message).matches()) inMaxorBoss = false;
            if (!inMaxorBoss && message.equals(MAXOR_MESSAGE)) inMaxorBoss = true;
        });
        SimonSays.init();
        ArrowAlign.init();
        TargetPractice.init();
    }

    static boolean inBoss() {
        return FeatureSettings.deviceSolverEnabled() && DungeonTeam.inDungeon() && inMaxorBoss;
    }

    public static void onBlockStateUpdate(BlockPos pos, BlockState oldState, BlockState newState) {
        SimonSays.onBlockUpdate(pos, oldState, newState);
        TargetPractice.onBlockStateUpdate(pos, oldState, newState);
    }

    public static void load(com.google.gson.JsonObject root) {
        if (!root.has("devices") || !root.get("devices").isJsonObject()) return;
        com.google.gson.JsonObject o = root.getAsJsonObject("devices");
        solveSimonSays = bool(o, "simonSays", solveSimonSays);
        solveLightsOn = bool(o, "lightsOn", solveLightsOn);
        solveArrowAlign = bool(o, "arrowAlign", solveArrowAlign);
        solveTargetPractice = bool(o, "targetPractice", solveTargetPractice);
    }

    public static void save(com.google.gson.JsonObject root) {
        com.google.gson.JsonObject o = new com.google.gson.JsonObject();
        o.addProperty("simonSays", solveSimonSays);
        o.addProperty("lightsOn", solveLightsOn);
        o.addProperty("arrowAlign", solveArrowAlign);
        o.addProperty("targetPractice", solveTargetPractice);
        root.add("devices", o);
    }

    private static boolean bool(com.google.gson.JsonObject o, String key, boolean fallback) {
        return o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsBoolean() : fallback;
    }

    static AABB getBlockBoundingBox(ClientLevel world, BlockState state, BlockPos pos) {
        VoxelShape shape = state.getShape(world, pos).singleEncompassing();
        return shape.isEmpty() ? null : shape.bounds().move(pos);
    }

    public static List<Box> collectBoxes() {
        List<Box> boxes = new ArrayList<>();
        SimonSays.extractRendering(boxes);
        LightsOn.extractRendering(boxes);
        TargetPractice.extractRendering(boxes);
        return boxes;
    }

    public static List<Text> collectTexts() {
        List<Text> texts = new ArrayList<>();
        ArrowAlign.extractRendering(texts);
        return texts;
    }

    // ---- OkLab colour interpolation (Skyblocker ColorUtils / OkLabColor) ----

    static int interpolate(int firstColor, int secondColor, double percentage) {
        float progress = (float) percentage;
        float r1 = ((firstColor >> 16) & 0xFF) / 255f, g1 = ((firstColor >> 8) & 0xFF) / 255f, b1 = (firstColor & 0xFF) / 255f;
        float r2 = ((secondColor >> 16) & 0xFF) / 255f, g2 = ((secondColor >> 8) & 0xFF) / 255f, b2 = (secondColor & 0xFF) / 255f;

        float[] lab1 = linearSRGB2OkLab(linearize(r1), linearize(g1), linearize(b1));
        float[] lab2 = linearSRGB2OkLab(linearize(r2), linearize(g2), linearize(b2));

        float L = Math.fma(progress, (lab2[0] - lab1[0]), lab1[0]);
        float A = Math.fma(progress, (lab2[1] - lab1[1]), lab1[1]);
        float B = Math.fma(progress, (lab2[2] - lab1[2]), lab1[2]);

        float[] rgb = okLab2LinearSRGB(L, A, B);
        int r = Math.round(Math.clamp(delinearize(rgb[0]) * 255f, 0, 255));
        int g = Math.round(Math.clamp(delinearize(rgb[1]) * 255f, 0, 255));
        int b = Math.round(Math.clamp(delinearize(rgb[2]) * 255f, 0, 255));
        return (r << 16) | (g << 8) | b;
    }

    private static float[] linearSRGB2OkLab(float r, float g, float b) {
        float l = Math.fma(0.4122214708f, r, Math.fma(0.5363325363f, g, 0.0514459929f * b));
        float m = Math.fma(0.2119034982f, r, Math.fma(0.6806995451f, g, 0.1073969566f * b));
        float s = Math.fma(0.0883024619f, r, Math.fma(0.2817188376f, g, 0.6299787005f * b));

        float l_ = (float) Math.cbrt(l);
        float m_ = (float) Math.cbrt(m);
        float s_ = (float) Math.cbrt(s);

        float L = Math.fma(0.2104542553f, l_, Math.fma(+0.7936177850f, m_, -0.0040720468f * s_));
        float A = Math.fma(1.9779984951f, l_, Math.fma(-2.4285922050f, m_, +0.4505937099f * s_));
        float B = Math.fma(0.0259040371f, l_, Math.fma(+0.7827717662f, m_, -0.8086757660f * s_));
        return new float[]{L, A, B};
    }

    private static float[] okLab2LinearSRGB(float L, float A, float B) {
        float l_ = L + 0.3963377774f * A + 0.2158037573f * B;
        float m_ = L - 0.1055613458f * A - 0.0638541728f * B;
        float s_ = L - 0.0894841775f * A - 1.2914855480f * B;

        float l = l_ * l_ * l_;
        float m = m_ * m_ * m_;
        float s = s_ * s_ * s_;

        float r = Math.fma(+4.0767416621f, l, Math.fma(-3.3077115913f, m, +0.2309699292f * s));
        float g = Math.fma(-1.2684380046f, l, Math.fma(+2.6097574011f, m, -0.3413193965f * s));
        float b = Math.fma(-0.0041960863f, l, Math.fma(-0.7034186147f, m, +1.7076147010f * s));
        return new float[]{r, g, b};
    }

    private static float linearize(float channel) {
        return channel <= 0.04045f ? channel / 12.92f : (float) Math.pow((channel + 0.055f) / 1.055f, 2.4f);
    }

    private static float delinearize(float channel) {
        return channel <= 0.0031308f ? channel * 12.92f : Math.fma(1.055f, (float) Math.pow(channel, 1.0f / 2.4f), -0.055f);
    }
}
