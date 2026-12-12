package net.livaddons.gui.clickgui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** Float-precision drawing helpers (ported from NoammAddons' Render2D, CC0). */
public final class Draw {
    private Draw() {}

    public static Font font() {
        return Minecraft.getInstance().font;
    }

    public static void rect(GuiGraphicsExtractor g, float x, float y, float w, float h, int color) {
        if (w <= 0 || h <= 0) return;
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(w, h);
        g.fill(0, 0, 1, 1, color);
        g.pose().popMatrix();
    }

    /** Gradient from top color to bottom color. */
    public static void verticalGradient(GuiGraphicsExtractor g, float x, float y, float w, float h, int top, int bottom) {
        if (w <= 0 || h <= 0) return;
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(w, h);
        g.fillGradient(0, 0, 1, 1, top, bottom);
        g.pose().popMatrix();
    }

    /** Gradient from left color to right color. */
    public static void horizontalGradient(GuiGraphicsExtractor g, float x, float y, float w, float h, int left, int right) {
        if (w <= 0 || h <= 0) return;
        g.pose().pushMatrix();
        g.pose().translate(x, y + h);
        g.pose().rotate((float) (-Math.PI / 2));
        g.pose().scale(h, w);
        g.fillGradient(0, 0, 1, 1, left, right);
        g.pose().popMatrix();
    }

    public static void border(GuiGraphicsExtractor g, float x, float y, float w, float h, int color) {
        rect(g, x, y, w, 1, color);
        rect(g, x, y + h - 1, w, 1, color);
        rect(g, x, y + 1, 1, h - 2, color);
        rect(g, x + w - 1, y + 1, 1, h - 2, color);
    }

    public static void line(GuiGraphicsExtractor g, float x1, float y1, float x2, float y2, int color) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float length = (float) Math.sqrt(dx * dx + dy * dy);
        if (length <= 0) return;
        g.pose().pushMatrix();
        g.pose().translate(x1, y1);
        g.pose().rotate((float) Math.atan2(dy, dx));
        rect(g, 0, -0.5f, length, 1, color);
        g.pose().popMatrix();
    }

    public static void text(GuiGraphicsExtractor g, String text, float x, float y, int color) {
        text(g, text, x, y, color, true);
    }

    public static void text(GuiGraphicsExtractor g, String text, float x, float y, int color, boolean shadow) {
        text(g, Component.literal(text).getVisualOrderText(), x, y, color, shadow);
    }

    public static void text(GuiGraphicsExtractor g, FormattedCharSequence text, float x, float y, int color,
                            boolean shadow) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.text(font(), text, 0, 0, color, shadow);
        g.pose().popMatrix();
    }

    public static void centered(GuiGraphicsExtractor g, String text, float centerX, float y, int color) {
        text(g, text, centerX - width(text) / 2f, y, color, true);
    }

    public static void centered(GuiGraphicsExtractor g, String text, float centerX, float y, int color, boolean shadow) {
        text(g, text, centerX - width(text) / 2f, y, color, shadow);
    }

    public static int width(String text) {
        return font().width(text);
    }

    public static void scissor(GuiGraphicsExtractor g, float x, float y, float w, float h) {
        g.enableScissor((int) x, (int) y, (int) x + (int) w, (int) y + (int) h);
    }
}
