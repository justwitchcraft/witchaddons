package net.livaddons.gui;

import net.livaddons.feature.ItemFinder;
import net.livaddons.gui.clickgui.Draw;
import net.livaddons.gui.clickgui.Style;
import net.livaddons.gui.clickgui.TextInput;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Searchable grid of every item the player owns, opened by the Item Finder key. */
public class ItemFinderScreen extends Screen {
    private static final int SLOT = 18;
    private static final int PAD = 8;
    private static final int HEADER = 40;
    private static final int FOOTER = 16;
    private static final int PANEL_BG = 0xF0101012;
    private static final int PANEL_BORDER = 0xFF2A2A2E;
    private static final int SLOT_BG = 0xFF1C1C20;

    private final List<ItemFinder.Entry> all;
    private final List<ItemFinder.Entry> shown = new ArrayList<>();
    private String query = "";
    private final TextInput search = new TextInput(() -> query, value -> {
        query = value;
        refilter();
    });
    private float scroll;

    private int panelX, panelY, panelW, panelH, cols, gridY, gridH;

    public ItemFinderScreen() {
        super(Component.literal("Item Finder"));
        this.all = ItemFinder.collect();
        search.listening = true;
        search.maxLength = 64;
        refilter();
    }

    private void refilter() {
        shown.clear();
        String[] words = query.toLowerCase(Locale.ROOT).trim().split("\\s+");
        for (ItemFinder.Entry entry : all) {
            boolean match = true;
            for (String word : words) {
                if (!word.isEmpty() && !entry.searchText().contains(word)) {
                    match = false;
                    break;
                }
            }
            if (match) shown.add(entry);
        }
        scroll = 0;
    }

    private void layout() {
        cols = Math.max(6, Math.min(14, (width - 80) / SLOT));
        panelW = cols * SLOT + PAD * 2;
        panelH = Math.max(120, Math.min(height - 40, 10 * SLOT + HEADER + FOOTER + PAD * 2));
        panelX = (width - panelW) / 2;
        panelY = (height - panelH) / 2;
        gridY = panelY + HEADER;
        gridH = panelH - HEADER - FOOTER - PAD;
    }

    private int rows() {
        return (shown.size() + cols - 1) / cols;
    }

    private float maxScroll() {
        return Math.max(0, rows() * SLOT - gridH);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        layout();
        Draw.rect(g, 0, 0, width, height, 0x80000000);
        Draw.rect(g, panelX, panelY, panelW, panelH, PANEL_BG);
        Draw.border(g, panelX, panelY, panelW, panelH, PANEL_BORDER);
        Draw.rect(g, panelX, panelY, panelW, 2, Style.accent());
        Draw.text(g, "Item Finder", panelX + PAD, panelY + 7, Style.WHITE);

        search.x = panelX + PAD;
        search.y = panelY + 19;
        search.width = panelW - PAD * 2;
        search.height = 16;
        Draw.rect(g, search.x, search.y, search.width, search.height, SLOT_BG);
        Draw.rect(g, search.x, search.y + search.height - 1, search.width, 1,
                search.listening ? Style.accent() : Style.argb(255, 255, 255, 40));
        if (query.isEmpty() && !search.listening) {
            Draw.text(g, "§7Search items...", search.x + 4, search.y + 4, Style.WHITE);
        } else {
            search.draw(g);
        }

        ItemFinder.Entry hovered = null;
        int gridX = panelX + PAD;
        g.enableScissor(gridX, gridY, gridX + cols * SLOT, gridY + gridH);
        for (int i = 0; i < shown.size(); i++) {
            int sx = gridX + (i % cols) * SLOT;
            int sy = gridY + (i / cols) * SLOT - (int) scroll;
            if (sy + SLOT < gridY || sy > gridY + gridH) continue;
            ItemFinder.Entry entry = shown.get(i);
            boolean over = mouseX >= sx && mouseX < sx + SLOT && mouseY >= sy && mouseY < sy + SLOT
                    && mouseY >= gridY && mouseY < gridY + gridH;
            Draw.rect(g, sx + 1, sy + 1, SLOT - 2, SLOT - 2, over ? Style.withAlpha(Style.accent(), 90) : SLOT_BG);
            g.item(entry.stack(), sx + 1, sy + 1);
            g.itemDecorations(Draw.font(), entry.stack(), sx + 1, sy + 1);
            if (over) hovered = entry;
        }
        g.disableScissor();

        if (maxScroll() > 0) {
            float knobH = Math.max(12, gridH * (gridH / (float) (rows() * SLOT)));
            float knobY = gridY + (gridH - knobH) * (scroll / maxScroll());
            Draw.rect(g, panelX + panelW - 4, knobY, 2, knobH, Style.withAlpha(Style.accent(), 180));
        }

        String footer = shown.isEmpty()
                ? (all.isEmpty() ? "§7No items found. Open your storage once so it can be scanned." : "§7No matches.")
                : "§7" + shown.size() + " item" + (shown.size() == 1 ? "" : "s") + " §8- click to open its location";
        Draw.text(g, footer, panelX + PAD, panelY + panelH - FOOTER + 2, Style.WHITE);

        if (hovered != null) {
            Draw.text(g, "§b" + hovered.locationName(), panelX + panelW - PAD - Draw.width(hovered.locationName()),
                    panelY + 7, Style.WHITE);
            g.setTooltipForNextFrame(Draw.font(), hovered.stack(), mouseX, mouseY);
        }
    }

    private ItemFinder.Entry entryAt(double mouseX, double mouseY) {
        int gridX = panelX + PAD;
        if (mouseX < gridX || mouseX >= gridX + cols * SLOT || mouseY < gridY || mouseY >= gridY + gridH) return null;
        int col = (int) ((mouseX - gridX) / SLOT);
        int row = (int) ((mouseY - gridY + scroll) / SLOT);
        int index = row * cols + col;
        return index >= 0 && index < shown.size() ? shown.get(index) : null;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (search.mouseClicked(event.x(), event.y(), event.button())) return true;
        ItemFinder.Entry entry = entryAt(event.x(), event.y());
        if (entry != null && event.button() == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            Style.click(1f);
            ItemFinder.open(entry);
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        scroll = (float) Math.max(0, Math.min(maxScroll(), scroll - vertical * SLOT * 2));
        return true;
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (search.charTyped((char) event.codepoint())) return true;
        return super.charTyped(event);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
            onClose();
            return true;
        }
        if (search.keyPressed(event.key(), event.modifiers())) return true;
        return super.keyPressed(event);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
