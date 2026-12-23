package net.livaddons.feature;

import com.google.gson.JsonObject;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.util.List;
import java.util.Optional;

/** Adds a "Quality Bonus" line to dungeon item tooltips (ported from NoammAddons' Item Quality). */
public final class ItemQuality {
    public static boolean enabled;

    private ItemQuality() {
    }

    /** Appends the quality line to {@code lore} if the stack is a dungeon item with a base stat boost. */
    public static void addTooltip(ItemStack stack, List<Component> lore) {
        if (!enabled || stack.isEmpty()) return;
        CustomData customData = stack.get(DataComponents.CUSTOM_DATA);
        if (customData == null) return;
        CompoundTag data = customData.copyTag();
        Optional<Integer> boostOpt = data.getInt("baseStatBoostPercentage");
        if (boostOpt.isEmpty() || boostOpt.get() <= 0) return;
        int boost = boostOpt.get();
        String req = data.getStringOr("dungeon_skill_req", "");
        Optional<Integer> tier = data.getInt("item_tier");

        String floor = null;
        if (tier.isPresent()) {
            int t = tier.get();
            if (req.isEmpty()) {
                floor = t > 0 ? "§aE" : "§bF" + t;
            } else {
                String[] parts = req.split(":", 2);
                String dungeon = parts[0];
                int levelReq = 0;
                if (parts.length > 1) {
                    try {
                        levelReq = Integer.parseInt(parts[1]);
                    } catch (NumberFormatException ignored) {
                    }
                }
                if (dungeon.equals("CATACOMBS")) {
                    floor = levelReq - t > 19 ? "§4M" + (t - 3) : "§aF" + t;
                } else {
                    floor = "§b" + dungeon + " " + t;
                }
            }
        }

        String color = boost <= 17 ? "§c" : boost <= 33 ? "§e" : boost <= 49 ? "§a" : "§b";
        String str = "§6Quality Bonus: " + color + "+" + boost + "%";
        if (floor != null) str += " §7(" + floor + "§7)";
        lore.add(Component.literal(str));
    }

    static void load(JsonObject root) {
        if (!root.has("itemQuality") || !root.get("itemQuality").isJsonObject()) return;
        enabled = root.getAsJsonObject("itemQuality").has("enabled")
                && root.getAsJsonObject("itemQuality").get("enabled").getAsBoolean();
    }

    static void save(JsonObject root) {
        JsonObject o = new JsonObject();
        o.addProperty("enabled", enabled);
        root.add("itemQuality", o);
    }
}
