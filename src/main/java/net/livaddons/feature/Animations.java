package net.livaddons.feature;

import com.google.gson.JsonObject;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.util.Set;

/** Allows you to modify your hand view-model. */
public final class Animations {
    public static final Set<String> TERMINATOR_IDS = Set.of("STARRED_TERMINATOR", "TERMINATOR");

    public static boolean enabled;

    public static double itemScale = 0.0;
    public static double x = 0.0;
    public static double y = 0.0;
    public static double z = 0.0;
    public static double rotationX = 0.0;
    public static double rotationY = 0.0;
    public static double rotationZ = 0.0;
    public static double swingX = 1.0;
    public static double swingY = 1.0;
    public static double swingZ = 1.0;
    public static boolean disableHandMove;
    public static boolean disableEquip;
    public static boolean disableSwingAnimation;
    public static boolean terminatorOnly;
    public static double swingSpeed = 0.0;
    public static boolean ignoreHaste;

    private Animations() {}

    public static void setEnabled(boolean value) {
        enabled = value;
        FeatureSettings.save();
    }

    /** Called after any setting changes. */
    public static void changed() {
        FeatureSettings.save();
    }

    public static void reset() {
        itemScale = 0.0;
        x = y = z = 0.0;
        rotationX = rotationY = rotationZ = 0.0;
        swingX = swingY = swingZ = 1.0;
        disableHandMove = false;
        disableEquip = false;
        disableSwingAnimation = false;
        terminatorOnly = false;
        swingSpeed = 0.0;
        ignoreHaste = false;
        FeatureSettings.save();
    }

    public static boolean isTerminator(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return false;
        return TERMINATOR_IDS.contains(data.copyTag().getStringOr("id", ""));
    }

    static void load(JsonObject root) {
        if (!root.has("animations") || !root.get("animations").isJsonObject()) return;
        JsonObject o = root.getAsJsonObject("animations");
        enabled = bool(o, "enabled", false);
        itemScale = num(o, "itemScale", 0.0);
        x = num(o, "x", 0.0);
        y = num(o, "y", 0.0);
        z = num(o, "z", 0.0);
        rotationX = num(o, "rotationX", 0.0);
        rotationY = num(o, "rotationY", 0.0);
        rotationZ = num(o, "rotationZ", 0.0);
        swingX = num(o, "swingX", 1.0);
        swingY = num(o, "swingY", 1.0);
        swingZ = num(o, "swingZ", 1.0);
        disableHandMove = bool(o, "disableHandMove", false);
        disableEquip = bool(o, "disableEquip", false);
        disableSwingAnimation = bool(o, "disableSwingAnimation", false);
        terminatorOnly = bool(o, "terminatorOnly", false);
        swingSpeed = num(o, "swingSpeed", 0.0);
        ignoreHaste = bool(o, "ignoreHaste", false);
    }

    static void save(JsonObject root) {
        JsonObject o = new JsonObject();
        o.addProperty("enabled", enabled);
        o.addProperty("itemScale", itemScale);
        o.addProperty("x", x);
        o.addProperty("y", y);
        o.addProperty("z", z);
        o.addProperty("rotationX", rotationX);
        o.addProperty("rotationY", rotationY);
        o.addProperty("rotationZ", rotationZ);
        o.addProperty("swingX", swingX);
        o.addProperty("swingY", swingY);
        o.addProperty("swingZ", swingZ);
        o.addProperty("disableHandMove", disableHandMove);
        o.addProperty("disableEquip", disableEquip);
        o.addProperty("disableSwingAnimation", disableSwingAnimation);
        o.addProperty("terminatorOnly", terminatorOnly);
        o.addProperty("swingSpeed", swingSpeed);
        o.addProperty("ignoreHaste", ignoreHaste);
        root.add("animations", o);
    }

    private static boolean bool(JsonObject o, String key, boolean fallback) {
        return o.has(key) ? o.get(key).getAsBoolean() : fallback;
    }

    private static double num(JsonObject o, String key, double fallback) {
        return o.has(key) ? o.get(key).getAsDouble() : fallback;
    }
}
