package net.livaddons.feature;

import com.google.gson.JsonObject;

import java.time.LocalTime;

/** Changes the world time that the sky and fog are rendered with. */
public final class TimeChanger {
    public static final String[] MODES = {"Day", "Noon", "Sunset", "Night", "Midnight", "Sunrise", "Real Time", "Custom"};
    private static final long[] TIME_VALUES = {1000L, 6000L, 12000L, 13000L, 18000L, 23000L};

    public static boolean enabled;
    public static int mode;
    public static int customTime = 6000;

    /** True while the sky or fog color is being computed, so only those use the changed time. */
    public static boolean extractingSky;

    private TimeChanger() {
    }

    public static long getTime() {
        if (mode == 6) {
            LocalTime now = LocalTime.now();
            return Math.floorMod(now.getHour() * 1000L + (long) (now.getMinute() * 16.66) - 6000, 24000L);
        }
        if (mode == 7) return customTime;
        return TIME_VALUES[Math.max(0, Math.min(TIME_VALUES.length - 1, mode))];
    }

    static void load(JsonObject root) {
        if (!root.has("timeChanger") || !root.get("timeChanger").isJsonObject()) return;
        JsonObject o = root.getAsJsonObject("timeChanger");
        enabled = o.has("enabled") && o.get("enabled").getAsBoolean();
        if (o.has("mode")) mode = Math.max(0, Math.min(MODES.length - 1, o.get("mode").getAsInt()));
        if (o.has("customTime")) customTime = Math.max(0, Math.min(23999, o.get("customTime").getAsInt()));
    }

    static void save(JsonObject root) {
        JsonObject o = new JsonObject();
        o.addProperty("enabled", enabled);
        o.addProperty("mode", mode);
        o.addProperty("customTime", customTime);
        root.add("timeChanger", o);
    }
}
