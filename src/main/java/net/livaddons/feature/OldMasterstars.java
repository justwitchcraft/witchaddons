package net.livaddons.feature;

import com.google.gson.JsonObject;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Shows master stars the old way: the first N stars turn red instead of a number being added after them. */
public final class OldMasterstars {
    private static final char STAR = '\u272A';
    private static final char FIRST_MASTER_STAR = '\u278A';
    private static final char LAST_MASTER_STAR = '\u278E';

    public static boolean enabled;

    private OldMasterstars() {
    }

    /** The item's name as the server sent it, for text that other players will see. */
    public static Component originalName(ItemStack stack) {
        Component custom = stack.getCustomName();
        return custom != null ? custom : stack.getHoverName();
    }

    /** Returns {@code original} itself when it has no master stars. */
    public static Component apply(Component original) {
        if (!hasMasterStar(original.getString())) return original;

        StringBuilder text = new StringBuilder();
        List<Style> styles = new ArrayList<>();
        original.visit((style, part) -> {
            flatten(style, part, text, styles);
            return Optional.empty();
        }, Style.EMPTY);

        boolean changed = false;
        for (int i = text.length() - 1; i > 0; i--) {
            char c = text.charAt(i);
            if (!isMasterStar(c) || text.charAt(i - 1) != STAR) continue;
            int first = i - 1;
            while (first > 0 && text.charAt(first - 1) == STAR) first--;
            int red = Math.min(c - FIRST_MASTER_STAR + 1, i - first);
            for (int star = first; star < first + red; star++) {
                styles.set(star, styles.get(star).withColor(ChatFormatting.RED));
            }
            text.deleteCharAt(i);
            styles.remove(i);
            changed = true;
        }
        if (!changed) return original;

        MutableComponent result = Component.empty();
        int start = 0;
        for (int i = 1; i <= text.length(); i++) {
            if (i < text.length() && styles.get(i).equals(styles.get(start))) continue;
            result.append(Component.literal(text.substring(start, i)).setStyle(styles.get(start)));
            start = i;
        }
        return result;
    }

    /** Appends the visible characters of {@code part}, turning legacy color codes into styles. */
    private static void flatten(Style base, String part, StringBuilder text, List<Style> styles) {
        Style style = base;
        for (int i = 0; i < part.length(); i++) {
            char c = part.charAt(i);
            if (c == ChatFormatting.PREFIX_CODE) {
                if (i + 1 >= part.length()) return;
                ChatFormatting format = ChatFormatting.getByCode(part.charAt(++i));
                if (format != null) style = format == ChatFormatting.RESET ? base : style.applyLegacyFormat(format);
                continue;
            }
            text.append(c);
            styles.add(style);
        }
    }

    private static boolean hasMasterStar(String text) {
        for (int i = 0; i < text.length(); i++) {
            if (isMasterStar(text.charAt(i))) return true;
        }
        return false;
    }

    private static boolean isMasterStar(char c) {
        return c >= FIRST_MASTER_STAR && c <= LAST_MASTER_STAR;
    }

    static void load(JsonObject root) {
        enabled = root.has("oldMasterstars") && root.get("oldMasterstars").getAsBoolean();
    }

    static void save(JsonObject root) {
        root.addProperty("oldMasterstars", enabled);
    }
}
