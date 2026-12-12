package net.livaddons.gui.clickgui;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Draggable, resizable settings window for one module (ported from NoammAddons' FeatureWindow and
 * FeatureConfigWindow, CC0).
 */
public final class ConfigWindow {
    private static final float TITLE_BAR = 24f;
    private static final float PADDING = 10f;
    private static final float RESIZE_MARGIN = 3f;
    private static final float CLOSE_SIZE = 14f;
    private static final float BOTTOM_PADDING = 8f;
    private static final float SPACING = 5f;
    private static final float DEFAULT_WIDTH = 250f;
    private static final float DEFAULT_HEIGHT = 260f;
    private static final float MIN_WIDTH = 180f;
    private static final float MIN_HEIGHT = 140f;

    private static final int LEFT = 1;
    private static final int RIGHT = 2;
    private static final int TOP = 4;
    private static final int BOTTOM = 8;

    public final String title;
    private final Supplier<List<Widgets.Widget>> factory;
    private List<Widgets.Widget> widgets;
    private List<Widgets.Widget> visibleWidgets = new ArrayList<>();
    private final Scroll scroll = new Scroll();

    private float x, y, width, height;
    private boolean hovered;
    private boolean dragging;
    private float dragOffsetX, dragOffsetY;
    private int resize;
    private float startMouseX, startMouseY, startX, startY, startWidth, startHeight;
    private float contentLeft, contentTop, contentRight, contentBottom;

    public ConfigWindow(String title, Supplier<List<Widgets.Widget>> factory) {
        this.title = title;
        this.factory = factory;
        this.widgets = factory.get();
    }

    /** Recreates the widgets (e.g. after a command keybind was added or removed). */
    public void rebuild() {
        clearFocus();
        widgets = factory.get();
    }

    public float defaultWidth() {
        return DEFAULT_WIDTH;
    }

    public float defaultHeight() {
        return DEFAULT_HEIGHT;
    }

    public void place(float startX, float startY) {
        x = startX;
        y = startY;
        width = DEFAULT_WIDTH;
        height = DEFAULT_HEIGHT;
        clampToScreen();
    }

    public void render(GuiGraphicsExtractor g, int mouseX, int mouseY, boolean focused, boolean hovered) {
        this.hovered = hovered;
        scroll.mouseDragged(mouseY);
        updateInteraction(mouseX, mouseY);
        clampToScreen();
        contentLeft = x + PADDING;
        contentTop = y + TITLE_BAR + 8f;
        contentRight = x + width - PADDING;
        contentBottom = y + height - BOTTOM_PADDING;

        int frame = focused ? Style.argb(255, 255, 255, 40) : Style.argb(255, 255, 255, 24);
        Draw.rect(g, x - 2f, y - 2f, width + 4f, height + 4f, Style.argb(0, 0, 0, 70));
        Draw.rect(g, x, y, width, height, Style.argb(16, 16, 16, 235));
        Draw.rect(g, x, y, width, TITLE_BAR, Style.argb(24, 24, 24, 245));
        Draw.rect(g, x, y, width, 2f, Style.withAlpha(Style.accent(), focused ? 255 : 180));
        Draw.border(g, x, y, width, height, frame);
        Draw.centered(g, "§l" + title, x + width / 2f, y + 8f, Style.WHITE);

        float closeX = x + width - PADDING - CLOSE_SIZE;
        float closeY = y + (TITLE_BAR - CLOSE_SIZE) / 2f;
        boolean closeHovered = isInsideClose(mouseX, mouseY);
        Draw.rect(g, closeX, closeY, CLOSE_SIZE, CLOSE_SIZE,
                closeHovered ? Style.argb(180, 60, 60, 220) : Style.argb(255, 255, 255, 18));
        Draw.centered(g, "×", closeX + CLOSE_SIZE / 2f, closeY + 3f, Style.WHITE);

        drawSettings(g, mouseX, mouseY);
    }

    private void drawSettings(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        visibleWidgets = widgets.stream().filter(widget -> widget.visible.getAsBoolean()).toList();
        float viewportWidth = Math.max(120f, contentRight - contentLeft);
        float viewportHeight = Math.max(40f, contentBottom - contentTop);
        float total = 0f;
        for (Widgets.Widget widget : visibleWidgets) total += widget.height();
        if (!visibleWidgets.isEmpty()) total += (visibleWidgets.size() - 1) * SPACING;
        scroll.update(total, viewportHeight);

        float reserve = scroll.canScroll() ? 6f : 0f;
        int settingWidth = (int) Math.max(120, viewportWidth - reserve);

        Draw.scissor(g, contentLeft, contentTop, contentRight - contentLeft, contentBottom - contentTop);
        float currentY = contentTop - scroll.value();
        for (Widgets.Widget widget : visibleWidgets) {
            widget.x = (int) contentLeft;
            widget.y = (int) currentY;
            widget.width = settingWidth;
            widget.draw(g, mouseX, mouseY);
            boolean widgetHovered = hovered && mouseX >= widget.x && mouseX <= widget.x + widget.width
                    && mouseY >= widget.y && mouseY <= widget.y + widget.height() && isInsideContent(mouseX, mouseY);
            if (widgetHovered) Tooltip.hover(widget.description, mouseX, mouseY);
            currentY += widget.height() + SPACING;
        }
        g.disableScissor();
        scroll.drawScrollbar(g, contentRight - 2f, contentTop, 2f, viewportHeight, mouseX, mouseY);
    }

    /** Returns true when the click should close this window. */
    public boolean mouseClicked(int mouseX, int mouseY, int button) {
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && isInsideClose(mouseX, mouseY)) return true;
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            int corner = resizeCorner(mouseX, mouseY);
            if (corner != 0) {
                dragging = false;
                resize = corner;
                startMouseX = mouseX;
                startMouseY = mouseY;
                startX = x;
                startY = y;
                startWidth = width;
                startHeight = height;
                return false;
            }
            if (mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + TITLE_BAR) {
                dragging = true;
                dragOffsetX = mouseX - x;
                dragOffsetY = mouseY - y;
                return false;
            }
            if (scroll.mouseClicked(mouseX, mouseY)) {
                clearFocus();
                return false;
            }
        }
        if (isInsideContent(mouseX, mouseY)) {
            for (Widgets.Widget widget : visibleWidgets) {
                if (widget.mouseClicked(mouseX, mouseY, button)) {
                    for (Widgets.Widget other : widgets) if (other != widget) other.clearFocus();
                    return false;
                }
            }
        }
        return false;
    }

    public void mouseReleased(int button) {
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            dragging = false;
            resize = 0;
            scroll.mouseReleased();
        }
        for (Widgets.Widget widget : visibleWidgets) widget.mouseReleased(button);
    }

    public void mouseScrolled(int mouseX, int mouseY, double delta) {
        if (isInsideContent(mouseX, mouseY)) scroll.scroll((float) (delta * 30));
    }

    public boolean keyPressed(int key, int modifiers) {
        for (Widgets.Widget widget : visibleWidgets) if (widget.keyPressed(key, modifiers)) return true;
        return false;
    }

    public boolean charTyped(char c) {
        for (Widgets.Widget widget : visibleWidgets) if (widget.charTyped(c)) return true;
        return false;
    }

    public void clearFocus() {
        for (Widgets.Widget widget : widgets) widget.clearFocus();
    }

    public boolean contains(float mouseX, float mouseY) {
        return mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height;
    }

    private boolean isInsideContent(float mouseX, float mouseY) {
        return mouseX >= contentLeft && mouseX <= contentRight && mouseY >= contentTop && mouseY <= contentBottom;
    }

    private boolean isInsideClose(float mouseX, float mouseY) {
        float closeX = x + width - PADDING - CLOSE_SIZE;
        float closeY = y + (TITLE_BAR - CLOSE_SIZE) / 2f;
        return mouseX >= closeX && mouseX <= closeX + CLOSE_SIZE && mouseY >= closeY && mouseY <= closeY + CLOSE_SIZE;
    }

    private int resizeCorner(float mouseX, float mouseY) {
        if (!contains(mouseX, mouseY)) return 0;
        int corner = 0;
        if (mouseX <= x + RESIZE_MARGIN) corner |= LEFT;
        else if (mouseX >= x + width - RESIZE_MARGIN) corner |= RIGHT;
        if (mouseY <= y + RESIZE_MARGIN) corner |= TOP;
        else if (mouseY >= y + height - RESIZE_MARGIN) corner |= BOTTOM;
        return corner;
    }

    private void updateInteraction(float mouseX, float mouseY) {
        if (dragging) {
            x = Math.max(0f, Math.min(mouseX - dragOffsetX, Math.max(0f, Resolution.width - width)));
            y = Math.max(0f, Math.min(mouseY - dragOffsetY, Math.max(0f, Resolution.height - height)));
            return;
        }
        if (resize == 0) return;
        float dx = mouseX - startMouseX;
        float dy = mouseY - startMouseY;
        float newX = startX, newY = startY, newWidth = startWidth, newHeight = startHeight;
        if ((resize & LEFT) != 0) {
            newX = Math.max(0f, Math.min(startX + dx, startX + startWidth - MIN_WIDTH));
            newWidth = startWidth + (startX - newX);
        } else if ((resize & RIGHT) != 0) {
            newWidth = Math.max(MIN_WIDTH, Math.min(startWidth + dx, Math.max(MIN_WIDTH, Resolution.width - startX)));
        }
        if ((resize & TOP) != 0) {
            newY = Math.max(0f, Math.min(startY + dy, startY + startHeight - MIN_HEIGHT));
            newHeight = startHeight + (startY - newY);
        } else if ((resize & BOTTOM) != 0) {
            newHeight = Math.max(MIN_HEIGHT, Math.min(startHeight + dy, Math.max(MIN_HEIGHT, Resolution.height - startY)));
        }
        x = newX;
        y = newY;
        width = newWidth;
        height = newHeight;
    }

    private void clampToScreen() {
        width = Math.max(MIN_WIDTH, Math.min(width, Math.max(MIN_WIDTH, Resolution.width)));
        height = Math.max(MIN_HEIGHT, Math.min(height, Math.max(MIN_HEIGHT, Resolution.height)));
        x = Math.max(0f, Math.min(x, Math.max(0f, Resolution.width - width)));
        y = Math.max(0f, Math.min(y, Math.max(0f, Resolution.height - height)));
    }

    /** Animated scroll state with a draggable scrollbar (ported from NoammAddons' ScrollState, CC0). */
    private static final class Scroll {
        private final Anim anim = new Anim(200);
        private float target;
        private float maxScroll;
        private boolean dragging;
        private float dragOffset;
        private float contentHeight;
        private float viewHeight;
        private float barX, barY, barW, barH;

        float value() {
            return Math.max(0f, Math.min(anim.value(), maxScroll));
        }

        boolean canScroll() {
            return maxScroll > 0f;
        }

        float thumbH() {
            return contentHeight <= viewHeight ? barH : Math.max(18f, viewHeight / contentHeight * barH);
        }

        float thumbY() {
            return barY + (canScroll() ? value() / maxScroll * (barH - thumbH()) : 0f);
        }

        void update(float content, float view) {
            contentHeight = content;
            viewHeight = view;
            maxScroll = Math.max(0f, content - view);
            target = Math.max(0f, Math.min(target, maxScroll));
            if (!canScroll()) dragging = false;
            anim.update(target);
        }

        void scroll(float delta) {
            target = Math.max(0f, Math.min(target - delta, maxScroll));
        }

        boolean hovered(float mx, float my) {
            return mx >= barX - 3f && mx <= barX + barW + 3f && my >= barY && my <= barY + barH;
        }

        void drawScrollbar(GuiGraphicsExtractor g, float x, float y, float w, float h, float mx, float my) {
            barX = x;
            barY = y;
            barW = w;
            barH = h;
            if (!canScroll()) return;
            boolean hover = hovered(mx, my);
            Draw.rect(g, x, y, w, h, Style.argb(255, 255, 255, hover ? 24 : 15));
            Draw.rect(g, x, thumbY(), w, thumbH(), Style.withAlpha(Style.accent(), hover || dragging ? 255 : 190));
        }

        boolean mouseClicked(float mx, float my) {
            if (!canScroll() || !hovered(mx, my)) return false;
            float thumbY = thumbY();
            float thumbH = thumbH();
            boolean onThumb = my >= thumbY && my <= thumbY + thumbH;
            dragOffset = onThumb ? my - thumbY : thumbH / 2f;
            dragging = true;
            if (!onThumb) mouseDragged(my);
            return true;
        }

        void mouseDragged(float my) {
            if (!dragging) return;
            float travel = barH - thumbH();
            if (travel <= 0f) return;
            target = Math.max(0f, Math.min(1f, (my - barY - dragOffset) / travel)) * maxScroll;
            anim.set(target);
        }

        void mouseReleased() {
            dragging = false;
        }
    }
}
