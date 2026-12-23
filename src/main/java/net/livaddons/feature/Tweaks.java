package net.livaddons.feature;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.livaddons.util.HypixelUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** Small quality of life tweaks (ported from NoammAddons' Tweaks, GPL-3.0). */
public final class Tweaks {
    public static boolean enabled;
    public static boolean hideRecipeBook;
    public static boolean closeRecipeBook;
    public static boolean hideItemCooldowns;
    public static boolean hideHotbarTooltips;
    public static boolean legacyHeldSkull;
    public static boolean noAotvPaths;

    private Tweaks() {
    }

    public static boolean shouldHideRecipeBook() {
        return enabled && hideRecipeBook;
    }

    public static boolean shouldCloseRecipeBook() {
        return shouldHideRecipeBook() && closeRecipeBook;
    }

    public static boolean shouldHideHotbarTooltips() {
        return enabled && hideHotbarTooltips;
    }

    public static boolean shouldHideItemCooldownOverlay() {
        return enabled && hideItemCooldowns && inSkyblock();
    }

    public static boolean shouldPreventAotvPaths(ItemStack stack) {
        return enabled && noAotvPaths && inSkyblock() && "ASPECT_OF_THE_VOID".equals(skyblockId(stack));
    }

    /** Gives a player head held in first person its 1.8 size, position and rotation. */
    public static void transformHead(PoseStack poseStack, boolean leftHand) {
        poseStack.translate(0f, 0.11f, 0f);
        poseStack.mulPose(Axis.YP.rotationDegrees(leftHand ? -225f : 225f));
        poseStack.scale(0.44f, 0.44f, 0.44f);
    }

    private static boolean inSkyblock() {
        Minecraft client = Minecraft.getInstance();
        return client.level != null && HypixelUtil.isOnHypixel()
                && client.level.getScoreboard().getObjective("SBScoreboard") != null;
    }

    private static String skyblockId(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? "" : data.copyTag().getStringOr("id", "");
    }

    static void load(JsonObject root) {
        if (!root.has("tweaks") || !root.get("tweaks").isJsonObject()) return;
        JsonObject o = root.getAsJsonObject("tweaks");
        enabled = bool(o, "enabled");
        hideRecipeBook = bool(o, "hideRecipeBook");
        closeRecipeBook = bool(o, "closeRecipeBook");
        hideItemCooldowns = bool(o, "hideItemCooldowns");
        hideHotbarTooltips = bool(o, "hideHotbarTooltips");
        legacyHeldSkull = bool(o, "legacyHeldSkull");
        noAotvPaths = bool(o, "noAotvPaths");
    }

    static void save(JsonObject root) {
        JsonObject o = new JsonObject();
        o.addProperty("enabled", enabled);
        o.addProperty("hideRecipeBook", hideRecipeBook);
        o.addProperty("closeRecipeBook", closeRecipeBook);
        o.addProperty("hideItemCooldowns", hideItemCooldowns);
        o.addProperty("hideHotbarTooltips", hideHotbarTooltips);
        o.addProperty("legacyHeldSkull", legacyHeldSkull);
        o.addProperty("noAotvPaths", noAotvPaths);
        root.add("tweaks", o);
    }

    private static boolean bool(JsonObject o, String key) {
        return o.has(key) && o.get(key).getAsBoolean();
    }
}
