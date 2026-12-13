package net.livaddons.feature;

import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

import java.util.Optional;
import java.util.Set;

/** Highlights salvageable dungeon gear in any container. */
public final class SalvageOverlay {
    public static boolean enabled;
    /** ARGB color for gear with less than 50% base stat boost. */
    public static int highlightColor = 0xA000FFFF;
    /** ARGB color for gear with exactly 50% base stat boost. */
    public static int base50Color = 0xA0FF0000;

    private static final Set<String> BLACKLIST = Set.of("ICE_SPRAY_WAND", "STARRED_ICE_SPRAY_WAND");
    private static final EquipmentSlot[] ARMOR = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    private SalvageOverlay() {
    }

    public static void renderSlot(GuiGraphicsExtractor graphics, Slot slot) {
        if (!enabled) return;
        ItemStack stack = slot.getItem();
        if (stack.isEmpty()) return;
        Player player = Minecraft.getInstance().player;
        if (player != null) {
            for (EquipmentSlot equipment : ARMOR) {
                if (player.getItemBySlot(equipment) == stack) return;
            }
        }
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        if (data == null) return;
        CompoundTag tag = data.copyTag();
        if (BLACKLIST.contains(tag.getStringOr("id", ""))) return;
        if (stack.getHoverName().getString().contains("✪")) return;
        Optional<Integer> boost = tag.getInt("baseStatBoostPercentage");
        if (boost.isEmpty()) return;
        int color = boost.get() == 50 ? base50Color : highlightColor;
        graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, color);
    }

    static void load(JsonObject root) {
        if (!root.has("salvageOverlay") || !root.get("salvageOverlay").isJsonObject()) return;
        JsonObject o = root.getAsJsonObject("salvageOverlay");
        enabled = o.has("enabled") && o.get("enabled").getAsBoolean();
        if (o.has("highlightColor")) highlightColor = o.get("highlightColor").getAsInt();
        if (o.has("base50Color")) base50Color = o.get("base50Color").getAsInt();
    }

    static void save(JsonObject root) {
        JsonObject o = new JsonObject();
        o.addProperty("enabled", enabled);
        o.addProperty("highlightColor", highlightColor);
        o.addProperty("base50Color", base50Color);
        root.add("salvageOverlay", o);
    }
}
