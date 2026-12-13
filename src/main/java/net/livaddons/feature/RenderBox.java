package net.livaddons.feature;

import net.minecraft.world.phys.AABB;

/**
 * A box drawn in the world. {@code color} is ARGB; an alpha of 0 is treated as fully opaque so plain RGB
 * values keep working. {@code throughWalls} draws the box on top of everything.
 */
public record RenderBox(AABB bounds, int color, Style style, boolean throughWalls) {
    public RenderBox(AABB bounds, int color) {
        this(bounds, color, Style.FILLED_OUTLINE, false);
    }

    public RenderBox(AABB bounds, int color, Style style) {
        this(bounds, color, style, false);
    }

    public enum Style { FILLED, OUTLINE, FILLED_OUTLINE }
}
