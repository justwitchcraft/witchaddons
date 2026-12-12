package net.livaddons.gui.render;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.AddressMode;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuSampler;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.DynamicTexture;

import java.util.HashMap;
import java.util.Map;
import java.util.OptionalDouble;

/**
 * Antialiased rounded rectangles. The body is plain fills; the four corners come from a cached,
 * 8x supersampled circle texture sampled linearly, so edges stay smooth at every GUI scale.
 */
public final class SmoothRoundedRect {
    private static final int SUPERSAMPLE = 8;
    private static final Map<Key, DynamicTexture> CORNERS = new HashMap<>();
    private static GpuSampler linearSampler;

    private SmoothRoundedRect() {}

    public static void draw(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int radius, int color) {
        if (width <= 0 || height <= 0) return;
        radius = Math.max(0, Math.min(radius, Math.min(width, height) / 2));
        if (radius == 0) {
            graphics.fill(x, y, x + width, y + height, color);
            return;
        }

        // Non-overlapping parts so translucent colors blend evenly.
        graphics.fill(x + radius, y, x + width - radius, y + height, color);
        graphics.fill(x, y + radius, x + radius, y + height - radius, color);
        graphics.fill(x + width - radius, y + radius, x + width, y + height - radius, color);

        DynamicTexture texture = CORNERS.computeIfAbsent(new Key(radius, color), SmoothRoundedRect::createCorner);
        GpuSampler sampler = sampler();
        graphics.blit(texture.getTextureView(), sampler, x, y, x + radius, y + radius, 0.0F, 0.5F, 0.0F, 0.5F);
        graphics.blit(texture.getTextureView(), sampler, x + width - radius, y, x + width, y + radius,
                0.5F, 1.0F, 0.0F, 0.5F);
        graphics.blit(texture.getTextureView(), sampler, x, y + height - radius, x + radius, y + height,
                0.0F, 0.5F, 0.5F, 1.0F);
        graphics.blit(texture.getTextureView(), sampler, x + width - radius, y + height - radius, x + width,
                y + height, 0.5F, 1.0F, 0.5F, 1.0F);
    }

    /** Rounded outline drawn as an outer rect with an inner rect of the fill color on top. */
    public static void outlined(GuiGraphicsExtractor graphics, int x, int y, int width, int height, int radius,
                                int outline, int fill) {
        draw(graphics, x, y, width, height, radius, outline);
        draw(graphics, x + 1, y + 1, width - 2, height - 2, Math.max(0, radius - 1), fill);
    }

    private static DynamicTexture createCorner(Key key) {
        int diameter = key.radius * 2 * SUPERSAMPLE;
        NativeImage image = new NativeImage(diameter, diameter, false);
        double center = diameter / 2.0;
        double circleRadius = key.radius * SUPERSAMPLE;
        int baseAlpha = key.color >>> 24;
        int rgb = key.color & 0x00FFFFFF;
        for (int py = 0; py < diameter; py++) {
            double dy = py + 0.5 - center;
            for (int px = 0; px < diameter; px++) {
                double dx = px + 0.5 - center;
                double coverage = Math.max(0.0, Math.min(1.0, circleRadius + 0.5 - Math.sqrt(dx * dx + dy * dy)));
                image.setPixel(px, py, (int) Math.round(baseAlpha * coverage) << 24 | rgb);
            }
        }
        return new DynamicTexture(() -> "WitchAddons rounded corner r=" + key.radius, image);
    }

    private static GpuSampler sampler() {
        if (linearSampler == null) {
            linearSampler = RenderSystem.getDevice().createSampler(
                    AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE,
                    FilterMode.LINEAR, FilterMode.LINEAR, 1, OptionalDouble.empty());
        }
        return linearSampler;
    }

    public static void close() {
        CORNERS.values().forEach(DynamicTexture::close);
        CORNERS.clear();
        if (linearSampler != null) {
            linearSampler.close();
            linearSampler = null;
        }
    }

    private record Key(int radius, int color) {}
}
