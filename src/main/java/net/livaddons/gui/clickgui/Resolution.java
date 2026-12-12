package net.livaddons.gui.clickgui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Draws the ClickGUI in a fixed 960x540 reference space (ported from NoammAddons, CC0). */
public final class Resolution {
    private static final float REFERENCE_WIDTH = 960f;
    private static final float REFERENCE_HEIGHT = 540f;

    public static float scale = 1f;
    public static float width = 960f;
    public static float height = 540f;

    private Resolution() {}

    public static void refresh() {
        var window = Minecraft.getInstance().getWindow();
        float guiWidth = window.getGuiScaledWidth();
        float guiHeight = window.getGuiScaledHeight();
        scale = Math.min(guiWidth / REFERENCE_WIDTH, guiHeight / REFERENCE_HEIGHT);
        width = guiWidth / scale;
        height = guiHeight / scale;
    }

    public static void push(GuiGraphicsExtractor g) {
        refresh();
        g.pose().pushMatrix();
        g.pose().scale(scale, scale);
    }

    public static void pop(GuiGraphicsExtractor g) {
        g.pose().popMatrix();
    }

    public static int mouse(double vanilla) {
        return (int) (vanilla / scale);
    }
}
