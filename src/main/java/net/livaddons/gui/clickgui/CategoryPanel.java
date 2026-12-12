package net.livaddons.gui.clickgui;

import net.livaddons.feature.ModuleRegistry;
import net.livaddons.gui.LivAddonsScreen;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.lwjgl.glfw.GLFW;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Draggable, collapsible column of modules for one category (ported from NoammAddons, CC0). */
public final class CategoryPanel {
    public static final int WIDTH = 112;
    public static final int HEADER_HEIGHT = 22;
    public static final int BUTTON_HEIGHT = 16;
    public static final int MAX_DISPLAY_HEIGHT = 350;

    private static final int HEADER_BG = Style.argb(20, 20, 20, 230);
    private static final int BODY_BG = Style.argb(15, 15, 15, 180);
    private static final int HOVER = Style.argb(255, 255, 255, 30);

    public final String category;
    public int x;
    public int y;
    public boolean dragging;
    private final LivAddonsScreen screen;
    private final List<ModuleRegistry.Module> modules;
    private final Anim openAnim = new Anim(150);
    private boolean collapsed;
    private float scrollOffset;
    private int dragX;
    private int dragY;

    public CategoryPanel(String category, int x, int y, LivAddonsScreen screen) {
        this.category = category;
        this.x = x;
        this.y = y;
        this.screen = screen;
        // NoammAddons' default "Width Sorting": widest names first.
        this.modules = ModuleRegistry.all().stream()
                .filter(module -> module.category().equals(category))
                .sorted(Comparator.comparingInt((ModuleRegistry.Module module) -> Draw.width(module.name())).reversed())
                .toList();
    }

    private List<ModuleRegistry.Module> filtered() {
        String query = screen.searchQuery().trim().toLowerCase(Locale.ROOT);
        if (query.isEmpty()) return modules;
        return modules.stream().filter(module -> module.name().toLowerCase(Locale.ROOT).contains(query)).toList();
    }

    private String title() {
        return category.equals("Floor 7") ? "Floor 7" : category.toUpperCase(Locale.ROOT);
    }

    public void render(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        if (dragging) {
            x = mouseX - dragX;
            y = mouseY - dragY;
        }
        List<ModuleRegistry.Module> shown = filtered();
        if (shown.isEmpty() && !screen.searchQuery().isEmpty()) return;
        openAnim.update(collapsed && modules.size() == shown.size() ? 0f : 1f);

        Draw.rect(g, x, y, WIDTH, HEADER_HEIGHT, HEADER_BG);
        Draw.rect(g, x, y, WIDTH, 2, Style.accent());
        Draw.centered(g, "§l" + title(), x + WIDTH / 2f, y + 7, Style.WHITE);

        if (openAnim.value() <= 0.01f && modules.size() == shown.size()) return;
        int total = shown.size() * BUTTON_HEIGHT;
        int visible = Math.min(total, MAX_DISPLAY_HEIGHT);
        int scissorHeight = (int) (visible * openAnim.value());
        int maxScroll = Math.max(0, total - visible);
        scrollOffset = Math.max(0, Math.min(scrollOffset, maxScroll));

        int currentY = y + HEADER_HEIGHT - (int) scrollOffset;
        Draw.scissor(g, x - 4, y + HEADER_HEIGHT, WIDTH + 8, scissorHeight);
        boolean overWindow = screen.isMouseOverConfigWindow(mouseX, mouseY);
        ModuleRegistry.Module hovered = null;
        for (ModuleRegistry.Module module : shown) {
            if (currentY + BUTTON_HEIGHT > y + HEADER_HEIGHT && currentY < y + HEADER_HEIGHT + visible) {
                boolean isHovered = !overWindow && mouseX >= x && mouseX <= x + WIDTH
                        && mouseY >= currentY && mouseY <= currentY + BUTTON_HEIGHT
                        && mouseY >= y + HEADER_HEIGHT && mouseY <= y + HEADER_HEIGHT + visible;
                if (hovered == null && isHovered) hovered = module;

                Draw.rect(g, x, currentY, WIDTH, BUTTON_HEIGHT, BODY_BG);
                if (module.toggleable() && module.enabled().getAsBoolean()) {
                    Draw.rect(g, x, currentY, WIDTH, BUTTON_HEIGHT, Style.withAlpha(Style.accent(), 100));
                    Draw.rect(g, x, currentY, 2, BUTTON_HEIGHT, Style.accent());
                }
                if (hovered == module) Draw.rect(g, x, currentY, WIDTH, BUTTON_HEIGHT, HOVER);
                Draw.centered(g, module.name(), x + WIDTH / 2f,
                        currentY + BUTTON_HEIGHT / 2f - Draw.font().lineHeight / 2f, Style.WHITE);
                if (hovered == module) Tooltip.hover(module.note(), mouseX, mouseY);
            }
            currentY += BUTTON_HEIGHT;
        }
        g.disableScissor();

        if (maxScroll > 0 && !collapsed) {
            float barHeight = visible / (float) total * visible;
            float barY = y + HEADER_HEIGHT + scrollOffset / maxScroll * (visible - barHeight);
            Draw.rect(g, x + WIDTH - 2, barY, 2, barHeight, Style.WHITE);
        }
    }

    public void handleScroll(double delta) {
        if (collapsed) return;
        int total = filtered().size() * BUTTON_HEIGHT;
        if (total <= Math.min(total, MAX_DISPLAY_HEIGHT)) return;
        scrollOffset -= (float) (delta * 15);
    }

    public boolean isMouseOver(int mx, int my) {
        int total = filtered().size() * BUTTON_HEIGHT;
        int visible = Math.min(total, MAX_DISPLAY_HEIGHT);
        return mx >= x && mx <= x + WIDTH && my >= y && my <= y + HEADER_HEIGHT + visible;
    }

    public boolean isMouseOverHeader(double mx, double my) {
        return mx >= x && mx <= x + WIDTH && my >= y && my <= y + HEADER_HEIGHT;
    }

    public void mouseClicked(double mouseX, double mouseY, int button) {
        if (isMouseOverHeader(mouseX, mouseY)) {
            if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                dragging = true;
                dragX = (int) (mouseX - x);
                dragY = (int) (mouseY - y);
            } else if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
                collapsed = !collapsed;
                Style.click(collapsed ? 0.8f : 1.1f);
            }
            return;
        }
        List<ModuleRegistry.Module> shown = filtered();
        if (collapsed && modules.size() == shown.size()) return;
        int visible = Math.min(shown.size() * BUTTON_HEIGHT, MAX_DISPLAY_HEIGHT);
        if (mouseY < y + HEADER_HEIGHT || mouseY > y + HEADER_HEIGHT + visible) return;

        int currentY = y + HEADER_HEIGHT - (int) scrollOffset;
        for (ModuleRegistry.Module module : shown) {
            if (mouseX >= x && mouseX <= x + WIDTH && mouseY >= currentY && mouseY <= currentY + BUTTON_HEIGHT) {
                if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                    if (module.toggleable()) module.toggle().run();
                    else screen.activate(module);
                } else if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
                    screen.openModule(module);
                }
                return;
            }
            currentY += BUTTON_HEIGHT;
        }
    }

    public void mouseReleased(int button) {
        if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) dragging = false;
    }
}
