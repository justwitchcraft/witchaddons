package net.livaddons.gui.render;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.AddressMode;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.DynamicTexture;

import java.awt.Color;
import java.awt.Font;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;
import java.util.OptionalDouble;

/**
 * Draws text in the bundled Inter font. Each text run is rasterized once with AWT (grayscale
 * antialiasing, fractional metrics) at the current GUI scale and cached as a texture.
 * The y coordinate passed to {@link #draw} is the top of the capital letters.
 */
public final class SmoothText {
    private static final FontRenderContext METRICS = new FontRenderContext(null, true, true);
    private static final Font REGULAR = loadFont();
    private static final Font BOLD = REGULAR.deriveFont(Font.BOLD);
    private static final Map<Key, Entry> CACHE = new HashMap<>();
    private static GpuSampler sampler;
    private static long frame;

    private SmoothText() {}

    private static Font loadFont() {
        try (var stream = SmoothText.class.getResourceAsStream("/assets/livaddons/font/inter.ttf")) {
            if (stream == null) throw new IllegalStateException("Missing Inter font");
            return Font.createFont(Font.TRUETYPE_FONT, stream);
        } catch (Exception e) {
            throw new IllegalStateException("Cannot load Inter font", e);
        }
    }

    private static Font font(float size, boolean bold) {
        return (bold ? BOLD : REGULAR).deriveFont(size);
    }

    public static int width(String value, float size) {
        return width(value, size, false);
    }

    public static int width(String value, float size, boolean bold) {
        if (value.isEmpty()) return 0;
        return (int) Math.ceil(font(size, bold).getStringBounds(value, METRICS).getWidth());
    }

    /** Height of capital letters, useful for vertical centering. */
    public static int capHeight(float size) {
        return Math.round(size * 0.727f);
    }

    /** y for text of the given size centered inside a box starting at y with height h. */
    public static int centerY(int y, int h, float size) {
        return y + (h - capHeight(size)) / 2;
    }

    /** Call once per frame before drawing; evicts textures that have not been used recently. */
    public static void beginFrame() {
        frame++;
        if (CACHE.size() > 384) CACHE.entrySet().removeIf(item -> {
            if (item.getValue().used < frame - 2) {
                item.getValue().texture.close();
                return true;
            }
            return false;
        });
    }

    public static void draw(GuiGraphicsExtractor g, String value, int x, int y, float size, int color) {
        draw(g, value, x, y, size, color, false);
    }

    public static void draw(GuiGraphicsExtractor g, String value, int x, int y, float size, int color, boolean bold) {
        if (value.isEmpty()) return;
        if ((color >>> 24) == 0) color |= 0xFF000000;
        int scale = Math.max(1, (int) Math.ceil(Minecraft.getInstance().getWindow().getGuiScale()));
        Key key = new Key(value, size, color, scale, bold);
        Entry entry = CACHE.computeIfAbsent(key, SmoothText::create);
        entry.used = frame;
        g.blit(entry.texture.getTextureView(), sampler(), x - 2, y - 2,
                x - 2 + entry.width, y - 2 + entry.height, 0, 1, 0, 1);
    }

    public static void drawCentered(GuiGraphicsExtractor g, String value, int centerX, int y, float size,
                                    int color, boolean bold) {
        draw(g, value, centerX - width(value, size, bold) / 2, y, size, color, bold);
    }

    /** Shortens the value with an ellipsis so it fits in maxWidth. */
    public static String fit(String value, float size, int maxWidth) {
        if (width(value, size) <= maxWidth) return value;
        String cut = value;
        while (!cut.isEmpty() && width(cut + "…", size) > maxWidth) cut = cut.substring(0, cut.length() - 1);
        return cut.stripTrailing() + "…";
    }

    private static GpuSampler sampler() {
        if (sampler == null) sampler = RenderSystem.getDevice().createSampler(
                AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE,
                FilterMode.LINEAR, FilterMode.LINEAR, 1, OptionalDouble.empty());
        return sampler;
    }

    private static Entry create(Key key) {
        Font font = font(key.size, key.bold);
        int w = width(key.text, key.size, key.bold) + 4;
        int h = (int) Math.ceil(key.size) + 8;
        BufferedImage bitmap = new BufferedImage(w * key.scale, h * key.scale, BufferedImage.TYPE_INT_ARGB);
        var g = bitmap.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.scale(key.scale, key.scale);
        g.setFont(font);
        g.setColor(new Color(key.color, true));
        float capHeight = (float) -font.createGlyphVector(METRICS, "H").getVisualBounds().getY();
        g.drawString(key.text, 2, 2 + capHeight);
        g.dispose();
        NativeImage image = new NativeImage(bitmap.getWidth(), bitmap.getHeight(), false);
        for (int py = 0; py < bitmap.getHeight(); py++) {
            for (int px = 0; px < bitmap.getWidth(); px++) {
                int pixel = bitmap.getRGB(px, py);
                // Keep the RGB in transparent padding so linear filtering does not darken edges.
                image.setPixel(px, py, (pixel & 0xFF000000) | (key.color & 0xFFFFFF));
            }
        }
        return new Entry(new DynamicTexture(() -> "WitchAddons text", image), w, h);
    }

    public static void close() {
        CACHE.values().forEach(entry -> entry.texture.close());
        CACHE.clear();
        if (sampler != null) {
            sampler.close();
            sampler = null;
        }
    }

    private record Key(String text, float size, int color, int scale, boolean bold) {}

    private static final class Entry {
        final DynamicTexture texture;
        final int width;
        final int height;
        long used;

        Entry(DynamicTexture texture, int width, int height) {
            this.texture = texture;
            this.width = width;
            this.height = height;
        }
    }
}
