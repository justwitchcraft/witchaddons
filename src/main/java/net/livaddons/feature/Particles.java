package net.livaddons.feature;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Lets you turn off any particle type, plus block break and block crack effects. */
public final class Particles {
    /** Pseudo ids for block effects that do not go through a particle type. */
    public static final String BLOCK_BREAK = "witchaddons:block_break";
    public static final String BLOCK_CRACK = "witchaddons:block_crack";

    public static boolean enabled;
    public static boolean hideAll;
    /** Ids of particle types that are hidden. */
    public static final Set<String> HIDDEN = new HashSet<>();

    private Particles() {
    }

    /** Every particle id shown in the settings, block effects first, then the registry sorted by name. */
    public static List<String> allIds() {
        List<String> ids = new ArrayList<>();
        for (Identifier id : BuiltInRegistries.PARTICLE_TYPE.keySet()) ids.add(id.toString());
        ids.sort(String::compareTo);
        ids.add(0, BLOCK_CRACK);
        ids.add(0, BLOCK_BREAK);
        return ids;
    }

    public static String displayName(String id) {
        String path = id.substring(id.indexOf(':') + 1);
        StringBuilder out = new StringBuilder();
        for (String word : path.split("_")) {
            if (word.isEmpty()) continue;
            if (!out.isEmpty()) out.append(' ');
            out.append(word.substring(0, 1).toUpperCase(Locale.ROOT)).append(word.substring(1));
        }
        String namespace = id.substring(0, Math.max(0, id.indexOf(':')));
        if (!namespace.equals("minecraft") && !namespace.equals("witchaddons")) out.append(" (").append(namespace).append(')');
        return out.toString();
    }

    public static boolean isHidden(String id) {
        return enabled && (hideAll || HIDDEN.contains(id));
    }

    public static boolean isHidden(ParticleType<?> type) {
        if (!enabled) return false;
        if (hideAll) return true;
        Identifier id = BuiltInRegistries.PARTICLE_TYPE.getKey(type);
        return id != null && HIDDEN.contains(id.toString());
    }

    static void load(JsonObject root) {
        if (!root.has("particles") || !root.get("particles").isJsonObject()) return;
        JsonObject o = root.getAsJsonObject("particles");
        enabled = o.has("enabled") && o.get("enabled").getAsBoolean();
        hideAll = o.has("hideAll") && o.get("hideAll").getAsBoolean();
        HIDDEN.clear();
        if (o.has("hidden") && o.get("hidden").isJsonArray()) {
            for (JsonElement e : o.getAsJsonArray("hidden")) HIDDEN.add(e.getAsString());
        }
    }

    static void save(JsonObject root) {
        JsonObject o = new JsonObject();
        o.addProperty("enabled", enabled);
        o.addProperty("hideAll", hideAll);
        JsonArray hidden = new JsonArray();
        HIDDEN.stream().sorted().forEach(hidden::add);
        o.add("hidden", hidden);
        root.add("particles", o);
    }
}
