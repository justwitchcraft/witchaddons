package net.livaddons.gui.clickgui;

import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

/** Delayed hover tooltip (ported from NoammAddons' TooltipManager, CC0). */
public final class Tooltip {
    private static final long DELAY = 500L;
    private static final int BACKGROUND = Style.argb(10, 10, 10, 240);

    private static String hovered;
    private static long displayStart;
    private static int lastX;
    private static int lastY;

    private Tooltip() {}

    public static void hover(String text, int mouseX, int mouseY) {
        if (text == null || text.isBlank()) return;
        if (Math.abs(mouseX - lastX) > 5 || Math.abs(mouseY - lastY) > 5) displayStart = System.currentTimeMillis();
        lastX = mouseX;
        lastY = mouseY;
        hovered = text;
    }

    public static void draw(GuiGraphicsExtractor g, float screenWidth, float screenHeight) {
        String text = hovered;
        hovered = null;
        if (text == null || System.currentTimeMillis() - displayStart < DELAY) return;

        List<String> lines = wrap(text, 150);
        int padding = 6;
        int lineHeight = Draw.font().lineHeight + 2;
        int textWidth = lines.stream().mapToInt(Draw::width).max().orElse(0);
        int textHeight = lines.size() * lineHeight;

        float tx = lastX + 12f;
        float ty = lastY + 12f;
        if (tx + textWidth + padding * 2 > screenWidth) tx = lastX - textWidth - padding * 2 - 4f;
        if (ty + textHeight + padding * 2 > screenHeight) ty = screenHeight - textHeight - padding * 2 - 4f;

        Draw.rect(g, tx, ty, textWidth + padding * 2f, textHeight + padding * 1.5f, BACKGROUND);
        Draw.rect(g, tx, ty, textWidth + padding * 2f, 1.5f, Style.accent());
        float y = ty + padding;
        for (String line : lines) {
            Draw.text(g, line, (int) (tx + padding), (int) y, Style.WHITE);
            y += lineHeight;
        }
    }

    private static List<String> wrap(String text, int maxWidth) {
        List<String> lines = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String word : text.split(" ")) {
            String candidate = current.isEmpty() ? word : current + " " + word;
            if (Draw.width(candidate) > maxWidth && !current.isEmpty()) {
                lines.add(current.toString());
                current = new StringBuilder(word);
            } else {
                current = new StringBuilder(candidate);
            }
        }
        if (!current.isEmpty()) lines.add(current.toString());
        return lines;
    }
}
