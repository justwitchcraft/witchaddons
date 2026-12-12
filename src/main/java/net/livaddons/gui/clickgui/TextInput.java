package net.livaddons.gui.clickgui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.lwjgl.glfw.GLFW;

import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/** Single-line text editing area used by the ClickGUI (modeled on NoammAddons' TextInputHandler). */
public final class TextInput {
    public float x;
    public float y;
    public float width;
    public float height = 18f;
    public int maxLength = Integer.MAX_VALUE;
    public UnaryOperator<String> filter = s -> s;
    public boolean listening;

    private final Supplier<String> getter;
    private final Consumer<String> setter;
    private int caret;
    private boolean selectAll;
    private long blink = System.currentTimeMillis();

    public TextInput(Supplier<String> getter, Consumer<String> setter) {
        this.getter = getter;
        this.setter = setter;
        this.caret = getter.get().length();
    }

    public void draw(GuiGraphicsExtractor g) {
        String text = getter.get();
        caret = Math.max(0, Math.min(caret, text.length()));
        float textY = y + height / 2f - 5;
        float caretX = Draw.width(text.substring(0, caret));
        float offset = Math.max(0, caretX - (width - 8));

        Draw.scissor(g, x, y, width, height);
        if (selectAll && !text.isEmpty()) Draw.rect(g, x + 4f - offset, textY, Draw.width(text), 9, Style.accent());
        if (listening) {
            long time = System.currentTimeMillis();
            if (time - blink < 500) Draw.rect(g, x + caretX + 4f - offset, textY, 1, 9, Style.WHITE);
            else if (time - blink > 1000) blink = time;
        }
        Draw.text(g, text, x + 4f - offset, textY, Style.WHITE);
        g.disableScissor();
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (!(mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height)) {
            reset();
            return false;
        }
        if (button != GLFW.GLFW_MOUSE_BUTTON_LEFT) return false;
        listening = true;
        selectAll = false;
        blink = System.currentTimeMillis();
        caret = caretFromMouse(mouseX);
        return true;
    }

    private int caretFromMouse(double mouseX) {
        String text = getter.get();
        float offset = Math.max(0, Draw.width(text.substring(0, Math.min(caret, text.length()))) - (width - 8));
        double target = mouseX - (x + 4f - offset);
        for (int i = 0; i < text.length(); i++) {
            if (target < (Draw.width(text.substring(0, i)) + Draw.width(text.substring(0, i + 1))) / 2.0) return i;
        }
        return text.length();
    }

    public void reset() {
        listening = false;
        selectAll = false;
    }

    public boolean keyPressed(int key, int modifiers) {
        if (!listening) return false;
        boolean ctrl = (modifiers & GLFW.GLFW_MOD_CONTROL) != 0;
        String text = getter.get();
        blink = System.currentTimeMillis();
        switch (key) {
            case GLFW.GLFW_KEY_BACKSPACE -> {
                if (selectAll) {
                    set("");
                    caret = 0;
                } else if (caret > 0) {
                    set(text.substring(0, caret - 1) + text.substring(caret));
                    caret--;
                }
                selectAll = false;
            }
            case GLFW.GLFW_KEY_DELETE -> {
                if (selectAll) {
                    set("");
                    caret = 0;
                } else if (caret < text.length()) {
                    set(text.substring(0, caret) + text.substring(caret + 1));
                }
                selectAll = false;
            }
            case GLFW.GLFW_KEY_LEFT -> { caret = Math.max(0, caret - 1); selectAll = false; }
            case GLFW.GLFW_KEY_RIGHT -> { caret = Math.min(text.length(), caret + 1); selectAll = false; }
            case GLFW.GLFW_KEY_HOME -> { caret = 0; selectAll = false; }
            case GLFW.GLFW_KEY_END -> { caret = text.length(); selectAll = false; }
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_ESCAPE -> reset();
            case GLFW.GLFW_KEY_A -> { if (ctrl) selectAll = true; }
            case GLFW.GLFW_KEY_C -> {
                if (ctrl && selectAll) Minecraft.getInstance().keyboardHandler.setClipboard(text);
            }
            case GLFW.GLFW_KEY_X -> {
                if (ctrl && selectAll) {
                    Minecraft.getInstance().keyboardHandler.setClipboard(text);
                    set("");
                    caret = 0;
                    selectAll = false;
                }
            }
            case GLFW.GLFW_KEY_V -> {
                if (ctrl) insert(Minecraft.getInstance().keyboardHandler.getClipboard());
            }
            default -> {
            }
        }
        return true;
    }

    public boolean charTyped(char c) {
        if (!listening || c < 32 || c == 127) return false;
        insert(String.valueOf(c));
        return true;
    }

    private void insert(String value) {
        String text = getter.get();
        value = filter.apply(value.replace("\n", "").replace("\r", ""));
        if (selectAll) {
            text = "";
            caret = 0;
            selectAll = false;
        }
        String next = text.substring(0, caret) + value + text.substring(caret);
        if (next.length() > maxLength) next = next.substring(0, maxLength);
        set(next);
        caret = Math.min(caret + value.length(), next.length());
    }

    private void set(String value) {
        setter.accept(value);
    }
}
