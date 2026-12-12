package net.livaddons.feature.terminal;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.IntConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A Floor 7 terminal type: recognises its window title and computes the clicks that solve it. */
public abstract class Terminal {
    public record Click(int slotId, int btn) {
        public Click(int slotId) {
            this(slotId, 0);
        }
    }

    /** Converts a slot id to its position inside the rendered grid. */
    public interface SlotPos {
        float[] of(int slot);
    }

    public final List<Click> solution = new ArrayList<>();

    public abstract Pattern titleRegex();

    public abstract int slotCount();

    public abstract int gridWidth();

    public abstract int gridHeight();

    public abstract String displayName();

    protected abstract boolean onSlotUpdate(Map<Integer, ItemStack> items, String title, int updatedSlot, ItemStack updatedItem);

    public void onSlotClick(int slot) {}

    public boolean solve(Map<Integer, ItemStack> items, String title, int updatedSlot, ItemStack updatedItem) {
        solution.clear();
        return onSlotUpdate(items, title, updatedSlot, updatedItem);
    }

    public Click getClickForSlot(int slot) {
        for (Click click : solution) if (click.slotId == slot) return click;
        return null;
    }

    public void predict(Click click) {
        solution.remove(click);
    }

    public void reset() {
        solution.clear();
    }

    public void renderSlot(GuiGraphicsExtractor g, float x, float y, int index, Click click, int baseColor) {
        TerminalGui.drawSlot(g, x, y, baseColor, 16, 16);
    }

    /** Extra drawing; may override the hovered slot via the consumer. */
    public void render(GuiGraphicsExtractor g, int baseColor, SlotPos slotPos, float mx, float my, IntConsumer hoveredSlot) {}

    // ------------------------------------------------------------------ registry

    public static final List<Terminal> ALL = List.of(
            new ColorsTerminal(), new NumberTerminal(), new RedGreenTerminal(),
            new RubixTerminal(), new StartWithTerminal(), new MelodyTerminal());

    public static Terminal fromTitle(String title) {
        for (Terminal terminal : ALL) if (terminal.titleRegex().matcher(title).matches()) return terminal;
        return null;
    }

    static boolean is(ItemStack stack, Item item) {
        return !stack.isEmpty() && stack.getItem() == item;
    }

    // ------------------------------------------------------------------ implementations

    public static final class ColorsTerminal extends Terminal {
        private static final Pattern TITLE = Pattern.compile("^Select all the ([\\w ]+) items!$");

        @Override public Pattern titleRegex() { return TITLE; }
        @Override public int slotCount() { return 54; }
        @Override public int gridWidth() { return 7; }
        @Override public int gridHeight() { return 4; }
        @Override public String displayName() { return "Colors"; }

        private static Set<String> prefixes(DyeColor color) {
            return switch (color) {
                case BLACK -> Set.of("black", "ink");
                case BLUE -> Set.of("blue", "lapis");
                case BROWN -> Set.of("brown", "cocoa");
                case WHITE -> Set.of("white", "bone", "wool");
                case GREEN -> Set.of("green", "cactus");
                case RED -> Set.of("red", "rose");
                case YELLOW -> Set.of("yellow", "dandelion");
                case LIGHT_GRAY -> Set.of("silver", "light gray");
                default -> Set.of(color.name().toLowerCase(Locale.ROOT).replace('_', ' '));
            };
        }

        @Override
        protected boolean onSlotUpdate(Map<Integer, ItemStack> items, String title, int updatedSlot, ItemStack updatedItem) {
            Matcher matcher = TITLE.matcher(title);
            if (!matcher.find()) return false;
            String wanted = matcher.group(1).replace("SILVER", "LIGHT GRAY");
            DyeColor color = null;
            for (DyeColor dye : DyeColor.values()) {
                if (dye.name().replace("_", " ").equalsIgnoreCase(wanted)) color = dye;
            }
            if (color == null) return false;
            Set<String> valid = prefixes(color);
            for (Map.Entry<Integer, ItemStack> entry : items.entrySet()) {
                ItemStack stack = entry.getValue();
                if (is(stack, Items.STAINED_GLASS_PANE.black())) continue;
                if (stack.hasFoil()) continue;
                String name = stack.getHoverName().getString().toLowerCase(Locale.ROOT);
                if (valid.stream().anyMatch(name::startsWith)) solution.add(new Click(entry.getKey()));
            }
            return true;
        }
    }

    public static final class NumberTerminal extends Terminal {
        private static final Pattern TITLE = Pattern.compile("^Click in order!$");
        private final Map<Integer, Integer> slotCounts = new HashMap<>();

        @Override public Pattern titleRegex() { return TITLE; }
        @Override public int slotCount() { return 36; }
        @Override public int gridWidth() { return 5; }
        @Override public int gridHeight() { return 2; }
        @Override public String displayName() { return "Numbers"; }

        @Override
        protected boolean onSlotUpdate(Map<Integer, ItemStack> items, String title, int updatedSlot, ItemStack updatedItem) {
            items.entrySet().stream()
                    .filter(e -> is(e.getValue(), Items.STAINED_GLASS_PANE.red()))
                    .sorted(java.util.Comparator.comparingInt(e -> e.getValue().getCount()))
                    .forEach(e -> {
                        slotCounts.put(e.getKey(), e.getValue().getCount());
                        solution.add(new Click(e.getKey()));
                    });
            return true;
        }

        @Override
        public Click getClickForSlot(int slot) {
            if (solution.isEmpty()) return null;
            Click first = solution.getFirst();
            return first.slotId == slot ? first : null;
        }

        @Override
        public void renderSlot(GuiGraphicsExtractor g, float x, float y, int index, Click click, int baseColor) {
            if (index > 2) return;
            int color = switch (index) {
                case 0 -> TerminalGui.firstColor;
                case 1 -> TerminalGui.secondColor;
                default -> TerminalGui.thirdColor;
            };
            TerminalGui.drawSlot(g, x, y, color, 16, 16);
            if (TerminalGui.showNumbers) {
                TerminalGui.drawCenteredText(g, String.valueOf(slotCounts.getOrDefault(click.slotId, 0)), x, y);
            }
        }

        @Override
        public void reset() {
            super.reset();
            slotCounts.clear();
        }
    }

    public static final class RedGreenTerminal extends Terminal {
        private static final Pattern TITLE = Pattern.compile("^Correct all the panes!$");

        @Override public Pattern titleRegex() { return TITLE; }
        @Override public int slotCount() { return 45; }
        @Override public int gridWidth() { return 5; }
        @Override public int gridHeight() { return 3; }
        @Override public String displayName() { return "Red Green"; }

        @Override
        protected boolean onSlotUpdate(Map<Integer, ItemStack> items, String title, int updatedSlot, ItemStack updatedItem) {
            items.forEach((slot, stack) -> {
                if (is(stack, Items.STAINED_GLASS_PANE.red())) solution.add(new Click(slot));
            });
            return true;
        }
    }

    public static final class RubixTerminal extends Terminal {
        private static final Pattern TITLE = Pattern.compile("^Change all to same color!$");
        private static final List<Integer> ALLOWED = List.of(12, 13, 14, 21, 22, 23, 30, 31, 32);

        @Override public Pattern titleRegex() { return TITLE; }
        @Override public int slotCount() { return 45; }
        @Override public int gridWidth() { return 3; }
        @Override public int gridHeight() { return 3; }
        @Override public String displayName() { return "Rubix"; }

        private static List<Item> order() {
            return List.of(Items.STAINED_GLASS_PANE.red(), Items.STAINED_GLASS_PANE.orange(),
                    Items.STAINED_GLASS_PANE.yellow(), Items.STAINED_GLASS_PANE.green(), Items.STAINED_GLASS_PANE.blue());
        }

        @Override
        protected boolean onSlotUpdate(Map<Integer, ItemStack> items, String title, int updatedSlot, ItemStack updatedItem) {
            List<Item> order = order();
            Map<Integer, ItemStack> panes = new HashMap<>();
            items.forEach((slot, stack) -> {
                if (ALLOWED.contains(slot) && !stack.isEmpty() && order.contains(stack.getItem())) panes.put(slot, stack);
            });
            int[] costs = new int[5];
            for (int i = 0; i < 5; i++) {
                for (ItemStack stack : panes.values()) {
                    int idx = order.indexOf(stack.getItem());
                    if (idx == -1) continue;
                    int dist = Math.abs(i - idx);
                    costs[i] += dist > 2 ? 5 - dist : dist;
                }
            }
            int origin = 0;
            for (int i = 1; i < 5; i++) if (costs[i] < costs[origin]) origin = i;
            for (Map.Entry<Integer, ItemStack> entry : panes.entrySet()) {
                int current = order.indexOf(entry.getValue().getItem());
                if (current != -1 && current != origin) {
                    int diff = origin - current;
                    if (diff > 2) diff -= 5;
                    if (diff < -2) diff += 5;
                    solution.add(new Click(entry.getKey(), diff));
                }
            }
            return true;
        }

        @Override
        public Click getClickForSlot(int slot) {
            for (Click click : solution) {
                if (click.slotId == slot) return new Click(slot, click.btn > 0 ? 0 : 1);
            }
            return null;
        }

        @Override
        public void predict(Click click) {
            for (int i = 0; i < solution.size(); i++) {
                Click current = solution.get(i);
                if (current.slotId != click.slotId) continue;
                int newDiff = current.btn + (click.btn == 0 ? -1 : 1);
                if (newDiff == 0) solution.remove(i);
                else solution.set(i, new Click(click.slotId, newDiff));
                return;
            }
        }

        @Override
        public void renderSlot(GuiGraphicsExtractor g, float x, float y, int index, Click click, int baseColor) {
            TerminalGui.drawSlot(g, x, y, click.btn > 0 ? TerminalGui.positiveColor : TerminalGui.negativeColor, 16, 16);
            TerminalGui.drawCenteredText(g, String.valueOf(click.btn), x, y);
        }
    }

    public static final class StartWithTerminal extends Terminal {
        private static final Pattern TITLE = Pattern.compile("^What starts with: '(\\w)'\\?$");
        private final Set<Integer> solved = new HashSet<>();
        private final Set<Integer> clicked = new HashSet<>();
        private Set<Item> specialItems;

        @Override public Pattern titleRegex() { return TITLE; }
        @Override public int slotCount() { return 45; }
        @Override public int gridWidth() { return 7; }
        @Override public int gridHeight() { return 3; }
        @Override public String displayName() { return "Starts With"; }

        private Set<Item> specialItems() {
            if (specialItems == null) {
                Set<Item> set = new HashSet<>();
                for (Item item : BuiltInRegistries.ITEM) {
                    if (item.components().has(DataComponents.ENCHANTMENT_GLINT_OVERRIDE)) set.add(item);
                }
                set.add(Items.GOLDEN_APPLE);
                specialItems = set;
            }
            return specialItems;
        }

        @Override
        protected boolean onSlotUpdate(Map<Integer, ItemStack> items, String title, int updatedSlot, ItemStack updatedItem) {
            Matcher matcher = TITLE.matcher(title);
            if (!matcher.matches()) return false;
            String letter = matcher.group(1).toLowerCase(Locale.ROOT);
            if (clicked.remove(updatedSlot)) solved.add(updatedSlot);
            items.forEach((index, stack) -> {
                if (!stack.getHoverName().getString().toLowerCase(Locale.ROOT).startsWith(letter)) return;
                if (solved.contains(index)) return;
                if (!stack.hasFoil() || specialItems().contains(stack.getItem())) solution.add(new Click(index));
            });
            return true;
        }

        @Override
        public void onSlotClick(int slot) {
            clicked.add(slot);
        }

        @Override
        public void reset() {
            super.reset();
            solved.clear();
            clicked.clear();
        }

        @Override
        public Click getClickForSlot(int slot) {
            Click click = super.getClickForSlot(slot);
            return click != null && !solved.contains(click.slotId) ? click : null;
        }
    }

    public static final class MelodyTerminal extends Terminal {
        private static final Pattern TITLE = Pattern.compile("^Click the button on time!$");
        public static final List<Integer> CLAY_SLOTS = List.of(16, 25, 34);
        Integer buttonRow;
        Integer current;
        Integer correct;

        @Override public Pattern titleRegex() { return TITLE; }
        @Override public int slotCount() { return 54; }
        @Override public int gridWidth() { return 6; }
        @Override public int gridHeight() { return 3; }
        @Override public String displayName() { return "Melody"; }

        @Override
        protected boolean onSlotUpdate(Map<Integer, ItemStack> items, String title, int updatedSlot, ItemStack updatedItem) {
            if (!is(updatedItem, Items.STAINED_GLASS_PANE.lime())) return true;
            Integer newCorrect = null;
            for (Map.Entry<Integer, ItemStack> entry : items.entrySet()) {
                if (is(entry.getValue(), Items.STAINED_GLASS_PANE.magenta())) {
                    newCorrect = entry.getKey() - 1;
                    break;
                }
            }
            buttonRow = (int) Math.floor(updatedSlot / 9.0) - 1;
            current = updatedSlot % 9 - 1;
            if (newCorrect != null) correct = newCorrect;
            return true;
        }

        @Override
        public Click getClickForSlot(int slot) {
            return CLAY_SLOTS.contains(slot) ? new Click(slot) : null;
        }

        @Override
        public void render(GuiGraphicsExtractor g, int baseColor, SlotPos slotPos, float mx, float my, IntConsumer hoveredSlot) {
            if (correct == null || current == null || buttonRow == null) return;
            float[] correctPos = slotPos.of(correct);
            float[] currentPos = slotPos.of(buttonRow * 9 + current);
            float columnHeight = TerminalGui.spanFor(gridHeight());
            TerminalGui.drawSlot(g, correctPos[0], correctPos[1], TerminalGui.columnColor, 16, columnHeight);
            TerminalGui.drawSlot(g, currentPos[0], currentPos[1], TerminalGui.indicatorColor, 16, 16);
            for (int i = 0; i < gridHeight(); i++) {
                float[] pos = slotPos.of(gridWidth() + i * 9 - 1);
                TerminalGui.drawSlot(g, pos[0], pos[1], i == buttonRow ? baseColor : TerminalGui.wrongColor, 16, 16);
                if (mx >= pos[0] && mx <= pos[0] + 16 && my >= pos[1] && my <= pos[1] + 16) hoveredSlot.accept(CLAY_SLOTS.get(i));
            }
        }

        @Override
        public void reset() {
            super.reset();
            buttonRow = null;
            current = null;
            correct = null;
        }
    }
}
