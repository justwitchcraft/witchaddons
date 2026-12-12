package net.livaddons.gui.clickgui;

import net.livaddons.feature.FeatureSettings;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.awt.Color;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

/** Setting widgets shown inside module config windows (ported from NoammAddons, CC0). */
public final class Widgets {
    private Widgets() {}

    private static boolean inside(double mx, double my, float x, float y, float w, float h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    public abstract static class Widget {
        public final String name;
        public String description = "";
        public BooleanSupplier visible = () -> true;
        public int x;
        public int y;
        public int width;

        protected Widget(String name) {
            this.name = name;
        }

        public Widget describe(String description) {
            this.description = description;
            return this;
        }

        public int height() {
            return 20;
        }

        public abstract void draw(GuiGraphicsExtractor g, int mouseX, int mouseY);

        public abstract boolean mouseClicked(double mouseX, double mouseY, int button);

        public void clearFocus() {}

        public void mouseReleased(int button) {}

        public boolean keyPressed(int key, int modifiers) {
            return false;
        }

        public boolean charTyped(char c) {
            return false;
        }

        protected boolean hovered(int mouseX, int mouseY) {
            return inside(mouseX, mouseY, x, y, width, height());
        }
    }

    // ------------------------------------------------------------------ toggle

    public static final class Toggle extends Widget {
        private final BooleanSupplier getter;
        private final Consumer<Boolean> setter;
        private final Anim toggleAnim;
        private final Anim hoverAnim = new Anim(200);

        public Toggle(String name, BooleanSupplier getter, Consumer<Boolean> setter) {
            super(name);
            this.getter = getter;
            this.setter = setter;
            this.toggleAnim = new Anim(200, getter.getAsBoolean() ? 1f : 0f);
        }

        @Override
        public void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
            toggleAnim.update(getter.getAsBoolean() ? 1f : 0f);
            hoverAnim.update(hovered(mouseX, mouseY) ? 1f : 0f);

            Style.background(g, x, y, width, height());
            Style.hoverBar(g, x, y, height(), hoverAnim.value());
            Style.nudgedText(g, name, x + 8f, y + 6f, hoverAnim.value());

            float sw = 18f;
            float sh = 6f;
            float sx = x + width - sw - 10f;
            float sy = y + height() / 2f - sh / 2f;
            Draw.rect(g, sx, sy, sw, sh, Style.lerp(Style.argb(40, 40, 40, 120), Style.accentTrans(), toggleAnim.value()));
            float tx = sx + toggleAnim.value() * (sw - 8f);
            Draw.rect(g, tx, sy - 1f, 8f, 8f, Style.lerp(0xFFA0A0A0, Style.accent(), toggleAnim.value()));
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && inside(mouseX, mouseY, x, y, width, height())) {
                setter.accept(!getter.getAsBoolean());
                Style.click(1f);
                return true;
            }
            return false;
        }
    }

    // ------------------------------------------------------------------ slider

    public static final class Slider extends Widget {
        private final IntSupplier getter;
        private final IntConsumer setter;
        private final int min;
        private final int max;
        private final String suffix;
        private boolean dragging;
        private final Anim hoverAnim = new Anim(200);
        private final Anim sliderAnim;

        public Slider(String name, IntSupplier getter, IntConsumer setter, int min, int max, String suffix) {
            super(name);
            this.getter = getter;
            this.setter = setter;
            this.min = min;
            this.max = max;
            this.suffix = suffix;
            this.sliderAnim = new Anim(250, percent());
        }

        private float percent() {
            return (Math.max(min, Math.min(max, getter.getAsInt())) - min) / (float) (max - min);
        }

        @Override
        public void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
            if (dragging) {
                double pct = Math.max(0, Math.min(1, (mouseX - (x + 8.0)) / (width - 16.0)));
                setter.accept((int) Math.round(min + (max - min) * pct));
                if (Math.abs(sliderAnim.value() - percent()) < 0.05f) sliderAnim.set(percent());
            }
            hoverAnim.update(hovered(mouseX, mouseY) || dragging ? 1f : 0f);
            sliderAnim.update(percent());

            Style.background(g, x, y, width, 20f);
            Style.hoverBar(g, x, y, 20f, hoverAnim.value());
            Style.nudgedText(g, name, x + 8f, y + 2f, hoverAnim.value());
            String value = getter.getAsInt() + suffix;
            Draw.text(g, value, x + width - Draw.width(value) - 8f, y + 2f, Style.argb(180, 180, 180, 255));
            Style.slider(g, x + 8f, y + 14f, width - 16f, sliderAnim.value(), Style.accent());
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && inside(mouseX, mouseY, x, y, width, height())) {
                dragging = true;
                return true;
            }
            return false;
        }

        @Override
        public void mouseReleased(int button) {
            dragging = false;
        }
    }

    /** Slider for decimal values, snapped to a step. */
    public static final class DecimalSlider extends Widget {
        private final java.util.function.DoubleSupplier getter;
        private final java.util.function.DoubleConsumer setter;
        private final double min;
        private final double max;
        private final double step;
        private final int decimals;
        private boolean dragging;
        private final Anim hoverAnim = new Anim(200);
        private final Anim sliderAnim;

        public DecimalSlider(String name, java.util.function.DoubleSupplier getter,
                             java.util.function.DoubleConsumer setter, double min, double max, double step) {
            super(name);
            this.getter = getter;
            this.setter = setter;
            this.min = min;
            this.max = max;
            this.step = step;
            String stepText = java.math.BigDecimal.valueOf(step).stripTrailingZeros().toPlainString();
            this.decimals = stepText.contains(".") ? stepText.length() - stepText.indexOf('.') - 1 : 0;
            this.sliderAnim = new Anim(250, percent());
        }

        private float percent() {
            return (float) ((Math.max(min, Math.min(max, getter.getAsDouble())) - min) / (max - min));
        }

        private String format(double value) {
            return String.format(Locale.ROOT, "%." + decimals + "f", value);
        }

        @Override
        public void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
            if (dragging) {
                double pct = Math.max(0, Math.min(1, (mouseX - (x + 8.0)) / (width - 16.0)));
                double raw = min + (max - min) * pct;
                double snapped = Math.max(min, Math.min(max, Math.round((raw - min) / step) * step + min));
                setter.accept(Double.parseDouble(format(snapped)));
                if (Math.abs(sliderAnim.value() - percent()) < 0.05f) sliderAnim.set(percent());
            }
            hoverAnim.update(hovered(mouseX, mouseY) || dragging ? 1f : 0f);
            sliderAnim.update(percent());

            Style.background(g, x, y, width, 20f);
            Style.hoverBar(g, x, y, 20f, hoverAnim.value());
            Style.nudgedText(g, name, x + 8f, y + 2f, hoverAnim.value());
            String value = format(getter.getAsDouble());
            Draw.text(g, value, x + width - Draw.width(value) - 8f, y + 2f, Style.argb(180, 180, 180, 255));
            Style.slider(g, x + 8f, y + 14f, width - 16f, sliderAnim.value(), Style.accent());
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && inside(mouseX, mouseY, x, y, width, height())) {
                dragging = true;
                return true;
            }
            return false;
        }

        @Override
        public void mouseReleased(int button) {
            dragging = false;
        }
    }

    // ------------------------------------------------------------------ button

    public static final class Button extends Widget {
        private final Runnable action;
        private final Supplier<String> label;
        private final Anim hoverAnim = new Anim(200);

        public Button(String name, Runnable action) {
            this(name, () -> name, action);
        }

        public Button(String name, Supplier<String> label, Runnable action) {
            super(name);
            this.label = label;
            this.action = action;
        }

        @Override
        public void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
            hoverAnim.update(hovered(mouseX, mouseY) ? 1f : 0f);
            Style.background(g, x, y, width, height());
            if (hoverAnim.value() > 0.01f) {
                Draw.rect(g, x, y, width, height(), Style.argb(255, 255, 255, (int) (10 * hoverAnim.value())));
            }
            String text = label.get();
            Draw.centered(g, text, x + width / 2f, y + 6, Style.WHITE);
            if (hoverAnim.value() > 0.01f) {
                float lineWidth = (Draw.width(text) + 10) * hoverAnim.value();
                Draw.rect(g, x + width / 2f - lineWidth / 2f, y + 15.5f, lineWidth, 1f,
                        Style.withAlpha(Style.accent(), (int) (200 * hoverAnim.value())));
            }
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && inside(mouseX, mouseY, x, y, width, height())) {
                Style.click(1f);
                action.run();
                return true;
            }
            return false;
        }
    }

    // ------------------------------------------------------------------ text input

    public static final class TextField extends Widget {
        private final TextInput input;
        private final Anim hoverAnim = new Anim(200);

        public TextField(String name, Supplier<String> getter, Consumer<String> setter, int maxLength) {
            super(name);
            input = new TextInput(getter, setter);
            input.maxLength = maxLength;
        }

        @Override
        public int height() {
            return 38;
        }

        @Override
        public void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
            hoverAnim.update(hovered(mouseX, mouseY) || input.listening ? 1f : 0f);
            Style.background(g, x, y, width, height());
            Style.hoverBar(g, x, y, height(), hoverAnim.value());
            Style.nudgedText(g, name, x + 8f, y + 4f, hoverAnim.value());

            float bx = x + 8f;
            float by = y + 15f;
            float bw = width - 16f;
            float bh = 20f;
            Draw.rect(g, bx, by, bw, bh, Style.argb(10, 10, 10, 180));
            Draw.rect(g, bx, by + bh - 1f, bw * hoverAnim.value(), 1f, Style.accent());
            input.x = bx;
            input.y = by;
            input.width = bw;
            input.height = bh;
            input.draw(g);
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            return input.mouseClicked(mouseX, mouseY, button);
        }

        @Override
        public void clearFocus() {
            input.reset();
        }

        @Override
        public boolean keyPressed(int key, int modifiers) {
            return input.keyPressed(key, modifiers);
        }

        @Override
        public boolean charTyped(char c) {
            return input.charTyped(c);
        }
    }

    // ------------------------------------------------------------------ dropdown

    public static final class Dropdown extends Widget {
        private final String[] options;
        private final IntSupplier getter;
        private final IntConsumer setter;
        private boolean expanded;
        private final Anim openAnim = new Anim(250);
        private final Anim hoverAnim = new Anim(200);

        public Dropdown(String name, String[] options, IntSupplier getter, IntConsumer setter) {
            super(name);
            this.options = options;
            this.getter = getter;
            this.setter = setter;
        }

        @Override
        public int height() {
            return 20 + (int) (openAnim.value() * options.length * 16);
        }

        @Override
        public void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
            openAnim.update(expanded ? 1f : 0f);
            hoverAnim.update(inside(mouseX, mouseY, x, y, width, 20) ? 1f : 0f);
            int value = Math.max(0, Math.min(options.length - 1, getter.getAsInt()));

            Draw.rect(g, x, y, width, 20f, Style.SETTING_BG);
            Style.hoverBar(g, x, y, 20f, hoverAnim.value());
            Style.nudgedText(g, name, x + 8f, y + 6f, hoverAnim.value());
            String current = "§7" + options[value];
            Draw.text(g, current, x + width - Draw.width(current) - 8f, y + 6f, Style.WHITE);

            Draw.scissor(g, x, y, width, height());
            if (expanded) {
                float oy = y + 20f;
                Draw.rect(g, x + 4f, oy, width - 8f, options.length * 16 * openAnim.value(), Style.argb(5, 5, 5, 150));
                for (int i = 0; i < options.length; i++) {
                    boolean hov = inside(mouseX, mouseY, x + 4, oy, width - 8, 16);
                    if (hov) Draw.rect(g, x + 4f, oy, width - 8f, 16f, Style.argb(255, 255, 255, 20));
                    if (i == value) Draw.rect(g, x + 4f, oy + 2f, 1.5f, 12f, Style.accent());
                    int color = i == value ? Style.accent() : hov ? Style.WHITE : Style.GRAY;
                    Draw.text(g, options[i], x + 12f, oy + 4f, color);
                    oy += 16;
                }
            }
            g.disableScissor();
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (inside(mouseX, mouseY, x, y, width, 20) && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                expanded = !expanded;
                Style.click(1f);
                return true;
            }
            if (expanded && inside(mouseX, mouseY, x, y + 20, width, height() - 20)) {
                float optionY = y + 20;
                for (int i = 0; i < options.length; i++) {
                    if (mouseY >= optionY && mouseY <= optionY + 16) {
                        setter.accept(i);
                        Style.click(1f);
                        expanded = false;
                        return true;
                    }
                    optionY += 16;
                }
            }
            expanded = false;
            return false;
        }
    }

    // ------------------------------------------------------------------ color

    public static final class ColorPicker extends Widget {
        private final IntSupplier getter;
        private final IntConsumer setter;
        private boolean expanded;
        private final Anim openAnim = new Anim(250);
        private final Anim hoverAnim = new Anim(200);
        private float hue;
        private float sat;
        private float bri;
        private int lastSynced;
        private boolean draggingSV;
        private boolean draggingHue;
        private String hexText = "";
        private final TextInput hexInput;

        /** getter/setter work with 0xRRGGBB colors. */
        public ColorPicker(String name, IntSupplier getter, IntConsumer setter) {
            super(name);
            this.getter = getter;
            this.setter = setter;
            syncFromValue();
            hexInput = new TextInput(() -> hexText, text -> {
                hexText = text;
                tryUpdateFromHex();
            });
            hexInput.maxLength = 6;
            hexInput.filter = text -> text.replaceAll("[^0-9A-Fa-f]", "").toUpperCase(Locale.ROOT);
        }

        private int value() {
            return getter.getAsInt() & 0xFFFFFF;
        }

        private void syncFromValue() {
            int v = value();
            float[] hsb = Color.RGBtoHSB((v >> 16) & 255, (v >> 8) & 255, v & 255, null);
            hue = hsb[0];
            sat = hsb[1];
            bri = hsb[2];
            hexText = String.format(Locale.ROOT, "%06X", v);
            lastSynced = v;
        }

        private void updateFromHsb() {
            int rgb = Color.HSBtoRGB(hue, sat, bri) & 0xFFFFFF;
            setter.accept(rgb);
            lastSynced = rgb;
            hexText = String.format(Locale.ROOT, "%06X", rgb);
        }

        private void tryUpdateFromHex() {
            if (hexText.length() != 6) return;
            try {
                int rgb = Integer.parseInt(hexText, 16);
                float[] hsb = Color.RGBtoHSB((rgb >> 16) & 255, (rgb >> 8) & 255, rgb & 255, null);
                hue = hsb[0];
                sat = hsb[1];
                bri = hsb[2];
                setter.accept(rgb);
                lastSynced = rgb;
            } catch (NumberFormatException ignored) {
            }
        }

        @Override
        public int height() {
            return 20 + (int) (openAnim.value() * 115);
        }

        @Override
        public void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
            if (value() != lastSynced) syncFromValue();
            openAnim.update(expanded ? 1f : 0f);
            hoverAnim.update(inside(mouseX, mouseY, x, y, width, 20) ? 1f : 0f);

            Style.background(g, x, y, width, 20f);
            Style.hoverBar(g, x, y, 20f, hoverAnim.value());
            Style.nudgedText(g, name, x + 8f, y + 6f, hoverAnim.value());
            Draw.rect(g, x + width - 18f, y + 6f, 8f, 8f, 0xFF000000 | value());

            Draw.scissor(g, x, y, width, height());
            if (expanded) {
                float pickerY = y + 25f;
                float pickerSize = 80f;
                float hueX = x + 10f;
                float svX = hueX + 15f;
                float svW = x + width - 10f - svX;
                if (!hexInput.listening && (draggingSV || draggingHue)) {
                    if (draggingHue) hue = clamp01((mouseY - pickerY) / pickerSize);
                    if (draggingSV) {
                        sat = clamp01((mouseX - svX) / svW);
                        bri = 1f - clamp01((mouseY - pickerY) / pickerSize);
                    }
                    updateFromHsb();
                }

                // hue bar
                int segments = 12;
                float step = pickerSize / segments;
                for (int i = 0; i < segments; i++) {
                    int c1 = Color.HSBtoRGB(i / (float) segments, 1f, 1f);
                    int c2 = Color.HSBtoRGB((i + 1) / (float) segments, 1f, 1f);
                    Draw.verticalGradient(g, hueX, pickerY + i * step, 10f, step + 0.5f, c1, c2);
                }
                Draw.rect(g, hueX - 1f, pickerY + hue * pickerSize - 0.5f, 12f, 1f, Style.WHITE);

                // saturation / brightness box
                Draw.rect(g, svX, pickerY, svW, pickerSize, 0xFF000000 | Color.HSBtoRGB(hue, 1f, 1f));
                Draw.horizontalGradient(g, svX, pickerY, svW, pickerSize, 0xFFFFFFFF, 0x00FFFFFF);
                Draw.verticalGradient(g, svX, pickerY, svW, pickerSize, 0x00000000, 0xFF000000);
                float ix = svX + sat * svW;
                float iy = pickerY + (1f - bri) * pickerSize;
                Draw.rect(g, ix - 1.5f, iy - 1.5f, 3f, 3f, Style.WHITE);
                Draw.rect(g, ix - 0.5f, iy - 0.5f, 1f, 1f, 0xFF000000);

                // hex input
                float hexY = pickerY + pickerSize + 5f;
                float hexW = width - 20f;
                Draw.rect(g, x + 10f, hexY, hexW, 18f, Style.argb(10, 10, 10, 200));
                if (hexInput.listening) Draw.rect(g, x + 10f, hexY + 17f, hexW, 1f, Style.accent());
                String prefix = "Hex: #";
                Draw.text(g, prefix, x + 14f, hexY + 4f, Style.WHITE);
                hexInput.x = x + 10f + Draw.width(prefix);
                hexInput.y = hexY;
                hexInput.width = hexW - Draw.width(prefix);
                hexInput.draw(g);
            }
            g.disableScissor();
        }

        private static float clamp01(float v) {
            return Math.max(0f, Math.min(1f, v));
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (inside(mouseX, mouseY, x, y, width, 20) && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                expanded = !expanded;
                if (!expanded) clearFocus();
                return true;
            }
            if (expanded && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                float py = y + 25f;
                float ps = 80f;
                float hueX = x + 10f;
                float svX = hueX + 15f;
                float svW = x + width - 10f - svX;
                draggingHue = inside(mouseX, mouseY, hueX, py, 10, ps);
                draggingSV = inside(mouseX, mouseY, svX, py, svW, ps);
                if (draggingHue || draggingSV) {
                    clearFocus();
                    return true;
                }
                double inputX = mouseX >= x + 10 && mouseX < hexInput.x ? hexInput.x : mouseX;
                return hexInput.mouseClicked(inputX, mouseY, button);
            }
            return false;
        }

        @Override
        public void mouseReleased(int button) {
            draggingSV = false;
            draggingHue = false;
        }

        @Override
        public void clearFocus() {
            hexInput.reset();
        }

        @Override
        public boolean keyPressed(int key, int modifiers) {
            if (!expanded || !hexInput.listening) return false;
            hexInput.keyPressed(key, modifiers);
            return true;
        }

        @Override
        public boolean charTyped(char c) {
            return expanded && hexInput.charTyped(c);
        }
    }

    // ------------------------------------------------------------------ command keybind

    /** One command keybind: key (click, then press a key) + command text + remove. */
    public static final class CommandBind extends Widget {
        private final int index;
        private final Runnable onRemove;
        private final TextInput input;
        private final Anim hoverAnim = new Anim(200);
        private boolean listening;

        public CommandBind(int index, Runnable onRemove) {
            super("Keybind " + (index + 1));
            this.index = index;
            this.onRemove = onRemove;
            input = new TextInput(() -> binding().command(),
                    value -> FeatureSettings.setCommandKeybind(index, binding().keyCode(), value));
            input.maxLength = 256;
        }

        private FeatureSettings.CommandKeybind binding() {
            return FeatureSettings.commandKeybinds().get(index);
        }

        @Override
        public int height() {
            return 38;
        }

        private float removeX() {
            return x + width - Draw.width("Remove") - 8f;
        }

        @Override
        public void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
            hoverAnim.update(hovered(mouseX, mouseY) || input.listening || listening ? 1f : 0f);
            Style.background(g, x, y, width, height());
            Style.hoverBar(g, x, y, height(), hoverAnim.value());

            String key = listening ? "§b..." : "§7" + Keys.name(binding().keyCode());
            Style.nudgedText(g, "Key: " + key, x + 8f, y + 4f, hoverAnim.value());
            boolean removeHover = inside(mouseX, mouseY, removeX(), y + 2, Draw.width("Remove"), 11);
            Draw.text(g, "Remove", removeX(), y + 4f, removeHover ? 0xFFFF5555 : 0xFFAA4444);

            float bx = x + 8f;
            float by = y + 15f;
            float bw = width - 16f;
            float bh = 20f;
            Draw.rect(g, bx, by, bw, bh, Style.argb(10, 10, 10, 180));
            Draw.rect(g, bx, by + bh - 1f, bw * (input.listening ? 1f : 0f), 1f, Style.accent());
            input.x = bx;
            input.y = by;
            input.width = bw;
            input.height = bh;
            input.draw(g);
            if (binding().command().isEmpty() && !input.listening) {
                Draw.text(g, "§8/command", bx + 4f, by + bh / 2f - 5, Style.WHITE);
            }
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (listening) {
                listening = false;
                return true;
            }
            if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && inside(mouseX, mouseY, removeX(), y + 2,
                    Draw.width("Remove"), 11)) {
                Style.click(1f);
                onRemove.run();
                return true;
            }
            if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT && inside(mouseX, mouseY, x, y, width, 14)) {
                listening = true;
                input.reset();
                Style.click(1f);
                return true;
            }
            return input.mouseClicked(mouseX, mouseY, button);
        }

        @Override
        public void clearFocus() {
            listening = false;
            input.reset();
        }

        @Override
        public boolean keyPressed(int key, int modifiers) {
            if (listening) {
                if (key == GLFW.GLFW_KEY_BACKSPACE) FeatureSettings.setCommandKeybind(index, -1, binding().command());
                else if (key != GLFW.GLFW_KEY_ESCAPE) FeatureSettings.setCommandKeybind(index, key, binding().command());
                listening = false;
                return true;
            }
            return input.keyPressed(key, modifiers);
        }

        @Override
        public boolean charTyped(char c) {
            return !listening && input.charTyped(c);
        }
    }

    // ------------------------------------------------------------------ keybind

    public static final class Keybind extends Widget {
        private final IntSupplier getter;
        private final IntConsumer setter;
        private final Anim hoverAnim = new Anim(200);
        private boolean listening;

        public Keybind(String name, IntSupplier getter, IntConsumer setter) {
            super(name);
            this.getter = getter;
            this.setter = setter;
        }

        @Override
        public void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
            hoverAnim.update(hovered(mouseX, mouseY) ? 1f : 0f);
            Style.background(g, x, y, width, height());
            Style.hoverBar(g, x, y, height(), hoverAnim.value());
            Style.nudgedText(g, name, x + 8f, y + 6f, hoverAnim.value());
            String bind = listening ? "§b..." : "§7" + Keys.name(getter.getAsInt());
            Draw.text(g, bind, x + width - Draw.width(bind) - 8f, y + 6f, Style.WHITE);
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            if (listening) {
                listening = false;
                return true;
            }
            if (inside(mouseX, mouseY, x, y, width, height())) {
                listening = true;
                Style.click(1f);
                return true;
            }
            return false;
        }

        @Override
        public void clearFocus() {
            listening = false;
        }

        @Override
        public boolean keyPressed(int key, int modifiers) {
            if (!listening) return false;
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                listening = false;
                return true;
            }
            setter.accept(key == GLFW.GLFW_KEY_BACKSPACE ? -1 : key);
            listening = false;
            return true;
        }
    }

    // ------------------------------------------------------------------ static rows

    /** Centered component, e.g. the cosmetics name preview. */
    public static final class Preview extends Widget {
        private final Supplier<Component> component;

        public Preview(Supplier<Component> component) {
            super("Preview");
            this.component = component;
        }

        @Override
        public int height() {
            return 24;
        }

        @Override
        public void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
            Style.background(g, x, y, width, height());
            var text = component.get().getVisualOrderText();
            Draw.text(g, text, x + width / 2f - Draw.font().width(text) / 2f, y + 8, Style.WHITE, true);
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            return false;
        }
    }

    /** Small gray centered text; hidden while the supplier returns an empty string. */
    public static final class Label extends Widget {
        private final Supplier<String> text;

        public Label(Supplier<String> text) {
            super("");
            this.text = text;
            this.visible = () -> !text.get().isEmpty();
        }

        @Override
        public int height() {
            return 12;
        }

        @Override
        public void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
            Draw.centered(g, text.get(), x + width / 2f, y + 2, Style.GRAY);
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            return false;
        }
    }

    public static final class Section extends Widget {
        public Section(String name) {
            super(name);
        }

        @Override
        public int height() {
            return 22;
        }

        @Override
        public void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
            Draw.rect(g, x, y, width, height(), Style.argb(255, 255, 255, 10));
            Draw.centered(g, "§l" + name, x + width / 2f, y + 7, Style.accent());
        }

        @Override
        public boolean mouseClicked(double mouseX, double mouseY, int button) {
            return false;
        }
    }

    /** Key names for keybind widgets. */
    public static final class Keys {
        private Keys() {}

        public static String name(int keyCode) {
            if (keyCode < 0) return "None";
            String name = GLFW.glfwGetKeyName(keyCode, 0);
            if (name != null && !name.isBlank()) return name.toUpperCase(Locale.ROOT);
            return switch (keyCode) {
                case GLFW.GLFW_KEY_SPACE -> "SPACE";
                case GLFW.GLFW_KEY_LEFT_SHIFT -> "LSHIFT";
                case GLFW.GLFW_KEY_RIGHT_SHIFT -> "RSHIFT";
                case GLFW.GLFW_KEY_LEFT_CONTROL -> "LCTRL";
                case GLFW.GLFW_KEY_RIGHT_CONTROL -> "RCTRL";
                case GLFW.GLFW_KEY_LEFT_ALT -> "LALT";
                case GLFW.GLFW_KEY_RIGHT_ALT -> "RALT";
                case GLFW.GLFW_KEY_TAB -> "TAB";
                case GLFW.GLFW_KEY_CAPS_LOCK -> "CAPS";
                default -> keyCode >= GLFW.GLFW_KEY_F1 && keyCode <= GLFW.GLFW_KEY_F25
                        ? "F" + (keyCode - GLFW.GLFW_KEY_F1 + 1) : "KEY " + keyCode;
            };
        }
    }
}
