package net.livaddons.gui.clickgui;

import net.livaddons.feature.FeatureSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

/** Shared ClickGUI look (ported from NoammAddons' Style, CC0). */
public final class Style {
    public static final int SETTING_BG = argb(10, 10, 10, 100);
    public static final int SLIDER_BG = argb(40, 40, 40, 200);
    public static final int WHITE = 0xFFFFFFFF;
    public static final int GRAY = 0xFF808080;

    private Style() {}

    public static int accent() {
        return 0xFF000000 | FeatureSettings.guiAccent();
    }

    public static int accentTrans() {
        return withAlpha(accent(), 120);
    }

    public static void background(GuiGraphicsExtractor g, float x, float y, float w, float h) {
        Draw.rect(g, x, y, w, h, SETTING_BG);
    }

    public static void hoverBar(GuiGraphicsExtractor g, float x, float y, float height, float anim) {
        if (anim <= 0.01f) return;
        float barH = (height - 6f) * anim;
        float barY = y + height / 2f - barH / 2f;
        Draw.rect(g, x, barY, 1.5f, barH, withAlpha(accent(), (int) (200 * anim)));
    }

    public static void nudgedText(GuiGraphicsExtractor g, String text, float x, float y, float anim) {
        Draw.text(g, text, x + 2f * anim, y, WHITE);
    }

    public static void slider(GuiGraphicsExtractor g, float x, float y, float w, float progress, int color) {
        float knob = 4f;
        float h = 2.5f;
        Draw.rect(g, x, y, w, h, SLIDER_BG);
        Draw.rect(g, x, y, w * progress, h, color);
        Draw.rect(g, x + w * progress - knob / 2f, y + h / 2f - knob / 2f, knob, knob, WHITE);
    }

    public static void click(float pitch) {
        try {
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), pitch, 0.25f));
        } catch (Exception ignored) {
        }
    }

    public static int argb(int r, int g, int b, int a) {
        return (a & 255) << 24 | (r & 255) << 16 | (g & 255) << 8 | (b & 255);
    }

    public static int withAlpha(int color, int alpha) {
        return Math.max(0, Math.min(255, alpha)) << 24 | (color & 0xFFFFFF);
    }

    public static int lerp(int from, int to, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int a = Math.round(((from >>> 24) & 255) + (((to >>> 24) & 255) - ((from >>> 24) & 255)) * t);
        int r = Math.round(((from >> 16) & 255) + (((to >> 16) & 255) - ((from >> 16) & 255)) * t);
        int gr = Math.round(((from >> 8) & 255) + (((to >> 8) & 255) - ((from >> 8) & 255)) * t);
        int b = Math.round((from & 255) + ((to & 255) - (from & 255)) * t);
        return a << 24 | r << 16 | gr << 8 | b;
    }
}
